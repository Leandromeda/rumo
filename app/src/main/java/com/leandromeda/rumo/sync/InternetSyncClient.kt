package com.leandromeda.rumo.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Zero-config End-to-End Encrypted Internet Sync client over an HTTPS pub/sub relay
 * (defaults to https://ntfy.sh; configurable to any self-hosted ntfy-compatible server).
 *
 * - All payloads are GZIP-compressed and AES-256-GCM encrypted before leaving the device.
 * - Compact payloads (<= 3.2 KB) are sent inline in a single POST.
 * - Larger payloads (e.g., when creator-enabled receipt photo sync is active) are sent in a
 *   SINGLE encrypted attachment PUT (with automatic fallback to framed chunks if unsupported).
 */
class InternetSyncClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class NtfyAttachment(
        val name: String = "",
        val url: String? = null
    )

    @Serializable
    private data class NtfyEvent(
        val event: String = "",
        val message: String? = null,
        val time: Long = 0L,
        val attachment: NtfyAttachment? = null
    )

    suspend fun pushPayload(
        relayBaseUrl: String,
        syncCode: String,
        payload: SyncTripPayload
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val topic = SyncCrypto.topicForSyncCode(syncCode)
            val url = "${relayBaseUrl.trimEnd('/')}/$topic"
            val plainJson = TripSyncEngine.encodePayload(payload)
            val encrypted = SyncCrypto.encrypt(plainJson, syncCode)

            if (encrypted.length <= MAX_INLINE_CHARS) {
                postTextFrame(url, encrypted)
            } else {
                // Prefer single-request encrypted attachment PUT (avoids rate-limits when syncing photos)
                val attachmentPutOk = runCatching {
                    val putRequest = Request.Builder()
                        .url(url)
                        .header("Title", "rumo-sync")
                        .header("Filename", ATTACHMENT_FILENAME)
                        .header("Cache", "yes")
                        .put(encrypted.toByteArray(Charsets.UTF_8).toRequestBody(OCTET_STREAM))
                        .build()
                    httpClient.newCall(putRequest).execute().use { resp ->
                        resp.isSuccessful
                    }
                }.getOrDefault(false)

                if (!attachmentPutOk) {
                    val frames = frameForRelay(encrypted)
                    for (frame in frames) {
                        postTextFrame(url, frame)
                    }
                }
            }
        }
    }

    private fun postTextFrame(url: String, body: String) {
        val request = Request.Builder()
            .url(url)
            .header("Title", "rumo-sync")
            .header("Cache", "yes")
            .post(body.toRequestBody(TEXT_PLAIN))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Servidor de sincronização respondeu HTTP ${response.code}")
            }
        }
    }

    suspend fun pullPayloads(
        relayBaseUrl: String,
        syncCode: String
    ): Result<List<SyncTripPayload>> = withContext(Dispatchers.IO) {
        runCatching {
            val topic = SyncCrypto.topicForSyncCode(syncCode)
            val url = "${relayBaseUrl.trimEnd('/')}/$topic/json?poll=1&since=all"

            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            val rawBody = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Erro ao buscar dados (HTTP ${response.code})")
                }
                response.body?.string().orEmpty()
            }

            val rawMessages = mutableListOf<String>()
            val attachmentUrls = mutableListOf<String>()

            rawBody.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val event = runCatching { json.decodeFromString<NtfyEvent>(line) }.getOrNull()
                    if (event?.event == "message") {
                        val att = event.attachment
                        if (att != null && !att.url.isNullOrBlank() && att.name == ATTACHMENT_FILENAME) {
                            attachmentUrls += att.url
                        } else if (!event.message.isNullOrBlank()) {
                            rawMessages += event.message
                        }
                    }
                }

            val encryptedPayloads = reassembleFrames(rawMessages).toMutableList()

            // Fetch encrypted attachment blobs (limit to last 5 to stay fast)
            for (attUrl in attachmentUrls.takeLast(5)) {
                val downloaded = runCatching {
                    val attReq = Request.Builder().url(attUrl).get().build()
                    httpClient.newCall(attReq).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string() else null
                    }
                }.getOrNull()
                if (!downloaded.isNullOrBlank()) {
                    encryptedPayloads += downloaded.trim()
                }
            }

            encryptedPayloads.mapNotNull { cipherText ->
                val decrypted = SyncCrypto.decrypt(cipherText, syncCode) ?: return@mapNotNull null
                TripSyncEngine.decodePayload(decrypted)
            }.sortedBy { it.updatedAt }
        }
    }

    internal fun frameForRelay(encrypted: String): List<String> {
        if (encrypted.length <= MAX_INLINE_CHARS) return listOf(encrypted)
        val batchId = UUID.randomUUID().toString().take(8)
        val chunks = encrypted.chunked(MAX_INLINE_CHARS)
        return chunks.mapIndexed { index, part ->
            "$CHUNK_PREFIX$batchId:$index:${chunks.size}:$part"
        }
    }

    internal fun reassembleFrames(messages: List<String>): List<String> {
        val direct = mutableListOf<String>()
        val chunkBuckets = linkedMapOf<String, MutableMap<Int, Pair<Int, String>>>()

        for (msg in messages) {
            if (!msg.startsWith(CHUNK_PREFIX)) {
                direct += msg
            } else {
                val rest = msg.removePrefix(CHUNK_PREFIX)
                val parts = rest.split(":", limit = 4)
                if (parts.size == 4) {
                    val batchId = parts[0]
                    val index = parts[1].toIntOrNull() ?: continue
                    val total = parts[2].toIntOrNull() ?: continue
                    val data = parts[3]
                    chunkBuckets.getOrPut(batchId) { mutableMapOf() }[index] = total to data
                }
            }
        }

        for ((_, partsMap) in chunkBuckets) {
            val total = partsMap.values.firstOrNull()?.first ?: continue
            if (partsMap.size == total) {
                val joined = buildString {
                    for (i in 0 until total) {
                        append(partsMap[i]?.second ?: return@buildString)
                    }
                }
                if (joined.isNotEmpty()) direct += joined
            }
        }

        return direct
    }

    companion object {
        private val TEXT_PLAIN = "text/plain; charset=utf-8".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
        private const val ATTACHMENT_FILENAME = "rumo.enc"
        private const val MAX_INLINE_CHARS = 3200
        private const val CHUNK_PREFIX = "chunk:"
    }
}

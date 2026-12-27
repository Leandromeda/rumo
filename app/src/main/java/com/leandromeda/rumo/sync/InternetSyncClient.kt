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
 * All payloads are GZIP-compressed and AES-256-GCM encrypted before leaving the device.
 * Large trips are automatically split into framed chunks under 3.2 KB so they fit inline.
 */
class InternetSyncClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class NtfyEvent(
        val event: String = "",
        val message: String? = null,
        val time: Long = 0L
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

            val frames = frameForRelay(encrypted)
            for (frame in frames) {
                val request = Request.Builder()
                    .url(url)
                    .header("Title", "rumo-sync")
                    .header("Cache", "yes")
                    .post(frame.toRequestBody(TEXT_PLAIN))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Servidor de sincronização respondeu HTTP ${response.code}")
                    }
                }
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
            rawBody.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val event = runCatching { json.decodeFromString<NtfyEvent>(line) }.getOrNull()
                    if (event?.event == "message" && !event.message.isNullOrBlank()) {
                        rawMessages += event.message
                    }
                }

            val encryptedPayloads = reassembleFrames(rawMessages)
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
        private const val MAX_INLINE_CHARS = 3200
        private const val CHUNK_PREFIX = "chunk:"
    }
}

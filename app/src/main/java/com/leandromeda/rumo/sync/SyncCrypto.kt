package com.leandromeda.rumo.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption helper for Internet Sync payloads.
 * - Compresses JSON with GZIP for compact relay payloads.
 * - Encrypts with AES-256-GCM using a key derived from the trip's syncCode.
 * - Derives an opaque SHA-256 relay topic so the server never learns the room code or contents.
 */
object SyncCrypto {

    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val PAYLOAD_PREFIX = "v1:"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 10_000
    private val KEY_SALT = "rumo-e2ee-key-v1".toByteArray(Charsets.UTF_8)
    private val secureRandom = SecureRandom()

    fun generateSyncCode(): String {
        fun block(len: Int): String = buildString(len) {
            repeat(len) { append(ALPHABET[secureRandom.nextInt(ALPHABET.length)]) }
        }
        return "RUMO-${block(4)}-${block(4)}"
    }

    fun normalizeSyncCode(raw: String): String =
        raw.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' || it == '-' }

    fun topicForSyncCode(syncCode: String): String {
        val normalized = normalizeSyncCode(syncCode)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("rumo-topic-v1:$normalized".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "rumo-${hex.take(32)}"
    }

    fun encrypt(plaintextJson: String, syncCode: String): String {
        val compressed = gzip(plaintextJson.toByteArray(Charsets.UTF_8))
        val key = deriveAesKey(normalizeSyncCode(syncCode))
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(compressed)

        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)

        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(combined)
        return "$PAYLOAD_PREFIX$encoded"
    }

    fun decrypt(cipherPayload: String, syncCode: String): String? {
        if (!cipherPayload.startsWith(PAYLOAD_PREFIX)) return null
        return runCatching {
            val raw = Base64.getUrlDecoder().decode(cipherPayload.removePrefix(PAYLOAD_PREFIX))
            if (raw.size <= GCM_IV_BYTES) return null

            val iv = raw.copyOfRange(0, GCM_IV_BYTES)
            val cipherBytes = raw.copyOfRange(GCM_IV_BYTES, raw.size)
            val key = deriveAesKey(normalizeSyncCode(syncCode))

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val compressed = cipher.doFinal(cipherBytes)
            gunzip(compressed).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    private fun deriveAesKey(normalizedCode: String): SecretKeySpec {
        val spec = PBEKeySpec(normalizedCode.toCharArray(), KEY_SALT, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun gzip(input: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(input) }
        return baos.toByteArray()
    }

    private fun gunzip(input: ByteArray): ByteArray {
        return GZIPInputStream(ByteArrayInputStream(input)).use { it.readBytes() }
    }
}

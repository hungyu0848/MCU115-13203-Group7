package com.example.wheretogo.auth

import java.security.MessageDigest
import java.security.SecureRandom

data class PasswordRecord(
    val salt: ByteArray,
    val hash: ByteArray,
    val algorithm: String,
    val iterations: Int,
    val keyBits: Int
)

object PasswordHasher {
    // The name of the platform's algorithm, which gives the same bytes as Pbkdf2.
    private const val ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 1_300_000
    private const val KEY_BITS = 256

    fun create(password: CharArray): PasswordRecord {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return PasswordRecord(salt, Pbkdf2.hmacSha1(password, salt, ITERATIONS, KEY_BITS),
            ALGORITHM, ITERATIONS, KEY_BITS)
    }

    fun verify(password: CharArray, record: PasswordRecord): Boolean {
        // Reject malformed/unsupported records rather than performing unbounded work.
        if (record.algorithm != ALGORITHM || record.iterations != ITERATIONS ||
            record.keyBits != KEY_BITS || record.salt.size != 16 || record.hash.size != 32) return false
        val candidate = Pbkdf2.hmacSha1(password, record.salt, record.iterations, record.keyBits)
        return try { MessageDigest.isEqual(record.hash, candidate) } finally { candidate.fill(0) }
    }
}

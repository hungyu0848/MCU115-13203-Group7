package com.example.wheretogo.auth

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PasswordRecord(
    val salt: ByteArray,
    val hash: ByteArray,
    val algorithm: String,
    val iterations: Int,
    val keyBits: Int
)

object PasswordHasher {
    // Supported on every project API level, including API 24/25.
    private const val ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 1_300_000
    private const val KEY_BITS = 256

    fun create(password: CharArray): PasswordRecord {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return PasswordRecord(salt, derive(password, salt, ITERATIONS, KEY_BITS),
            ALGORITHM, ITERATIONS, KEY_BITS)
    }

    fun verify(password: CharArray, record: PasswordRecord): Boolean {
        // Reject malformed/unsupported records rather than performing unbounded work.
        if (record.algorithm != ALGORITHM || record.iterations != ITERATIONS ||
            record.keyBits != KEY_BITS || record.salt.size != 16 || record.hash.size != 32) return false
        val candidate = derive(password, record.salt, record.iterations, record.keyBits)
        return try { MessageDigest.isEqual(record.hash, candidate) } finally { candidate.fill(0) }
    }

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int, bits: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, bits)
        return try { SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

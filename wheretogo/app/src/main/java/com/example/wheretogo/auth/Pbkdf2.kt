package com.example.wheretogo.auth

import java.nio.CharBuffer
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * PBKDF2 with HMAC-SHA1 as defined in RFC 8018: the same bytes as Android's "PBKDF2WithHmacSHA1".
 *
 * Android's version needed about half a minute for 1.3 million rounds on our emulator. This one keeps every round
 * and only saves overhead: it reuses its arrays, continues from the state after the key block instead of hashing
 * the key again, and works out both halves of the hash side by side.
 * Pbkdf2Test and PasswordSpeedTest compare it with the published test vectors and with the platform.
 */
internal object Pbkdf2 {
    private const val BLOCK_BYTES = 64
    private const val DIGEST_WORDS = 5
    private const val DIGEST_BYTES = 20

    fun hmacSha1(password: CharArray, salt: ByteArray, iterations: Int, bits: Int): ByteArray {
        require(password.isNotEmpty() && iterations > 0 && bits > 0 && bits % 8 == 0)
        val encoded = Charsets.UTF_8.encode(CharBuffer.wrap(password))
        val key = ByteArray(encoded.remaining()).also { encoded.get(it) }
        if (encoded.hasArray()) encoded.array().fill(0)
        val padded = (if (key.size > BLOCK_BYTES) MessageDigest.getInstance("SHA-1").digest(key) else key).copyOf(BLOCK_BYTES)
        try {
            val inner = keyState(padded, 0x36)
            val outer = keyState(padded, 0x5c)
            val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }
            val result = ByteArray(bits / 8)
            val blocks = (1..(result.size + DIGEST_BYTES - 1) / DIGEST_BYTES).map { number ->
                mac.update(salt)
                words(mac.doFinal(byteArrayOf((number ushr 24).toByte(), (number ushr 16).toByte(),
                    (number ushr 8).toByte(), number.toByte())))
            }
            val helpers = blocks.drop(1).map { block -> thread { repeatRounds(block, inner, outer, iterations - 1) } }
            repeatRounds(blocks.first(), inner, outer, iterations - 1)
            helpers.forEach { it.join() }
            for (index in result.indices) {
                val word = blocks[index / DIGEST_BYTES][index % DIGEST_BYTES / 4]
                result[index] = (word ushr (24 - 8 * (index % 4))).toByte()
            }
            return result
        } finally {
            key.fill(0)
            padded.fill(0)
        }
    }

    /** SHA-1 state after the first block of an HMAC, which only depends on the key. */
    private fun keyState(padded: ByteArray, mask: Int): IntArray {
        val schedule = IntArray(80)
        for (index in 0 until BLOCK_BYTES) {
            schedule[index / 4] = (schedule[index / 4] shl 8) or ((padded[index].toInt() xor mask) and 0xff)
        }
        val state = intArrayOf(0x67452301, 0xEFCDAB89.toInt(), 0x98BADCFE.toInt(), 0x10325476, 0xC3D2E1F0.toInt())
        compress(state, schedule)
        return state
    }

    /** Replaces the first HMAC of a block by the exclusive or of that HMAC and [rounds] more, each of the one before. */
    private fun repeatRounds(block: IntArray, inner: IntArray, outer: IntArray, rounds: Int) {
        val schedule = IntArray(80)
        val current = block.copyOf()
        val state = IntArray(DIGEST_WORDS)
        for (round in 0 until rounds) {
            hashDigest(inner, current, state, schedule)
            hashDigest(outer, state, current, schedule)
            for (index in 0 until DIGEST_WORDS) block[index] = block[index] xor current[index]
        }
    }

    /** Hashes the 20 bytes in [message] after the 64 bytes that led to [start]; the outcome goes to [target]. */
    private fun hashDigest(start: IntArray, message: IntArray, target: IntArray, schedule: IntArray) {
        for (index in 0 until DIGEST_WORDS) schedule[index] = message[index]
        schedule[5] = Int.MIN_VALUE
        for (index in 6..14) schedule[index] = 0
        schedule[15] = (BLOCK_BYTES + DIGEST_BYTES) * 8
        for (index in 0 until DIGEST_WORDS) target[index] = start[index]
        compress(target, schedule)
    }

    /** One SHA-1 block (FIPS 180-4); the first 16 words of [w] hold the message. */
    private fun compress(state: IntArray, w: IntArray) {
        for (t in 16..79) {
            val x = w[t - 3] xor w[t - 8] xor w[t - 14] xor w[t - 16]
            w[t] = (x shl 1) or (x ushr 31)
        }
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        for (t in 0..19) {
            val next = ((a shl 5) or (a ushr 27)) + (d xor (b and (c xor d))) + e + w[t] + 0x5A827999
            e = d; d = c; c = (b shl 30) or (b ushr 2); b = a; a = next
        }
        for (t in 20..39) {
            val next = ((a shl 5) or (a ushr 27)) + (b xor c xor d) + e + w[t] + 0x6ED9EBA1
            e = d; d = c; c = (b shl 30) or (b ushr 2); b = a; a = next
        }
        for (t in 40..59) {
            val next = ((a shl 5) or (a ushr 27)) + ((b and c) or (d and (b or c))) + e + w[t] + 0x8F1BBCDC.toInt()
            e = d; d = c; c = (b shl 30) or (b ushr 2); b = a; a = next
        }
        for (t in 60..79) {
            val next = ((a shl 5) or (a ushr 27)) + (b xor c xor d) + e + w[t] + 0xCA62C1D6.toInt()
            e = d; d = c; c = (b shl 30) or (b ushr 2); b = a; a = next
        }
        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
        state[4] += e
    }

    private fun words(bytes: ByteArray) = IntArray(DIGEST_WORDS) { index ->
        (0..3).fold(0) { word, offset -> (word shl 8) or (bytes[index * 4 + offset].toInt() and 0xff) }
    }
}

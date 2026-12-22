package com.example.wheretogo.auth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Pbkdf2Test {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /** The published PBKDF2-HMAC-SHA1 test vectors of RFC 6070. */
    @Test fun matchesTheRfc6070Vectors() {
        fun derive(password: String, salt: String, rounds: Int, bytes: Int) =
            hex(Pbkdf2.hmacSha1(password.toCharArray(), salt.toByteArray(), rounds, bytes * 8))
        assertEquals("0c60c80f961f0e71f3a9b524af6012062fe037a6", derive("password", "salt", 1, 20))
        assertEquals("ea6c014dc72d6f8ccd1ed92ace1d41f0d8de8957", derive("password", "salt", 2, 20))
        assertEquals("4b007901b765489abead49d926f721d065a429c1", derive("password", "salt", 4096, 20))
        assertEquals("3d2eec4fe41c849b80c8d83662c0e44a8b291a964cf2f07038",
            derive("passwordPASSWORDpassword", "saltSALTsaltSALTsaltSALTsaltSALTsalt", 4096, 25))
        assertEquals("56fa6aa75548099dcc37d7f03425e0c3", derive("pass\u0000word", "sa\u0000lt", 4096, 16))
    }

    /** Accounts made with the platform's version must keep working, whatever the password looks like. */
    @Test fun matchesThePlatform() {
        val salt = ByteArray(16) { (it * 17).toByte() }
        for (password in listOf("abcdefgh", "Qa_1 2-3!", "密碼一二三四五六", "x".repeat(64), "長".repeat(64), "🛵🛵🛵🛵")) {
            for (rounds in listOf(1, 2, 999)) {
                val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
                val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
                assertArrayEquals("$password $rounds", expected, Pbkdf2.hmacSha1(password.toCharArray(), salt, rounds, 256))
            }
        }
    }
}

package com.example.wheretogo.auth

import org.junit.Assert.*
import org.junit.Test

class PasswordHasherTest {
    @Test fun passwordRoundTripRejectsCaseWhitespaceAndWrongPassword() {
        val password = " Pass_word9 ".toCharArray()
        val record = PasswordHasher.create(password)
        assertTrue(PasswordHasher.verify(password, record))
        assertFalse(PasswordHasher.verify(" pass_word9 ".toCharArray(), record))
        assertFalse(PasswordHasher.verify("Pass_word9".toCharArray(), record))
        assertFalse(PasswordHasher.verify("different9".toCharArray(), record))
        assertFalse(PasswordHasher.verify(password, record.copy(algorithm = "SHA-256")))
        assertFalse(PasswordHasher.verify(password, record.copy(iterations = Int.MAX_VALUE)))
        assertEquals(" Pass_word9 ", String(password))
        val second = PasswordHasher.create(password)
        assertFalse(record.salt.contentEquals(second.salt))
        assertFalse(record.hash.contentEquals(second.hash))
        password.fill('\u0000')
    }
}

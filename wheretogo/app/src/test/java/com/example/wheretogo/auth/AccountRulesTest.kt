package com.example.wheretogo.auth

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class AccountRulesTest {
    @Test fun normalizationIsIndependentOfDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("trip_123", AccountRules.normalize("  TRIP_123  "))
        } finally { Locale.setDefault(original) }
    }

    @Test fun accountBoundariesAndAsciiOnly() {
        listOf("abcd", " ABC_123 ", "a".repeat(20)).forEach { assertTrue(AccountRules.validAccount(it)) }
        listOf("", "   ", "abc", "a".repeat(21), "ab cd", "abcd!", "帳號1234", "abcK").forEach {
            assertFalse(it, AccountRules.validAccount(it))
        }
    }

    @Test fun passwordLengthPreservesWhitespace() {
        assertFalse(AccountRules.validPassword("".toCharArray()))
        assertFalse(AccountRules.validPassword("a".repeat(7).toCharArray()))
        assertTrue(AccountRules.validPassword(" 123456 ".toCharArray()))
        assertTrue(AccountRules.validPassword("a".repeat(64).toCharArray()))
        assertFalse(AccountRules.validPassword("a".repeat(65).toCharArray()))
    }
}

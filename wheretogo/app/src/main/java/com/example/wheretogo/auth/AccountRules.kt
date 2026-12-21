package com.example.wheretogo.auth

import java.util.Locale

object AccountRules {
    fun normalize(account: String): String = account.trim().lowercase(Locale.ROOT)
    fun validAccount(account: String): Boolean = account.trim().matches(Regex("[A-Za-z0-9_]{4,20}"))
    // Passwords are deliberately neither trimmed nor normalized.
    fun validPassword(password: CharArray): Boolean = password.size in 8..64
}

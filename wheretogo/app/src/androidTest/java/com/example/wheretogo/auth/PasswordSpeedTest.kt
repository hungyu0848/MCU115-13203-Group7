package com.example.wheretogo.auth

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Existing accounts were hashed by Android itself, so the bytes have to be the same on a device too. */
@RunWith(AndroidJUnit4::class)
class PasswordSpeedTest {
    @Test fun matchesAndroidAndLogsHowLongARealHashTakes() {
        val salt = ByteArray(16) { (it * 17).toByte() }
        for (password in listOf("Qa_1 2-3!", "密碼一二三四五六", "x".repeat(64), "長".repeat(64))) {
            val spec = PBEKeySpec(password.toCharArray(), salt, 2_000, 256)
            val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
            assertArrayEquals(password, expected, Pbkdf2.hmacSha1(password.toCharArray(), salt, 2_000, 256))
        }
        val started = SystemClock.elapsedRealtime()
        val record = PasswordHasher.create("Qa_speed_1".toCharArray())
        Log.i("PasswordSpeedTest", "one password hash took ${SystemClock.elapsedRealtime() - started} ms")
        assertTrue(PasswordHasher.verify("Qa_speed_1".toCharArray(), record))
    }
}

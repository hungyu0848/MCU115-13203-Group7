package com.example.wheretogo.auth

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AccountDatabaseTest {
    private lateinit var database: AccountDatabase

    @Before fun open() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build()
    }

    @After fun close() { database.close() }

    @Test fun normalizedRegistrationAndLogin() {
        val repository = AccountRepository(database.accounts())
        val password = " Password9 ".toCharArray()
        assertEquals(Registration.CREATED, repository.register("  Test_User ", password))
        assertEquals(Registration.DUPLICATE, repository.register("TEST_USER", password))
        assertEquals("test_user", repository.login(" Test_USER ", password)?.account)
        assertNull(repository.login("test_user", " password9 ".toCharArray()))
        assertNull(repository.login("unknown_user", password))
        assertNull(database.accounts().findById(Long.MAX_VALUE))
        password.fill('\u0000')
    }

    @Test fun uniqueIndexRejectsConcurrentInsertWithoutReplacingOriginal() {
        // Exercise the actual SQLite constraint, independently of repository prechecks.
        val account = Account(account = "race_user", salt = ByteArray(16),
            passwordHash = ByteArray(32), algorithm = "test-only", iterations = 1, keyBits = 256)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val results = pool.invokeAll(listOf(
                Callable { database.accounts().insert(account) },
                Callable { database.accounts().insert(account) }
            )).map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1, results.count { it == -1L })
            val id = results.single { it > 0 }
            assertEquals(id, database.accounts().findByAccount("race_user")?.id)
        } finally { pool.shutdownNow() }
    }
}

package com.example.wheretogo

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.wheretogo.auth.AccountDatabaseCandidateV2
import org.junit.Assume.assumeTrue

/** Never prepare or replace a session; require an existing account in the isolated QA app. */
internal object QaSessionGuard {
    fun requireExisting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("Run tests against the isolated QA package", context.packageName == "com.example.wheretogo.qa")
        val id = context.getSharedPreferences("auth_session", Context.MODE_PRIVATE).getLong("account_id", -1L)
        assumeTrue("Sign into a QA account first", id > 0)
        assumeTrue("QA account database must already exist", context.getDatabasePath("accounts.db").exists())
        val database = AccountDatabaseCandidateV2.open(context)
        val account = try { database.accounts().findById(id) } finally { database.close() }
        assumeTrue("The active account must be a retained QA account", account?.account?.startsWith("qa_") == true)
    }
}

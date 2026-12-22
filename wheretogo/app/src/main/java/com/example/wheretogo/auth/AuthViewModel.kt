package com.example.wheretogo.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.wheretogo.R
import com.example.wheretogo.ProjectRecords
import java.util.concurrent.Executors

enum class AuthPage { LOGIN, REGISTER, SESSION }
/** The home page is open to guests: SESSION without an account means nobody is signed in. */
data class AuthState(
    val page: AuthPage = AuthPage.LOGIN,
    val busy: Boolean = false,
    val account: String? = null,
    val message: Int? = null
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val executor = Executors.newSingleThreadExecutor()
    private val database = AccountDatabaseCandidateV2.get(application)
    private val repository = AccountRepository(database.accounts())
    private val session = application.getSharedPreferences("auth_session", Application.MODE_PRIVATE)
    private val mutableState = MutableLiveData(AuthState(AuthPage.SESSION, busy = true))
    val state: LiveData<AuthState> = mutableState
    @Volatile private var justRegistered = false

    init {
        executor.execute {
            mutableState.postValue(try {
                AuthState(AuthPage.SESSION, account = storedAccount())
            } catch (_: Exception) {
                AuthState(AuthPage.SESSION, message = R.string.error_storage)
            })
        }
    }

    private fun storedAccount(): String? {
        val id = session.getLong("account_id", -1L)
        val account = if (id > 0) database.accounts().findById(id) else null
        // Only a leftover of a removed account; a guest has nothing to clear.
        if (id > 0 && account == null) check(session.edit().clear().commit())
        return account?.account
    }

    /** Picks up a sign-in that happened on another screen. */
    fun refresh() {
        val current = mutableState.value ?: return
        if (current.busy || current.page != AuthPage.SESSION) return
        executor.execute {
            val account = runCatching { storedAccount() }.getOrElse { return@execute }
            if (account != current.account) mutableState.postValue(AuthState(AuthPage.SESSION, account = account))
        }
    }

    fun navigate(page: AuthPage) {
        val current = mutableState.value ?: return
        if (!current.busy && current.account == null && page != AuthPage.SESSION) {
            mutableState.value = AuthState(page)
        }
    }

    fun submit(rawAccount: String, password: CharArray, confirmation: CharArray) {
        val current = mutableState.value
        if (current == null || current.busy || current.page == AuthPage.SESSION) {
            password.fill('\u0000'); confirmation.fill('\u0000'); return
        }
        val error = when {
            !AccountRules.validAccount(rawAccount) -> R.string.error_account
            !AccountRules.validPassword(password) -> R.string.error_password
            current.page == AuthPage.REGISTER && !password.contentEquals(confirmation) -> R.string.error_confirmation
            else -> null
        }
        confirmation.fill('\u0000')
        if (error != null) {
            password.fill('\u0000')
            mutableState.value = current.copy(message = error)
            return
        }
        mutableState.value = current.copy(busy = true, message = null)
        executor.execute {
            val next = try {
                if (current.page == AuthPage.REGISTER) {
                    when (repository.register(rawAccount, password)) {
                        Registration.CREATED -> {
                            ProjectRecords.usage(getApplication(), "register")
                            // The account exists now; if the session cannot be stored, signing in by hand still works.
                            runCatching {
                                startSession(checkNotNull(database.accounts().findByAccount(AccountRules.normalize(rawAccount))))
                            }.onSuccess { justRegistered = true }
                                .getOrElse { AuthState(message = R.string.registration_success) }
                        }
                        Registration.DUPLICATE -> current.copy(message = R.string.error_duplicate)
                    }
                } else {
                    val account = repository.login(rawAccount, password)
                    if (account == null) current.copy(message = R.string.error_credentials)
                    else {
                        startSession(account).also { ProjectRecords.usage(getApplication(), "login") }
                    }
                }
            } catch (_: Exception) { current.copy(message = R.string.error_storage) }
            finally { password.fill('\u0000') }
            mutableState.postValue(next.copy(busy = false))
        }
    }

    private fun startSession(account: Account): AuthState {
        check(session.edit().putLong("account_id", account.id).commit())
        return AuthState(AuthPage.SESSION, account = account.account)
    }

    /** True once, for the first screen after signing up. */
    fun takeRegistered(): Boolean = justRegistered.also { justRegistered = false }

    fun logout() {
        val current = mutableState.value ?: return
        if (current.busy || current.page != AuthPage.SESSION) return
        mutableState.value = current.copy(busy = true, message = null)
        executor.execute {
            val next = try {
                check(session.edit().clear().commit())
                ProjectRecords.usage(getApplication(), "logout")
                AuthState(AuthPage.SESSION)
            } catch (_: Exception) { current.copy(message = R.string.error_storage) }
            mutableState.postValue(next)
        }
    }

    override fun onCleared() {
        // Let accepted work finish and wipe its password.
        executor.shutdown()
    }
}

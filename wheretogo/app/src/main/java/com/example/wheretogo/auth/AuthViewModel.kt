package com.example.wheretogo.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.wheretogo.R
import com.example.wheretogo.ProjectRecords
import java.util.concurrent.Executors

enum class AuthPage { LOGIN, REGISTER, SESSION }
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
    private val mutableState = MutableLiveData(AuthState(busy = true))
    val state: LiveData<AuthState> = mutableState

    init {
        executor.execute {
            try {
                val id = session.getLong("account_id", -1L)
                val account = if (id > 0) database.accounts().findById(id) else null
                if (account == null) {
                    check(session.edit().clear().commit())
                    mutableState.postValue(AuthState())
                } else mutableState.postValue(AuthState(AuthPage.SESSION, account = account.account))
            } catch (_: Exception) {
                mutableState.postValue(AuthState(message = R.string.error_storage))
            }
        }
    }

    fun navigate(page: AuthPage) {
        val current = mutableState.value ?: return
        if (!current.busy && current.page != AuthPage.SESSION && page != AuthPage.SESSION) {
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
                            AuthState(message = R.string.registration_success)
                        }
                        Registration.DUPLICATE -> current.copy(message = R.string.error_duplicate)
                    }
                } else {
                    val account = repository.login(rawAccount, password)
                    if (account == null) current.copy(message = R.string.error_credentials)
                    else {
                        check(session.edit().putLong("account_id", account.id).commit())
                        ProjectRecords.usage(getApplication(), "login")
                        AuthState(AuthPage.SESSION, account = account.account)
                    }
                }
            } catch (_: Exception) { current.copy(message = R.string.error_storage) }
            finally { password.fill('\u0000') }
            mutableState.postValue(next.copy(busy = false))
        }
    }

    fun logout() {
        val current = mutableState.value ?: return
        if (current.busy || current.page != AuthPage.SESSION) return
        mutableState.value = current.copy(busy = true, message = null)
        executor.execute {
            val next = try {
                check(session.edit().clear().commit())
                ProjectRecords.usage(getApplication(), "logout")
                AuthState()
            } catch (_: Exception) { current.copy(message = R.string.error_storage) }
            mutableState.postValue(next)
        }
    }

    override fun onCleared() {
        // Let accepted work finish and wipe its password.
        executor.shutdown()
    }
}

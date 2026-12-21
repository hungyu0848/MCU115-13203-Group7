package com.example.wheretogo.auth

enum class Registration { CREATED, DUPLICATE }

/** Blocking operations: callers must use a background thread. */
class AccountRepository(private val dao: AccountDao) {
    fun register(rawAccount: String, password: CharArray): Registration {
        require(AccountRules.validAccount(rawAccount) && AccountRules.validPassword(password))
        val normalized = AccountRules.normalize(rawAccount)
        if (dao.findByAccount(normalized) != null) return Registration.DUPLICATE
        val record = PasswordHasher.create(password)
        // The UNIQUE index remains the authority if concurrent requests pass the precheck.
        val id = dao.insert(Account(account = normalized, salt = record.salt,
            passwordHash = record.hash, algorithm = record.algorithm,
            iterations = record.iterations, keyBits = record.keyBits))
        return if (id == -1L) Registration.DUPLICATE else Registration.CREATED
    }

    fun login(rawAccount: String, password: CharArray): Account? {
        if (!AccountRules.validAccount(rawAccount) || !AccountRules.validPassword(password)) return null
        val account = dao.findByAccount(AccountRules.normalize(rawAccount)) ?: return null
        return account.takeIf { PasswordHasher.verify(password, it.passwordRecord()) }
    }
}

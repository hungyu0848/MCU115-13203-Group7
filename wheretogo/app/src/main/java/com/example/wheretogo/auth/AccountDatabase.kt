package com.example.wheretogo.auth

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "accounts", indices = [Index(value = ["account"], unique = true)])
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val account: String,
    val salt: ByteArray,
    val passwordHash: ByteArray,
    val algorithm: String,
    val iterations: Int,
    val keyBits: Int
) {
    fun passwordRecord() = PasswordRecord(salt, passwordHash, algorithm, iterations, keyBits)
}

@Dao
interface AccountDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insert(account: Account): Long

    @Query("SELECT * FROM accounts WHERE account = :normalized LIMIT 1")
    fun findByAccount(normalized: String): Account?

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    fun findById(id: Long): Account?
}

@Database(entities = [Account::class], version = 1, exportSchema = false)
abstract class AccountDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
}

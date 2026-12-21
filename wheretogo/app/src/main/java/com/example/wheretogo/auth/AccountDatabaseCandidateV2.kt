package com.example.wheretogo.auth

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.execSQL
import com.example.wheretogo.SavedTripSql

@Entity(tableName = "saved_trips", foreignKeys = [ForeignKey(
    entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"],
    onDelete = ForeignKey.RESTRICT
)], indices = [Index(value = ["accountId"])])
data class SavedTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val snapshotJson: String
)

@Dao
interface SavedTripDao {
    @Insert fun insert(trip: SavedTripEntity): Long
    @Query(SavedTripSql.READ) fun find(accountId: Long, tripId: Long): SavedTripEntity?
    @Query(SavedTripSql.LIST) fun list(accountId: Long): List<SavedTripEntity>
    @Query(SavedTripSql.LIST + " LIMIT 3") fun recent(accountId: Long): List<SavedTripEntity>
    @Query(SavedTripSql.DELETE) fun delete(accountId: Long, tripId: Long): Int
    @Query("UPDATE saved_trips SET snapshotJson = :payload WHERE accountId = :accountId AND id = :tripId")
    fun updateSnapshot(accountId: Long, tripId: Long, payload: String): Int
}

@Database(entities = [Account::class, SavedTripEntity::class], version = 2, exportSchema = false)
abstract class AccountDatabaseCandidateV2 : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun trips(): SavedTripDao

    companion object {
        @Volatile private var shared: AccountDatabaseCandidateV2? = null

        fun get(context: Context): AccountDatabaseCandidateV2 = shared ?: synchronized(this) {
            shared ?: open(context).also { shared = it }
        }

        fun open(context: Context): AccountDatabaseCandidateV2 =
            Room.databaseBuilder(context.applicationContext, AccountDatabaseCandidateV2::class.java, "accounts.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(SavedTripSql.CREATE_TABLE)
                db.execSQL(SavedTripSql.CREATE_ACCOUNT_INDEX)
            }

            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(SavedTripSql.CREATE_TABLE)
                connection.execSQL(SavedTripSql.CREATE_ACCOUNT_INDEX)
            }
        }
    }
}

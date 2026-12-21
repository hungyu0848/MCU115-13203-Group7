package com.example.wheretogo.auth

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.wheretogo.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Creates and deletes only a uniquely named test database; never opens accounts.db. */
@RunWith(AndroidJUnit4::class)
class SavedTripMigrationTest {
    private fun context(): Context = InstrumentationRegistry.getInstrumentation().targetContext.also {
        assumeTrue("Use the isolated QA package", it.packageName == "com.example.wheretogo.qa")
    }

    @Test fun v1AccountsSurviveMigrationAndTripReopen() {
        val context = context()
        val name = "qa_trip_migration_${UUID.randomUUID()}.db"
        check(!context.getDatabasePath(name).exists())
        try {
            createV1(context, name)
            fun open() = Room.databaseBuilder(context, AccountDatabaseCandidateV2::class.java, name)
                .addMigrations(AccountDatabaseCandidateV2.MIGRATION_1_2).build()
            var database = open()
            try {
                val account = requireNotNull(database.accounts().findById(1))
                assertEquals("qa_migration", account.account)
                assertArrayEquals(byteArrayOf(1, 2), account.salt)
                assertArrayEquals(byteArrayOf(3, 4), account.passwordHash)
                val point = Departure("景點", 25.0, 121.0)
                val snapshot = SavedTripSnapshot(TripConditions(point, AvailableTime.ONE_DAY, 500),
                    listOf(LocalAttraction("spot", point, "地址", emptySet(), 60, 0, "https://example.org")),
                    SavedRouteEstimate(5.0, 20, 60, 0, "直線距離估算"))
                val trips = SavedTrips(RoomSavedTripStorage(database.trips()))
                val id = trips.save(1, snapshot)
                assertNull(trips.read(2, id))
                assertFalse(trips.delete(2, id))
                database.close()
                database = open()
                val reopened = SavedTrips(RoomSavedTripStorage(database.trips()))
                assertEquals("spot", reopened.read(1, id)!!.snapshot.stops.single().id)
                assertEquals("直線距離估算", reopened.list(1).single().snapshot.estimate.methodDescription)
                val edited = SavedTripSnapshot(snapshot.conditions, snapshot.stops, snapshot.estimate,
                    "更新測試", outboundOnly = true, legTravelMinutes = listOf(20L))
                assertFalse(reopened.update(2, id, edited))
                assertTrue(reopened.update(1, id, edited))
                assertEquals(listOf(20L), reopened.read(1, id)?.snapshot?.legTravelMinutes)
                assertTrue(reopened.delete(1, id))
                assertNull(reopened.read(1, id))
                assertEquals("qa_migration", database.accounts().findById(1)?.account)
            } finally { database.close() }
        } finally { context.deleteDatabase(name) }
    }

    private fun createV1(context: Context, name: String) {
        val db: SQLiteDatabase = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        try {
            db.execSQL("CREATE TABLE `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `account` TEXT NOT NULL, `salt` BLOB NOT NULL, `passwordHash` BLOB NOT NULL, `algorithm` TEXT NOT NULL, `iterations` INTEGER NOT NULL, `keyBits` INTEGER NOT NULL)")
            db.execSQL("CREATE UNIQUE INDEX `index_accounts_account` ON `accounts` (`account`)")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'f02660a6c464a4b7c77eb7e31c858564')")
            db.execSQL("INSERT INTO accounts VALUES (?, ?, ?, ?, ?, ?, ?)", arrayOf(1, "qa_migration", byteArrayOf(1, 2), byteArrayOf(3, 4), "test", 10, 256))
            db.version = 1
        } finally { db.close() }
    }
}

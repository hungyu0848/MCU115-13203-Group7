package com.example.wheretogo

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import java.util.concurrent.Executors

@Entity(tableName = "usage_events")
internal data class UsageEvent(
    val action: String,
    val recordedAtMillis: Long,
    val durationMillis: Long? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0
)

@Entity(tableName = "feedback")
internal data class FeedbackNote(
    @PrimaryKey val id: String,
    val text: String,
    val recordedAtMillis: Long
)

@Dao
internal interface ProjectRecordDao {
    @Insert fun record(event: UsageEvent)
    @Insert fun save(note: FeedbackNote)
}

@Database(entities = [UsageEvent::class, FeedbackNote::class], version = 1, exportSchema = false)
internal abstract class ProjectRecordsDatabase : RoomDatabase() {
    abstract fun records(): ProjectRecordDao
}

internal object ProjectRecords {
    const val DATABASE_NAME = "project_records.db"
    private val work = Executors.newSingleThreadExecutor()
    private var database: ProjectRecordsDatabase? = null

    fun usage(context: Context, action: String, durationMillis: Long? = null) {
        val app = context.applicationContext
        val event = UsageEvent(action, System.currentTimeMillis(), durationMillis)
        work.execute {
            try {
                records(app).record(event)
            } catch (e: Exception) {
                Log.w("ProjectRecords", "Could not store a local usage event", e)
            }
        }
    }

    fun feedback(context: Context, note: FeedbackNote, completed: (Boolean) -> Unit) {
        val app = context.applicationContext
        work.execute {
            val saved = try {
                records(app).save(note)
                true
            } catch (_: Exception) {
                false
            }
            completed(saved)
        }
    }

    // All calls run on the single database worker.
    private fun records(context: Context): ProjectRecordDao {
        val current = database ?: Room.databaseBuilder(context, ProjectRecordsDatabase::class.java,
            DATABASE_NAME).build().also { database = it }
        return current.records()
    }
}

internal class PageUsage(private val context: Context) {
    private var page: String? = null
    private var enteredAt: Long? = null
    private var resumed = false

    fun show(next: String) {
        if (next == page) return
        closePage()
        page = next
        if (resumed) enteredAt = SystemClock.elapsedRealtime()
    }

    fun resume() {
        resumed = true
        if (page != null) enteredAt = SystemClock.elapsedRealtime()
    }

    fun pause() {
        resumed = false
        closePage()
    }

    private fun closePage() {
        val started = enteredAt ?: return
        enteredAt = null
        val current = page ?: return
        ProjectRecords.usage(context, "page:$current", SystemClock.elapsedRealtime() - started)
    }
}

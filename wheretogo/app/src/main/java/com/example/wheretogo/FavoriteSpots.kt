package com.example.wheretogo

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.IOException
import java.util.concurrent.Executors

/** Keeps the whole spot, so an online favourite still works without a connection. */
@Entity(tableName = "favorite_spots", primaryKeys = ["accountId", "spotId"])
internal data class FavoriteSpotEntity(val accountId: Long, val spotId: String, val spotJson: String)

@Dao
internal interface FavoriteSpotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun put(row: FavoriteSpotEntity)
    @Query("DELETE FROM favorite_spots WHERE accountId = :accountId AND spotId = :spotId")
    fun delete(accountId: Long, spotId: String)
    @Query("SELECT * FROM favorite_spots WHERE accountId = :accountId")
    fun list(accountId: Long): List<FavoriteSpotEntity>
}

/** Separate from accounts.db, so adding favourites needs no migration of accounts or saved trips. */
@Database(entities = [FavoriteSpotEntity::class], version = 1, exportSchema = false)
internal abstract class FavoriteSpotDatabase : RoomDatabase() {
    abstract fun favorites(): FavoriteSpotDao

    companion object {
        @Volatile private var shared: FavoriteSpotDatabase? = null

        fun get(context: Context): FavoriteSpotDatabase = shared ?: synchronized(this) {
            shared ?: Room.databaseBuilder(context.applicationContext, FavoriteSpotDatabase::class.java,
                "favorite_spots.db").build().also { shared = it }
        }
    }
}

/** Blocking storage; every call is scoped to one account. */
internal class FavoriteSpots(private val dao: FavoriteSpotDao) {
    fun set(accountId: Long, spot: LocalAttraction, favorite: Boolean) {
        require(accountId > 0 && !spot.isRest)
        if (favorite) dao.put(FavoriteSpotEntity(accountId, spot.id, SavedTripCodec.encodeSpot(spot)))
        else {
            dao.delete(accountId, spot.id)
            dao.delete(accountId, OnlineAttractions.OLD_PREFIX + spot.id.removePrefix(OnlineAttractions.PREFIX))
        }
    }

    /** One unreadable row must not hide the other favourites. */
    fun list(accountId: Long): List<LocalAttraction> = dao.list(accountId).mapNotNull {
        try { SavedTripCodec.decodeSpot(it.spotJson) } catch (_: IOException) { null }
    }.distinctBy { it.id }

    companion object {
        /** Current catalogue data wins over the stored copy; nearest to the departure first. */
        fun arrange(favorites: List<LocalAttraction>, catalogue: List<LocalAttraction>,
                    departure: Departure, query: String): List<LocalAttraction> {
            val current = catalogue.associateBy { it.id }
            return favorites.map { current[it.id] ?: it }.filter { PlanningCatalog.matches(it, query) }
                .sortedWith(compareBy<LocalAttraction> { PlanningCatalog.distanceKm(departure, it.location) }
                    .thenBy { it.id })
        }
    }
}

internal class FavoriteSpotsViewModel(application: Application) : AndroidViewModel(application) {
    /** Null until the stored favourites have been read. */
    data class State(val spots: List<LocalAttraction>? = null, val failed: Boolean = false)

    private val executor = Executors.newSingleThreadExecutor()
    private val storage by lazy { FavoriteSpots(FavoriteSpotDatabase.get(application).favorites()) }
    private val mutableState = MutableLiveData(State())
    val state: LiveData<State> = mutableState

    fun load(accountId: Long) {
        if (mutableState.value?.spots != null) return
        executor.execute {
            mutableState.postValue(try { State(storage.list(accountId)) } catch (_: Exception) { State(failed = true) })
        }
    }

    /** Shows the change at once; if storing it fails, goes back to what is really stored. */
    fun set(accountId: Long, spot: LocalAttraction, favorite: Boolean) {
        val before = mutableState.value?.spots
        val others = before?.filterNot { it.id == spot.id }
        // Not read yet right after signing in: the stored list is posted below instead.
        if (others != null) mutableState.value = State(if (favorite) others + spot else others)
        ProjectRecords.usage(getApplication(), if (favorite) "add_favorite" else "remove_favorite")
        executor.execute {
            try {
                storage.set(accountId, spot, favorite)
                if (before == null) mutableState.postValue(State(storage.list(accountId)))
            } catch (_: Exception) {
                mutableState.postValue(State(runCatching { storage.list(accountId) }.getOrDefault(before), failed = true))
            }
        }
    }

    fun clearFailure() {
        mutableState.value?.let { if (it.failed) mutableState.value = it.copy(failed = false) }
    }

    override fun onCleared() {
        // Let accepted changes finish.
        executor.shutdown()
    }
}

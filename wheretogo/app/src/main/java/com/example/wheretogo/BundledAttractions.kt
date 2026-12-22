package com.example.wheretogo

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.Reader
import java.util.concurrent.Executors

@Entity(tableName = "attractions", indices = [Index("revision")])
internal data class AttractionRow(@PrimaryKey val id: String, val revision: String, val payload: String)

@Entity(tableName = "catalogue_version")
internal data class CatalogueVersion(@PrimaryKey val singleton: Int = 1, val revision: String)

@Dao
internal interface AttractionDao {
    @Query("SELECT revision FROM catalogue_version WHERE singleton = 1")
    fun revision(): String?

    @Query("SELECT payload FROM attractions WHERE revision = :revision ORDER BY id")
    fun payloads(revision: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun putAttractions(rows: List<AttractionRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun putVersion(version: CatalogueVersion)
}

@Database(entities = [AttractionRow::class, CatalogueVersion::class], version = 1, exportSchema = false)
internal abstract class AttractionDatabase : RoomDatabase() {
    abstract fun attractions(): AttractionDao

    fun loadCatalogue(input: Reader): List<LocalAttraction> {
        val dao = attractions()
        runCatching {
            val bundle = JsonParser.parseReader(input).asJsonObject
            require(bundle.get("format").asInt == 1)
            val incoming = bundle.get("revision").asString
            val current = dao.revision()
            if (current == null || incoming > current) {
                val rows = bundle.getAsJsonArray("spots").map {
                    val place = parseAttraction(it.asJsonObject)
                    AttractionRow(place.id, incoming, it.toString())
                }
                require(rows.isNotEmpty() && rows.map { it.id }.toSet().size == rows.size)
                runInTransaction {
                    val installed = dao.revision()
                    if (installed == null || incoming > installed) {
                        dao.putAttractions(rows)
                        dao.putVersion(CatalogueVersion(revision = incoming))
                    }
                }
            }
        }
        val revision = dao.revision() ?: return PlanningCatalog.attractions
        return PlanningCatalog.attractions + dao.payloads(revision).map {
            parseAttraction(JsonParser.parseString(it).asJsonObject)
        }
    }
}

internal class BundledAttractions(application: Application) : AndroidViewModel(application) {
    val spots = MutableLiveData<List<LocalAttraction>>()
    private val worker = Executors.newSingleThreadExecutor()

    init {
        worker.execute {
            val db = Room.databaseBuilder(application, AttractionDatabase::class.java, "attractions.db").build()
            try {
                spots.postValue(application.assets.open("attractions.json").bufferedReader().use(db::loadCatalogue))
            } catch (_: Exception) {
                spots.postValue(PlanningCatalog.attractions)
            } finally {
                db.close()
            }
        }
    }

    override fun onCleared() {
        worker.shutdown()
    }

}

private fun parseAttraction(row: JsonObject): LocalAttraction {
    fun text(key: String) = row.get(key).asString
    val note = row.get("feeText")?.asString.orEmpty()
    val prices = row.getAsJsonArray("prices")?.map {
        val price = it.asJsonArray
        price[0].asString to price[1].asInt
    }.orEmpty()
    val fee = TicketPrice.resolve(note, prices, row.get("free")?.asBoolean == true)
    val windows = row.getAsJsonArray("windows").map {
        val window = it.asJsonObject
        OpeningWindow(window.get("days").asInt, window.get("start").asInt, window.get("end").asInt)
    }.filterNot(OpeningHours::isPlaceholder)
    val details = AttractionDetails(text("city"), text("description"), text("updated"), text("setting"),
        OpeningHours.withoutPlaceholder(text("hours")), windows, row.get("durationEstimated").asBoolean,
        OnlineAttractions.feeNote(note))
    val classes = row.getAsJsonArray("classes")?.mapTo(HashSet()) { it.asInt }.orEmpty()
    return LocalAttraction(text("id"),
        Departure(text("name"), row.get("latitude").asDouble, row.get("longitude").asDouble),
        OnlineAttractions.tidyAddress(text("address")), row.getAsJsonArray("tags").map { PlacePreference.valueOf(it.asString) }.toSet(),
        row.get("minutes").asInt, fee ?: 0, text("source"), feeKnown = fee != null, details = details,
        factory = SpotKind.isFactory(classes)).completed()
}

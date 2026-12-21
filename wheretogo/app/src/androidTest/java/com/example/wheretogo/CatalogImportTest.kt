package com.example.wheretogo

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogImportTest {
    @Test fun repeatedOrInvalidImportPreservesTheInstalledCatalogue() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bundled = context.assets.open("attractions.json").bufferedReader().use { it.readText() }
        val database = Room.inMemoryDatabaseBuilder(context, AttractionDatabase::class.java).build()
        try {
            val original = database.loadCatalogue(bundled.reader())
            assertEquals(250, original.size)
            assertEquals(original.size, original.map { it.id }.distinct().size)
            assertTrue(original.any { !it.feeKnown })
            val revision = requireNotNull(database.attractions().revision())
            assertEquals(original, database.loadCatalogue(bundled.reader()))
            val broken = """{"format":1,"revision":"9999-01-01","spots":[{"id":"invalid"}]}"""
            assertEquals(original, database.loadCatalogue(broken.reader()))
            assertEquals(revision, database.attractions().revision())
        } finally {
            database.close()
        }
    }
}

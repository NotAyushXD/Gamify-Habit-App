package com.ayushpant.habitquest.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val store = CampaignStore(db)
    private val day = LocalDate.of(2026, 12, 13)
    private val legacy = """{"version":1,"now":{"day":20800,"min":480},"db":{"companion":"sprigby","owned":[{"id":"sprigby","keeperMove":true}],"world":{"map":"gym-c7","badges":["c6"],"beaten":{},"seen":[]},"habits":[{"id":7,"name":"Private habit"}],"sessions":[{"id":9,"day":20800,"comp":"sprigby","scheduled":true}],"tasks":[],"journal":{"20800":{"score":4,"note":"First walk"}}}}"""

    @After fun close() = db.close()

    @Test fun migrationSeparatesJournalAndTrackerAndImportsOnce() = runBlocking {
        store.migrateLegacy(legacy)
        val row = db.journal().observeAll().first().single()
        assertEquals("First walk", row.note)
        assertEquals(4, row.score)
        val campaign = store.open()
        val payload = requireNotNull(campaign.payload)
        val json = JSONObject(payload)
        assertTrue(json.getJSONObject("db").getJSONArray("owned").getJSONObject(0).getBoolean("keeperMove"))
        assertFalse(payload.contains("Private habit"))
        assertFalse(json.getJSONObject("db").has("journal"))
        assertEquals("sprigby", json.getJSONObject("credits").getJSONArray("sessions").getJSONObject(0).getString("comp"))
        db.journal().save(row.copy(score = 5, note = "Edited"))
        store.migrateLegacy(legacy)
        assertEquals("Edited", db.journal().observeAll().first().single().note)
        assertFalse(store.write("stale", legacy))
        assertTrue(store.write(campaign.revision, legacy))
    }

    @Test fun backupReplacesDataTogetherAndInvalidatesPreviousWriters() = runBlocking {
        store.migrateLegacy(legacy)
        db.appState().put(AppState("test", "original"))
        val original = db.journal().observeAll().first().single()
        val backup = ProgressBackup(db)
        val bytes = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()
        val owner = store.open()
        db.appState().put(AppState("test", "changed"))
        db.journal().save(original.copy(score = null, note = "replacement"))
        db.journal().save(JournalEntry(day.minusDays(1), 2, ""))
        backup.restore(bytes.inputStream())
        assertEquals("original", db.appState().get("test"))
        assertEquals(listOf(original), db.journal().observeAll().first())
        assertEquals(owner.payload, db.campaign().get()!!.payload)
        assertFalse(store.write(owner.revision, legacy))
    }

    @Test fun corruptAndInvalidBackupsLeaveExistingRowsIntact() = runBlocking {
        store.migrateLegacy(legacy)
        val backup = ProgressBackup(db)
        val bytes = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()
        assertTrue(runCatching { backup.restore(bytes.copyOf(bytes.size / 2).inputStream()) }.isFailure)
        val file = JSONObject(String(bytes))
        val body = JSONObject(file.getString("data"))
        val journal = body.getJSONObject("tables").getJSONObject("journal_entry")
        journal.getJSONArray("rows").getJSONArray(0).put(1, 19)
        val data = body.toString().toByteArray()
        file.put("data", String(data)).put("sha256", MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) })
        assertTrue(runCatching { backup.restore(file.toString().byteInputStream()) }.isFailure)
        assertEquals(4, db.journal().observeAll().first().single().score)
        assertNotNull(db.campaign().get()!!.payload)
    }
}

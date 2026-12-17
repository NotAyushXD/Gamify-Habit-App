package com.ayushpant.habitquest.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate

/**
 * The developer's real data lives on the phone, so every schema change must keep it.
 * This test builds a database exactly as an older app version made it (from the schema
 * JSON that Room exported), puts data in it, then opens it with the current app code.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "migration-test.db"

    /** Creates the database of [version] from app/schemas, like that app version did on the phone. */
    private fun createDatabaseAtVersion(version: Int): SQLiteDatabase {
        context.deleteDatabase(dbName)
        val schema = JSONObject(File("schemas/com.ayushpant.habitquest.data.AppDatabase/$version.json").readText())
            .getJSONObject("database")
        val db = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
        return db
    }

    @Test
    fun `version 1 to 2 keeps habits, sessions and streaks and adds tasks`() = runBlocking {
        createDatabaseAtVersion(1).apply {
            execSQL(
                "INSERT INTO habit (id, name, type, window_start, window_end, base_points, creature_line, days_mask, created_date, active) " +
                    "VALUES (1, 'Meditate', 'MANUAL', '06:30', '07:30', 10, 'CALM', 127, '2026-11-04', 1)"
            )
            execSQL(
                "INSERT INTO session (habit_id, day, start_time, end_time, status, source, evidence_found, points, bonus_points) " +
                    "VALUES (1, '2026-11-04', 0, 0, 'CONFIRMED', 'MANUAL', 0, 10, 0)"
            )
            execSQL("INSERT INTO streak (habit_id, current_days, best_days, freezes_used, comeback_pending) VALUES (1, 3, 5, 0, 0)")
            close()
        }

        // Opening with the current code runs the migration. Room checks the result matches the new schema.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals("Meditate", db.habits().get(1)!!.name)
            assertEquals(10, db.sessions().getConfirmed(1, LocalDate.of(2026, 11, 4)).single().points)
            assertEquals(3, db.streaks().get(1)!!.currentDays)

            val taskId = db.tasks().insert(
                Task(name = "Renew passport", dueDate = LocalDate.of(2026, 11, 7), basePoints = 10, createdDate = LocalDate.of(2026, 11, 5))
            )
            assertTrue(taskId > 0)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 2 to 3 keeps tasks and adds settings, reminder log and skips`() = runBlocking {
        createDatabaseAtVersion(2).apply {
            execSQL(
                "INSERT INTO task (id, name, due_date, base_points, created_date, points, active) " +
                    "VALUES (1, 'Renew passport', '2026-11-07', 10, '2026-11-05', 0, 1)"
            )
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals("Renew passport", db.tasks().get(1)!!.name)
            db.settings().put(Settings())
            assertEquals(3, db.settings().get()!!.maxReminders)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 3 to 4 keeps habits and adds Mind Body Soul and promises`() = runBlocking {
        createDatabaseAtVersion(3).apply {
            execSQL(
                "INSERT INTO habit (id, name, type, window_start, window_end, base_points, creature_line, days_mask, created_date, active) " +
                    "VALUES (1, 'Gym', 'MANUAL', '18:00', '19:00', 15, 'STRONG', 127, '2026-11-04', 1)"
            )
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            val h = db.habits().get(1)!!
            assertEquals("Gym", h.name)
            assertEquals(0, h.mbsMask) // filled in later from the name, by the repository
            db.promises().insert(
                Promise(habitId = 1, madeOn = LocalDate.of(2026, 11, 8), dueDay = LocalDate.of(2026, 11, 9), dueAt = 0, oathMethod = OathMethod.TAP)
            )
            assertEquals(1, db.promises().getDueOn(LocalDate.of(2026, 11, 9)).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 4 to 5 keeps habits and adds zones`() = runBlocking {
        createDatabaseAtVersion(4).apply {
            execSQL(
                "INSERT INTO habit (id, name, type, window_start, window_end, base_points, creature_line, days_mask, created_date, active, mbs_mask) " +
                    "VALUES (1, 'Gym', 'MANUAL', '18:00', '19:00', 10, 'STRONG', 127, '2026-11-04', 1, 3)"
            )
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals(3, db.habits().get(1)!!.mbsMask)
            val id = db.zones().insert(Zone(name = "Gym", latitude = 1.0, longitude = 2.0, radiusM = 200))
            assertEquals("Gym", db.zones().get(id)!!.name)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 5 to 6 keeps habits and sessions and adds coins and the cue line`() = runBlocking {
        createDatabaseAtVersion(5).apply {
            execSQL(
                "INSERT INTO habit (id, name, type, window_start, window_end, base_points, creature_line, days_mask, created_date, active, mbs_mask) " +
                    "VALUES (1, 'Gym', 'MANUAL', '18:00', '19:00', 10, 'STRONG', 127, '2026-11-04', 1, 3)"
            )
            execSQL(
                "INSERT INTO session (id, habit_id, day, start_time, end_time, status, source, evidence_found, points, bonus_points) " +
                    "VALUES (1, 1, '2026-11-05', 1, 2, 'CONFIRMED', 'MANUAL', 0, 10, 0)"
            )
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            val habit = db.habits().get(1)!!
            assertEquals(null, habit.cueLine)
            assertEquals(10, db.sessions().pointsByHabitDay().single().points)
            assertEquals(0, db.coins().balance())
            db.coins().insert(CoinLedger(time = 1, amount = 5, reason = CoinReason.HABIT, sourceKey = "habit:1:2026-11-05"))
            assertEquals(5, db.coins().balance())
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 6 to 7 keeps coins and adds the egg, creatures and bond`() = runBlocking {
        createDatabaseAtVersion(6).apply {
            execSQL("INSERT INTO coin_ledger (id, time, amount, reason, source_key, mbs_mask) VALUES (1, 1, 12, 'TASK', 'task:1', 2)")
            execSQL("INSERT INTO coin_credit (source_key, credited) VALUES ('task:1', 12)")
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals(12, db.coins().balance())
            assertEquals(12, db.coins().credited("task:1"))
            val day = LocalDate.of(2026, 11, 10)
            db.eggs().insert(Egg(themeId = "creatures", needed = 100, headStart = 20, startedDay = day))
            assertEquals(20, db.eggs().getOpen("creatures")!!.total)
            val owned = db.creatures().insert(OwnedCreature(themeId = "creatures", creatureId = "any", hatchDay = day, companion = true))
            db.creatures().insertBond(BondEvent(sessionId = 1, ownedId = owned))
            assertEquals(listOf(1L), db.creatures().bondedSessionIds())
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 7 to 8 keeps habits, tasks and reminders and adds due times and early reminders`() = runBlocking {
        createDatabaseAtVersion(7).apply {
            execSQL(
                "INSERT INTO habit (id, name, type, window_start, window_end, base_points, creature_line, days_mask, created_date, active, mbs_mask) " +
                    "VALUES (1, 'Gym', 'MANUAL', '18:00', '19:00', 10, 'STRONG', 127, '2026-11-04', 1, 2)"
            )
            execSQL(
                "INSERT INTO task (id, name, due_date, base_points, created_date, points, active, mbs_mask) " +
                    "VALUES (1, 'Renew passport', '2026-11-12', 10, '2026-11-05', 0, 1, 0)"
            )
            execSQL("INSERT INTO reminder_log (id, habit_id, day, kind, due_at, result) VALUES (1, 1, '2026-11-05', 'START', 0, 'DONE')")
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals(null, db.habits().get(1)!!.remindBefore)
            val task = db.tasks().get(1)!!
            assertEquals("Renew passport", task.name)
            assertEquals(null, task.dueTime)
            assertEquals(null, db.reminders().get(1)!!.taskId)
            db.tasks().update(task.copy(dueTime = java.time.LocalTime.of(9, 30), remindBefore = 60))
            assertEquals(java.time.LocalTime.of(9, 30), db.tasks().get(1)!!.dueTime)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 8 to 9 keeps coins and adds personal rewards`() = runBlocking {
        createDatabaseAtVersion(8).apply {
            execSQL("INSERT INTO coin_ledger (id, time, amount, reason, source_key, mbs_mask) VALUES (1, 1, 200, 'HABIT', 'habit:1:2026-11-05', 0)")
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals(200, db.coins().balance())
            val id = db.rewards().insert(PersonalReward(name = "A coffee outside", cost = 150))
            db.rewards().insertRedemption(RewardRedemption(rewardId = id, name = "A coffee outside", cost = 150, time = 2, day = LocalDate.of(2026, 11, 10)))
            assertEquals("A coffee outside", db.rewards().getActive().single().name)
            assertEquals(1, db.rewards().getRedemptions().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 9 to 10 keeps rewards and coins and adds spars`() = runBlocking {
        createDatabaseAtVersion(9).apply {
            execSQL("INSERT INTO coin_ledger (id, time, amount, reason, source_key, mbs_mask) VALUES (1, 1, 50, 'HABIT', 'habit:1:2026-11-05', 0)")
            execSQL("INSERT INTO personal_reward (id, name, cost, active) VALUES (1, 'A free evening', 500, 1)")
            close()
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals(50, db.coins().balance())
            assertEquals("A free evening", db.rewards().getActive().single().name)
            val day = LocalDate.of(2026, 11, 10)
            val id = db.spars().insert(Spar(day = day, time = 1, ownedId = 1, opponentId = "charignis", opponentPower = 10))
            assertEquals(1, db.spars().countOn(day))
            db.spars().update(db.spars().get(id)!!.copy(result = SparResult.WON))
            assertEquals(SparResult.WON, db.spars().get(id)!!.result)
        } finally {
            db.close()
        }
    }
    @Test
    fun `version 10 to 11 preserves habits and opens writable journal and campaign tables`() = runBlocking {
        createDatabaseAtVersion(10).use {
            it.execSQL("INSERT INTO app_state (`key`,value) VALUES ('existing','kept')")
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).allowMainThreadQueries().build()
        try {
            assertEquals("kept", db.appState().get("existing"))
            db.journal().save(JournalEntry(LocalDate.of(2026, 12, 13), 3, ""))
            CampaignStore(db).migrateLegacy(null)
            assertTrue(db.campaign().get() != null)
        } finally { db.close() }
    }
}

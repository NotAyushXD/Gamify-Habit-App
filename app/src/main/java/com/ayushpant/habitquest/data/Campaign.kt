package com.ayushpant.habitquest.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Callable

@Entity(tableName = "campaign_save")
data class CampaignSave(@PrimaryKey val id: Int = 1, val revision: String, val payload: String?)

@Dao
interface CampaignDao {
    @Query("SELECT * FROM campaign_save WHERE id = 1") fun get(): CampaignSave?
    @Query("SELECT payload FROM campaign_save WHERE id = 1")
    fun observePayload(): kotlinx.coroutines.flow.Flow<String?>
    // A paid, still-confirmed check-in can start a new adventure before the first WebView visit.
    // Use the ledger timestamp, since a Journal edit can carry a much older session date.
    @Query("""
        SELECT MIN(s.day) FROM session AS s
        JOIN coin_ledger AS c ON c.source_key = 'habit:' || s.habit_id || ':' || s.day
        WHERE s.status = 'CONFIRMED' AND s.points > 0 AND c.reason = 'HABIT' AND c.amount > 0
          AND date(c.time / 1000, 'unixepoch', 'localtime') BETWEEN s.day AND date(s.day, '+1 day')
    """)
    fun firstRewardDay(): LocalDate?

    @Upsert fun put(save: CampaignSave)
    @Query("UPDATE campaign_save SET payload = :payload WHERE id = 1 AND revision = :revision")
    fun save(revision: String, payload: String): Int
}

/** A new World view (or a restore) takes ownership, so a closing view cannot overwrite it. */
class CampaignStore(private val db: AppDatabase) {
    fun open(): CampaignSave = db.runInTransaction(Callable {
        val current = checkNotNull(db.campaign().get())
        current.copy(revision = UUID.randomUUID().toString()).also(db.campaign()::put)
    })

    fun firstRewardDay(save: CampaignSave): LocalDate? =
        if (save.payload == null) db.campaign().firstRewardDay() else null

    fun migrateLegacy(raw: String?) = db.runInTransaction {
        if (db.campaign().get() != null) return@runInTransaction
        val save = raw?.let(::JSONObject)
        val journal = save?.getJSONObject("db")?.optJSONObject("journal")
        journal?.keys()?.forEach { key ->
            val row = journal.getJSONObject(key)
            val score = row.optInt("score").takeUnless { it == 0 }
            val note = row.optString("note").trim()
            if (score != null || note.isNotEmpty()) {
                db.journal().importEntry(JournalEntry(LocalDate.ofEpochDay(key.toLong()), score, note))
            }
        }
        db.campaign().put(CampaignSave(revision = UUID.randomUUID().toString(), payload = save?.let(::pack)))
    }

    fun write(revision: String, raw: String): Boolean =
        db.campaign().save(revision, pack(JSONObject(raw))) == 1

    companion object {
        fun validate(save: JSONObject) {
            require(save.getInt("version") == 1)
            val clock = save.getJSONObject("now")
            clock.getInt("day")
            require(clock.getInt("min") in 0..1439)
            val data = save.getJSONObject("db")
            data.getJSONArray("owned")
            val world = data.getJSONObject("world")
            world.getJSONArray("badges")
            world.getJSONArray("seen")
            world.getJSONObject("beaten")
            world.getString("map")
        }

        private fun pack(save: JSONObject): String {
            validate(save)
            val data = save.getJSONObject("db")
            val credits = JSONObject()
            // Only attribution at the time a habit was done belongs to the campaign.
            // Names, schedules, check-ins, task details and reflections come from their Room rows.
            for ((table, fields) in mapOf(
                "habits" to listOf("id", "deleted"),
                "sessions" to listOf("id", "comp", "scheduled", "ws", "we"),
                "tasks" to listOf("id", "doneDay", "comp"),
            )) {
                val rows = data.remove(table) as? JSONArray ?: JSONArray()
                credits.put(table, JSONArray().apply {
                    for (i in 0 until rows.length()) {
                        val row = rows.getJSONObject(i)
                        put(JSONObject(row, fields.toTypedArray()))
                    }
                })
            }
            data.remove("journal")
            save.put("credits", credits)
            return save.toString()
        }
    }
}

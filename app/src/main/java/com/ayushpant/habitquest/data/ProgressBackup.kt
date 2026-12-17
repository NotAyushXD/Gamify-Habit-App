package com.ayushpant.habitquest.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID

/** Portable snapshot of the app's Room tables, including ledger IDs, tracker links and progress. */
class ProgressBackup(private val room: AppDatabase) {
    private val limit = 64 * 1024 * 1024

    private fun tables(db: SupportSQLiteDatabase): List<String> = db.query(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT GLOB 'sqlite_*' " +
            "AND name NOT IN ('room_master_table','android_metadata','room_table_modification_log') ORDER BY name"
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    suspend fun export(output: OutputStream) = withContext(Dispatchers.IO) {
        val body = room.withTransaction {
            val db = room.openHelper.writableDatabase
            val contents = JSONObject()
            for (table in tables(db)) db.query("SELECT * FROM `$table`").use { c ->
                val rows = JSONArray()
                while (c.moveToNext()) rows.put(JSONArray().apply {
                    for (i in 0 until c.columnCount) put(when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                        Cursor.FIELD_TYPE_STRING -> c.getString(i)
                        else -> error("Unsupported value in $table")
                    })
                })
                contents.put(table, JSONObject().put("columns", JSONArray(c.columnNames.toList())).put("rows", rows))
            }
            JSONObject().put("schema", db.version).put("tables", contents).toString()
        }
        val file = JSONObject().put("format", "habit-quest-backup").put("version", 1)
            .put("sha256", digest(body.toByteArray())).put("data", body).toString().toByteArray()
        require(file.size <= limit) { "Backup exceeds the supported file size." }
        output.write(file)
        output.flush()
    }

    suspend fun restore(input: InputStream) = withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val count = input.read(chunk)
            if (count == -1) break
            require(buffer.size() + count <= limit) { "Backup is too large." }
            buffer.write(chunk, 0, count)
        }
        val file = JSONObject(buffer.toString("UTF-8"))
        require(file.getString("format") == "habit-quest-backup" && file.getInt("version") == 1)
        val body = file.getString("data")
        require(digest(body.toByteArray()) == file.getString("sha256")) { "Incomplete or damaged backup." }
        val data = JSONObject(body)
        val contents = data.getJSONObject("tables")
        room.withTransaction {
            val db = room.openHelper.writableDatabase
            val names = tables(db)
            val legacy = data.getInt("schema") == 10
            val imported = if (legacy) names - setOf("journal_entry", "campaign_save") else names
            require((legacy || data.getInt("schema") == db.version) && contents.keys().asSequence().toSet() == imported.toSet())
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            for (name in names) db.delete(name, null, null)
            for (name in imported) {
                val table = contents.getJSONObject(name)
                val cols = table.getJSONArray("columns").let { a -> List(a.length()) { a.getString(it) } }
                val schema = db.query("PRAGMA table_info(`$name`)").use { c ->
                    buildMap { while (c.moveToNext()) put(c.getString(1), c.getString(2)) }
                }
                require(cols.size == schema.size && cols.toSet() == schema.keys)
                val rows = table.getJSONArray("rows")
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONArray(i)
                    require(row.length() == cols.size)
                    val values = ContentValues()
                    cols.forEachIndexed { index, column ->
                        val value = row.get(index)
                        when {
                            value == JSONObject.NULL -> values.putNull(column)
                            schema[column] == "TEXT" && value is String -> values.put(column, value)
                            schema[column] == "INTEGER" && (value is Long || value is Int) -> values.put(column, (value as Number).toLong())
                            schema[column] == "REAL" && value is Number -> values.put(column, value.toDouble())
                            else -> error("Invalid $name column")
                        }
                    }
                    if (name == "journal_entry") JournalEntry(LocalDate.parse(values.getAsString("day")), values.getAsInteger("score"), values.getAsString("note"))
                    if (name == "campaign_save") {
                        require(values.getAsInteger("id") == 1)
                        values.getAsString("payload")?.let { CampaignStore.validate(JSONObject(it)) }
                        values.put("revision", UUID.randomUUID().toString())
                    }
                    db.insert(name, SQLiteDatabase.CONFLICT_ABORT, values)
                }
            }
            if (legacy) CampaignStore(room).migrateLegacy(if (data.isNull("legacyCampaign")) null else data.getString("legacyCampaign"))
            require(room.campaign().get() != null)
            db.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) }
        }
    }
}

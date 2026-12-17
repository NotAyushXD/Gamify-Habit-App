package com.ayushpant.habitquest.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Entity(tableName = "journal_entry")
data class JournalEntry(@PrimaryKey val day: LocalDate, val score: Int?, val note: String) {
    init {
        require(score == null || score in 1..5)
        require(note.length <= 160 && (score != null || note.isNotBlank()))
    }
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_entry ORDER BY day DESC")
    fun observeAll(): Flow<List<JournalEntry>>

    @Upsert suspend fun save(entry: JournalEntry)
    @Insert(onConflict = OnConflictStrategy.IGNORE) fun importEntry(entry: JournalEntry)
    @Query("DELETE FROM journal_entry WHERE day = :day")
    suspend fun remove(day: LocalDate)
}

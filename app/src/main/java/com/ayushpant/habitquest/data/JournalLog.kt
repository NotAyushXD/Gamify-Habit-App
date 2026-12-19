package com.ayushpant.habitquest.data

import androidx.annotation.MainThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.time.LocalDate

data class JournalPage(
    val entries: Map<LocalDate, JournalEntry>? = null,
    val failed: Set<LocalDate> = emptySet(),
    val pendingWrites: Set<LocalDate> = emptySet(),
)

/** The app owns the writer so leaving the Journal cannot cancel the last keystroke. */
class JournalLog(private val dao: JournalDao, private val repo: HabitRepository, private val scope: CoroutineScope) {
    private class Edit(val entry: JournalEntry?, var saved: Boolean = false, var failed: Boolean = false)

    private val edits = mutableMapOf<LocalDate, Edit>()
    private var disk: Map<LocalDate, JournalEntry>? = null
    private val writes = Channel<Unit>(Channel.CONFLATED)
    private val page = MutableStateFlow(JournalPage())
    val state = page.asStateFlow()

    private val pending = MutableStateFlow<Map<Pair<Long, LocalDate>, Boolean>>(emptyMap())
    val pendingChecks = pending.asStateFlow()
    private val checkFailures = Channel<String>(Channel.CONFLATED)
    val checkErrors = checkFailures.receiveAsFlow()
    private val erasedChecks = mutableMapOf<Pair<Long, LocalDate>, JournalChange>()

    /** A second tap on an erased square restores its original sessions, times and bonds. */
    @MainThread fun checkIn(habitId: Long, day: LocalDate, done: Boolean) {
        val key = habitId to day
        if (key in pending.value) return
        pending.value += key to done
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val previous = erasedChecks[key]
                if (done && previous != null) {
                    val restored = withContext(Dispatchers.IO) { repo.undoJournalChange(previous) }
                    if (!restored) checkFailures.trySend("Check-in changed. Tap the square again.")
                    erasedChecks.remove(key)
                } else {
                    val change = withContext(Dispatchers.IO) { repo.setJournalDone(habitId, day, done) }
                    if (!done && change != null) erasedChecks[key] = change
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                checkFailures.trySend("Couldn’t save this check-in. Tap the square again.")
            } finally {
                pending.value -= key
            }
        }
    }

    init {
        scope.launch(Dispatchers.Main.immediate) {
            dao.observeAll().collect { rows ->
                disk = rows.associateBy { it.day }
                publish()
            }
        }
        scope.launch(Dispatchers.Main.immediate) {
            for (signal in writes) {
                for ((day, edit) in edits.toMap()) {
                    if (edit.saved || edit.failed || edits[day] !== edit) continue
                    try {
                        if (edit.entry == null) dao.remove(day) else dao.save(edit.entry)
                        edit.saved = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        edit.failed = true
                    }
                    publish()
                }
            }
        }
    }

    @MainThread fun score(day: LocalDate, value: Int?) = change(day, value, state.value.entries?.get(day)?.note.orEmpty())
    @MainThread fun note(day: LocalDate, value: String) = change(day, state.value.entries?.get(day)?.score, value)
    @MainThread fun retry(day: LocalDate) {
        edits[day]?.failed = false
        publish()
        writes.trySend(Unit)
    }

    private fun change(day: LocalDate, score: Int?, note: String) {
        if (disk == null) return
        val entry = if (score == null && note.isBlank()) null else JournalEntry(day, score, note)
        edits[day] = Edit(entry)
        publish()
        writes.trySend(Unit)
    }

    private fun publish() {
        val stored = disk ?: return
        // Keep a new edit visible until both its write and Room's observation have caught up.
        edits.entries.removeAll { (day, edit) -> edit.saved && stored[day] == edit.entry }
        val visible = stored.toMutableMap()
        for ((day, edit) in edits) {
            if (edit.entry == null) visible.remove(day) else visible[day] = edit.entry
        }
        page.value = JournalPage(visible, edits.filterValues { it.failed }.keys, edits.keys.toSet())
    }
}

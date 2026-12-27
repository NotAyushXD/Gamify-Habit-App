package com.ayushpant.habitquest.data

import com.ayushpant.habitquest.scoring.PauseRules
import java.time.LocalDate

/** Saves the easy-week pauses in app_state (no schema change) and keeps [PauseRules] in step. */
class PauseStore(private val dao: AppStateDao, private val onChange: () -> Unit = {}) {
    suspend fun load() { PauseRules.set(PauseRules.decode(dao.get(KEY))) }

    suspend fun start(today: LocalDate, days: Int) = save(PauseRules.withPause(PauseRules.all(), today, days))

    suspend fun end(today: LocalDate) = save(PauseRules.withEnd(PauseRules.all(), today))

    private suspend fun save(value: List<Pair<LocalDate, LocalDate>>) {
        PauseRules.set(value) // first, so the screens that wake on the row below already see it
        dao.put(AppState(KEY, PauseRules.encode(value)))
        onChange()
    }

    companion object { const val KEY = "easy_week_pauses" }
}

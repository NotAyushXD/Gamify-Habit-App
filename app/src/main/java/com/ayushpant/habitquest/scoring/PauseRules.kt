package com.ayushpant.habitquest.scoring

import java.time.LocalDate

/*
 * "Easy week": the user pauses their habits for a few days (illness, travel, a bad week).
 * A paused day is treated like a day a habit is not scheduled: no miss, no streak loss, no reminders,
 * and it does not count toward the daily bonus. Past pauses are never removed, so replays stay the same.
 * Pure Kotlin. The ranges are loaded once when the app process starts (see HabitQuestApp).
 */
object PauseRules {
    const val MAX_DAYS = 14

    @Volatile
    private var ranges: List<Pair<LocalDate, LocalDate>> = emptyList()

    fun covers(date: LocalDate): Boolean = ranges.any { date >= it.first && date <= it.second }

    fun all(): List<Pair<LocalDate, LocalDate>> = ranges

    fun set(value: List<Pair<LocalDate, LocalDate>>) { ranges = value }

    /** The last paused day if [today] is paused, else null. */
    fun activeUntil(today: LocalDate): LocalDate? = ranges.filter { today >= it.first && today <= it.second }.maxOfOrNull { it.second }

    /** A pause from [today] for [days] days (1..[MAX_DAYS]) added to [current]. Never changes earlier days. */
    fun withPause(current: List<Pair<LocalDate, LocalDate>>, today: LocalDate, days: Int): List<Pair<LocalDate, LocalDate>> =
        current + (today to today.plusDays(days.coerceIn(1, MAX_DAYS).toLong() - 1))

    /** Ends the pause that covers [today]: today and later are no longer paused, yesterday and before keep it. */
    fun withEnd(current: List<Pair<LocalDate, LocalDate>>, today: LocalDate): List<Pair<LocalDate, LocalDate>> =
        current.mapNotNull { r ->
            when {
                today < r.first || today > r.second -> r
                r.first >= today -> null
                else -> r.first to today.minusDays(1)
            }
        }

    fun encode(value: List<Pair<LocalDate, LocalDate>>): String = value.joinToString(";") { "${it.first}/${it.second}" }

    fun decode(text: String?): List<Pair<LocalDate, LocalDate>> =
        text.orEmpty().split(";").filter { it.contains("/") }.mapNotNull {
            runCatching { LocalDate.parse(it.substringBefore("/")) to LocalDate.parse(it.substringAfter("/")) }.getOrNull()
        }
}

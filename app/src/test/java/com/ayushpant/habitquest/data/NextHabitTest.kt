package com.ayushpant.habitquest.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextHabitTest {
    private val friday = LocalDate.of(2026, 12, 18)
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun row(id: Long, hour: Int, mask: Int = 31) = HabitToday(
        Habit(id = id, name = "Habit $id", windowStart = LocalTime.of(hour, 0), windowEnd = LocalTime.of(hour + 1, 0),
            basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = mask, createdDate = friday),
        true, null, emptyList(), 0
    )
    private fun promise(id: Long, days: Long, hour: Int) = Promise(
        habitId = id, madeOn = friday, dueDay = friday.plusDays(days),
        dueAt = friday.plusDays(days).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
        oathMethod = OathMethod.TAP, oathText = null,
    )
    @Test fun nextVisitFollowsScheduleThenTimeEvenAcrossAWeekend() {
        val next = nextHabit(friday, listOf(row(1, 18), row(2, 8)), emptyList(), zone)!!
        assertEquals(friday.plusDays(3), next.date)
        assertEquals(2L, next.habit.id)
        assertEquals(friday.plusWeeks(1), nextHabit(friday, listOf(row(3, 12, 16)), emptyList(), zone)?.date)
        assertNull(nextHabit(friday, emptyList(), emptyList(), zone))
    }
    @Test fun anOpenPromiseOverridesTheWindowAndCanFallOnARestDay() {
        val rows = listOf(row(1, 8))
        val saturday = promise(1, 1, 11)
        val next = nextHabit(friday, rows, listOf(saturday), zone)!!
        assertEquals(saturday.dueDay, next.date)
        assertEquals(LocalTime.of(11, 0), next.time)
        assertEquals(true, next.promised)
        val monday = nextHabit(friday, rows,
            listOf(saturday.copy(status = PromiseStatus.BROKEN), promise(1, 3, 17)), zone)!!
        assertEquals(friday.plusDays(3), monday.date)
        assertEquals(LocalTime.of(17, 0), monday.time)
    }
}

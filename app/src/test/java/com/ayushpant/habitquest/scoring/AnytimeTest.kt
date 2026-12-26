package com.ayushpant.habitquest.scoring

import com.ayushpant.habitquest.data.ReminderKind
import com.ayushpant.habitquest.reminders.PlanHabit
import com.ayushpant.habitquest.reminders.ReminderRules
import com.ayushpant.habitquest.reminders.planDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AnytimeTest {
    @Test fun `an anytime habit earns full timing points at any hour`() {
        for (h in listOf(0, 6, 13, 21, 23)) {
            assertEquals(1.0, timingFactor(LocalTime.of(h, 30), ANYTIME_START, ANYTIME_END), 0.0)
        }
        assertTrue(isAnytime(ANYTIME_START, ANYTIME_END))
        assertFalse(isAnytime(LocalTime.of(7, 0), LocalTime.of(8, 0)))
        assertEquals("Anytime", windowLabel(ANYTIME_START, ANYTIME_END))
        assertEquals("07:00–08:00", windowLabel(LocalTime.of(7, 0), LocalTime.of(8, 0)))
    }

    @Test fun `an anytime habit gets one reminder in the evening and no midnight or last-chance popup`() {
        val rules = ReminderRules(true, LocalTime.of(23, 30), LocalTime.of(6, 0), true, 3)
        val habit = PlanHabit(1, ANYTIME_START, ANYTIME_END, scheduled = true, done = false, skipped = false)
        val planned = planDay(LocalDate.of(2026, 12, 26), listOf(habit), emptyList(), rules)
        val mine = planned.filter { it.habitId == 1L }
        assertEquals(listOf(ReminderKind.START), mine.map { it.kind })
        assertEquals(LocalTime.of(19, 0), mine.single().at.toLocalTime())
    }
}

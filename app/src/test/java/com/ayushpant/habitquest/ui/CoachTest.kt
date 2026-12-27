package com.ayushpant.habitquest.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoachTest {
    @Test fun `the first step waits until a habit is done, then moves on`() {
        assertEquals(CoachStep.CHECK_IN, nextCoachStep(CoachStep.CHECK_IN, anyHabitDone = false))
        assertEquals(CoachStep.FIRST_WIN, nextCoachStep(CoachStep.CHECK_IN, anyHabitDone = true))
    }

    @Test fun `later steps only move when the user taps, and no coaching stays none`() {
        assertEquals(CoachStep.FIRST_WIN, nextCoachStep(CoachStep.FIRST_WIN, anyHabitDone = true))
        assertEquals(CoachStep.WORLD, nextCoachStep(CoachStep.WORLD, anyHabitDone = true))
        assertNull(nextCoachStep(null, anyHabitDone = true))
    }

    @Test fun `starting habits are anytime, every day and have a dimension`() {
        for (name in START_HABITS) {
            val h = startingHabit(name, java.time.LocalDate.of(2026, 12, 28))
            assertEquals(true, com.ayushpant.habitquest.scoring.isAnytime(h.windowStart, h.windowEnd))
            assertEquals(com.ayushpant.habitquest.scoring.EVERY_DAY_MASK, h.daysMask)
            assertEquals("$name should get a Mind, Body or Soul suggestion", true, h.mbsMask != 0)
        }
    }
}

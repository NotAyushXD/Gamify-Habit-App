package com.ayushpant.habitquest.scoring

import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseRulesTest {
    private val d = LocalDate.of(2026, 12, 28) // a Monday

    @After fun reset() = PauseRules.set(emptyList())

    @Test fun `a paused day is not scheduled even when the habit is`() {
        assertTrue(isScheduledOn(EVERY_DAY_MASK, d))
        PauseRules.set(PauseRules.withPause(emptyList(), d, 3))
        assertFalse(isScheduledOn(EVERY_DAY_MASK, d))
        assertFalse(isScheduledOn(EVERY_DAY_MASK, d.plusDays(2)))
        assertTrue(isScheduledOn(EVERY_DAY_MASK, d.plusDays(3)))
        assertTrue(isScheduledOn(EVERY_DAY_MASK, d.minusDays(1)))
    }

    @Test fun `ending a pause keeps the past and frees today`() {
        val ranges = PauseRules.withPause(emptyList(), d, 7)
        val ended = PauseRules.withEnd(ranges, d.plusDays(2))
        PauseRules.set(ended)
        assertTrue(PauseRules.covers(d.plusDays(1)))
        assertFalse(PauseRules.covers(d.plusDays(2)))
        assertNull(PauseRules.activeUntil(d.plusDays(2)))
        // Ending on the first day removes the pause completely.
        assertEquals(emptyList<Pair<LocalDate, LocalDate>>(), PauseRules.withEnd(ranges, d))
    }

    @Test fun `a pause never lasts longer than the maximum and survives saving`() {
        val long = PauseRules.withPause(emptyList(), d, 99)
        assertEquals(d.plusDays(PauseRules.MAX_DAYS - 1L), long.single().second)
        assertEquals(long, PauseRules.decode(PauseRules.encode(long)))
        assertEquals(emptyList<Pair<LocalDate, LocalDate>>(), PauseRules.decode("garbage;1/2"))
    }
}

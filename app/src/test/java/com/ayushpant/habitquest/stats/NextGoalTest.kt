package com.ayushpant.habitquest.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextGoalTest {
    @Test fun `the egg wins when it is the closest`() {
        val g = nextGoal(eggCoinsLeft = 20, pointsToLevel = 90, nextLevel = 3, streak = 0, doneToday = false)!!
        assertEquals("🥚", g.emoji)
        assertEquals("2 more check-ins and your egg hatches", g.text)
    }

    @Test fun `one check-in left says one`() {
        val g = nextGoal(eggCoinsLeft = 5, pointsToLevel = 90, nextLevel = 3, streak = 0, doneToday = false)!!
        assertEquals("One more check-in and your egg hatches", g.text)
    }

    @Test fun `a streak gift one day away comes first and points at today or tomorrow`() {
        val open = nextGoal(eggCoinsLeft = 200, pointsToLevel = 90, nextLevel = 3, streak = 2, doneToday = false)!!
        assertEquals("🔥", open.emoji)
        assertEquals("Check in today: 3-day streak gift", open.text)
        val done = nextGoal(eggCoinsLeft = 200, pointsToLevel = 90, nextLevel = 3, streak = 2, doneToday = true)!!
        assertEquals("Back tomorrow: 3-day streak gift", done.text)
    }

    @Test fun `level is the fallback and a tie prefers the streak`() {
        val level = nextGoal(eggCoinsLeft = null, pointsToLevel = 30, nextLevel = 2, streak = 400, doneToday = false)!!
        assertEquals("30 points to Level 2", level.text)
        val tie = nextGoal(eggCoinsLeft = 10, pointsToLevel = 10, nextLevel = 2, streak = 2, doneToday = false)!!
        assertEquals("🔥", tie.emoji)
    }

    @Test fun `a new user with a habit always has something to aim for`() {
        assertNotNull(nextGoal(eggCoinsLeft = null, pointsToLevel = 50, nextLevel = 2, streak = 0, doneToday = false))
        assertTrue(nextGoal(eggCoinsLeft = null, pointsToLevel = 0, nextLevel = 2, streak = 400, doneToday = false) == null)
    }
}

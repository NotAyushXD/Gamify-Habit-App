package com.ayushpant.habitquest.stats

import com.ayushpant.habitquest.scoring.ScoringConfig

/*
 * The "what is next" line on Today: the nearest reward the user can reach, so every day has a reason
 * to come back. Pure Kotlin, unit tested. Never negative: it only points forward.
 */

data class NextGoal(val emoji: String, val text: String)

/**
 * @param eggCoinsLeft coins still needed to hatch the open egg, or null if there is no egg
 * @param pointsToLevel points needed for the next level
 * @param streak the longest current streak among the habits (today counts once done)
 * @param doneToday true when everything planned today is done
 */
fun nextGoal(
    eggCoinsLeft: Int?,
    pointsToLevel: Int,
    nextLevel: Int,
    streak: Int,
    doneToday: Boolean,
    cfg: ScoringConfig = ScoringConfig.DEFAULT,
): NextGoal? {
    val perCheckIn = cfg.basePoints.coerceAtLeast(1)
    fun checkIns(points: Int) = (points + perCheckIn - 1) / perCheckIn

    data class Option(val distance: Int, val rank: Int, val goal: NextGoal)
    val options = mutableListOf<Option>()

    if (eggCoinsLeft != null && eggCoinsLeft > 0) {
        val n = checkIns(eggCoinsLeft)
        options += Option(n, 1, NextGoal("🥚", if (n == 1) "One more check-in and your egg hatches" else "$n more check-ins and your egg hatches"))
    }
    val milestone = cfg.streakMilestones.firstOrNull { it > streak }
    if (milestone != null) {
        val days = milestone - streak
        val text = when {
            days == 1 && !doneToday -> "Check in today: $milestone-day streak gift"
            days == 1 -> "Back tomorrow: $milestone-day streak gift"
            else -> "$days more days for a $milestone-day streak gift"
        }
        options += Option(days, 0, NextGoal("🔥", text))
    }
    if (pointsToLevel > 0) {
        options += Option(checkIns(pointsToLevel), 2, NextGoal("⭐", "$pointsToLevel points to Level $nextLevel"))
    }
    return options.minWithOrNull(compareBy({ it.distance }, { it.rank }))?.goal
}

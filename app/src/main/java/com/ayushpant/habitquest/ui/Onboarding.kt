package com.ayushpant.habitquest.ui

import android.content.Context
import androidx.core.content.edit
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.balance.suggestDimensions
import com.ayushpant.habitquest.data.CreatureLine
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.scoring.ANYTIME_END
import com.ayushpant.habitquest.scoring.ANYTIME_START
import com.ayushpant.habitquest.scoring.EVERY_DAY_MASK
import com.ayushpant.habitquest.scoring.ScoringConfig
import java.time.LocalDate

/*
 * Learning by doing: after the start screen a new user is walked through three short steps on Today
 * (check in, see the first win, see the World). Pure rules here, a card in TodayScreen shows them.
 * The step lives in SharedPreferences like the welcome flag. Nobody who already has habits ever sees it.
 */

enum class CoachStep { CHECK_IN, FIRST_WIN, WORLD }

/** CHECK_IN moves on by itself once any habit is done; the other steps move on when the user taps. */
fun nextCoachStep(step: CoachStep?, anyHabitDone: Boolean): CoachStep? = when (step) {
    CoachStep.CHECK_IN -> if (anyHabitDone) CoachStep.FIRST_WIN else CoachStep.CHECK_IN
    else -> step
}

object Coach {
    private const val PREFS = "welcome"
    private const val KEY = "coach_step"

    fun get(context: Context): CoachStep? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.let { runCatching { CoachStep.valueOf(it) }.getOrNull() }

    fun set(context: Context, step: CoachStep?) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
        if (step == null) remove(KEY) else putString(KEY, step.name)
    }
}

/** The habits offered on the start screen. One tap adds them as Anytime habits, so a late check-in still pays in full. */
internal val START_HABITS = listOf("Gym", "Read", "Meditate", "Sleep 7+ hours")

internal fun startingHabit(name: String, today: LocalDate): Habit = Habit(
    name = name, windowStart = ANYTIME_START, windowEnd = ANYTIME_END,
    basePoints = ScoringConfig.DEFAULT.basePoints, creatureLine = CreatureLine.CALM, // the repository sets the real line
    daysMask = EVERY_DAY_MASK, createdDate = today, mbsMask = maskOf(suggestDimensions(name)),
)

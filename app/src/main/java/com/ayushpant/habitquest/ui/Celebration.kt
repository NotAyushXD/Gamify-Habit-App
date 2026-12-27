package com.ayushpant.habitquest.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.ayushpant.habitquest.data.PromiseStatus
import com.ayushpant.habitquest.data.TodayData
import com.ayushpant.habitquest.stats.streakMilestone
import kotlin.math.sin
import kotlin.random.Random

/** What to celebrate. [big] = a milestone, a perfect day, a kept promise or a new level. */
data class Celebration(
    val id: Long, val title: String, val subtitle: String, val big: Boolean,
    val sessionId: Long? = null, val completedTaskId: Long? = null
)

/**
 * Compares Today before and after a change, and returns what to celebrate when something was
 * just finished (null otherwise). The most special moment wins.
 */
fun celebrationFor(before: TodayData, after: TodayData): Celebration? {
    if (before.day != after.day) return null
    val wasDone = before.habits.filter { it.isDone }.map { it.habit.id }.toSet()
    val habit = after.habits.firstOrNull { it.isDone && it.habit.id !in wasDone }
    val taskWasDone = before.tasks.filter { it.isDone }.map { it.task.id }.toSet()
    val task = after.tasks.firstOrNull { it.isDone && it.task.id !in taskWasDone }
    if (habit == null && task == null) return null

    val points = habit?.points ?: task!!.points
    val coins = after.coins - before.coins
    // While the very first egg is growing, show how far it is: it is the first thing a new user works toward.
    val firstEgg = after.rewards.egg?.takeIf { it.number == 1 && before.rewards.egg?.number == 1 && after.rewards.starterChoices.isEmpty() }
    val eggPart = firstEgg?.let { " · Egg ${(it.progress * 100).toInt()}%" } ?: ""
    val gain = "+$points points" + (if (coins > 0) " · +$coins coins" else "") + eggPart
    // Finishing the last habit also pays the daily bonus: say so in every receipt, not only the plain one.
    val perfectDay = after.dailyBonus > 0 && before.dailyBonus == 0
    val gainWithBonus = gain + if (perfectDay) " · Perfect day +${after.dailyBonus}" else ""
    // Kept promises share the bonus column. Don't label those points as a comeback.
    val comeback = habit?.takeIf { it.promise == null }?.done?.sumOf { it.bonusPoints } ?: 0
    val id = System.nanoTime()
    val level = after.level
    val milestone = habit?.let { streakMilestone(it.streakDays) }
    val hatched = after.rewards.owned.drop(before.rewards.owned.size).firstOrNull()
    // An egg hatched with no new creature: the collection was already complete, coins instead.
    // (No egg before = the very first egg just appeared; that is not a hatch.)
    val eggBefore = before.rewards.egg?.number
    val eggDone = eggBefore != null && (after.rewards.egg?.number ?: 0) > eggBefore
    val starterNow = after.rewards.starterChoices.isNotEmpty() && before.rewards.starterChoices.isEmpty()
    val result = when {
        starterNow -> Celebration(id, "🥚 It hatched!", "Choose your starter! $gain", big = true)
        hatched != null -> Celebration(id, "🥚 It hatched!", after.rewards.theme.text.hatched(hatched.def.name, hatched.def.dimension) + " $gain", big = true)
        eggDone -> Celebration(id, "🎉 It hatched!", "${after.rewards.theme.text.fullCollection} $gain", big = true)
        level.number > before.level.number -> Celebration(id, "Level ${level.number}!", "You are now: ${level.title} · $gainWithBonus", big = true)
        milestone != null -> Celebration(id, "🔥 $milestone-day streak!", "${habit.habit.name}, $milestone days in a row. Incredible. $gainWithBonus", big = true)
        habit?.promise?.status == PromiseStatus.KEPT -> Celebration(id, "🤝 Promise kept!", "You did what you said you would. $gain", big = true)
        comeback > 0 -> Celebration(id, "Welcome back", gain, big = false)
        after.dailyBonus > 0 && before.dailyBonus == 0 -> Celebration(id, "Daily habit bonus", "$gain · ${after.dailyBonus} bonus points", big = false)
        else -> Celebration(id, "${habit?.habit?.name ?: task!!.task.name} logged", gain, big = false)
    }
    return result.copy(
        // A comeback can also level you up. Keep both in a single check-in receipt.
        subtitle = if (comeback > 0) "${result.subtitle} · Includes $comeback comeback points" else result.subtitle,
        sessionId = habit?.done?.singleOrNull()?.id,
        completedTaskId = if (habit == null) task?.task?.id else null
    )
}

@Composable
internal fun CheckInReceipt(c: Celebration, onUndo: (() -> Unit)?, onDone: () -> Unit) {
    val accessibility = LocalAccessibilityManager.current
    val view = LocalView.current
    LaunchedEffect(c.id) {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        val duration = if (onUndo != null) 5200L else if (c.big) 3800L else 2400L
        kotlinx.coroutines.delay(accessibility?.calculateRecommendedTimeoutMillis(duration, containsText = true, containsControls = onUndo != null) ?: duration)
        onDone()
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).glass(selected = true, radius = 16)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("✓", color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(c.title, style = MaterialTheme.typography.labelLarge)
            Text(c.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onUndo != null) {
            TextButton(onClick = { onUndo(); onDone() }) { Text("Undo") }
        }
    }
}

private data class Particle(val x: Float, val speed: Float, val drift: Float, val size: Float, val spin: Float, val color: Color, val delay: Float)

private val CONFETTI_COLORS = listOf(
    Color(0xFF30D158), Color(0xFF0A84FF), Color(0xFFFF9F0A), Color(0xFFFF453A),
    Color(0xFFBF5AF2), Color(0xFFFFD60A), Color(0xFF40C8E0),
)

/** Leave the list and its undo action visible while celebrating a milestone. */
@Composable
internal fun MilestoneConfetti(id: Long) {
    val particles = remember(id) {
        List(48) {
            Particle(
                x = Random.nextFloat(), speed = 0.7f + Random.nextFloat() * 0.8f, drift = (Random.nextFloat() - 0.5f) * 0.15f,
                size = 6f + Random.nextFloat() * 10f, spin = Random.nextFloat() * 720f,
                color = CONFETTI_COLORS.random(), delay = Random.nextFloat() * 0.25f,
            )
        }
    }
    val fall = remember(id) { Animatable(0f) }
    LaunchedEffect(id) { fall.animateTo(1f, tween(durationMillis = 1800, easing = LinearEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        for (p in particles) {
            val t = ((fall.value - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val y = -0.05f * size.height + t * p.speed * size.height * 1.1f
            val x = (p.x + p.drift * sin(t * 12f)) * size.width
            rotate(p.spin * t, pivot = Offset(x, y)) {
                drawRect(p.color.copy(alpha = 1f - t * 0.6f), topLeft = Offset(x, y), size = Size(p.size, p.size * 0.6f))
            }
        }
    }
}

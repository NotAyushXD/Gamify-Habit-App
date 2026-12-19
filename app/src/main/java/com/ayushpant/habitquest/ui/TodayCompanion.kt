package com.ayushpant.habitquest.ui

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ayushpant.habitquest.data.HabitToday
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal enum class CompanionMood(val label: String) {
    QUIET("Quiet"), STEADY("Steady"), HAPPY("Happy")
}

internal fun companionMood(habits: List<HabitToday>, time: LocalTime): CompanionMood {
    val planned = habits.filter { it.scheduledToday && (it.isDone || it.skip == null) }
    val logged = planned.count { it.isDone }
    return when {
        planned.isEmpty() -> CompanionMood.STEADY
        logged * 2 >= planned.size -> CompanionMood.HAPPY
        logged == 0 && planned.all { time > it.habit.windowEnd } -> CompanionMood.QUIET
        else -> CompanionMood.STEADY
    }
}

@Composable
internal fun TodayCompanion(partner: String, mood: CompanionMood, checkIns: Int, onCollection: () -> Unit) {
    val name = partner.replaceFirstChar { it.uppercase() }
    val assets = LocalContext.current.assets
    val portrait by produceState<Bitmap?>(null, partner, assets) {
        value = withContext(Dispatchers.IO) {
            if (partner in setOf("sprigby", "cindle", "shellby")) {
                assets.open("vale/art/portraits/$partner.webp").use { BitmapFactory.decodeStream(it) }
            } else {
                val ids = assets.open("partners/index.json").bufferedReader().use { JSONArray(it.readText()) }
                val index = (0 until ids.length()).firstOrNull { ids.getString(it) == partner } ?: return@withContext null
                assets.open("partners/icons.png").use {
                    val atlas = BitmapFactory.decodeStream(it)
                    Bitmap.createBitmap(atlas, index % 6 * 128, index / 6 * 128, 128, 128).also { atlas.recycle() }
                }
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val motionEnabled = ValueAnimator.areAnimatorsEnabled()
    val pose = remember { Animatable(0f) }
    var gesture by remember { mutableStateOf(mood) }
    var previousCount by remember { mutableIntStateOf(checkIns) }
    LaunchedEffect(lifecycle, portrait, mood, checkIns, motionEnabled) {
        if (portrait == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            pose.snapTo(0f)
            gesture = if (checkIns > previousCount) CompanionMood.HAPPY else mood
            previousCount = checkIns
            if (motionEnabled) {
                val length = if (gesture == CompanionMood.HAPPY) 880 else 1300
                pose.animateTo(0f, keyframes {
                    durationMillis = length
                    if (gesture == CompanionMood.HAPPY) {
                        -.30f at 100 using FastOutSlowInEasing
                        1f at 290 using FastOutSlowInEasing
                        -.16f at 460 using FastOutSlowInEasing
                        .38f at 630 using FastOutSlowInEasing
                    } else {
                        1f at 530 using FastOutSlowInEasing
                    }
                    0f at length
                })
            }
        }
    }

    val grounded = partner in setOf("shellby", "rippleshell", "tidecannon", "sprigby", "sprigbud", "sprigbloom")
    Column(Modifier.width(95.dp).clip(RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClickLabel = "View $name in Companidex", onClick = onCollection),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(81.dp), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.padding(bottom = 3.dp).width(46.dp).height(8.dp).graphicsLayer {
                val lift = if (gesture == CompanionMood.HAPPY && !grounded) pose.value.coerceAtLeast(0f) else 0f
                scaleX = 1f - .22f * lift
                alpha = 1f - .36f * lift
            }.background(Color(0x66344226), CircleShape))
            portrait?.let { art ->
                Image(art.asImageBitmap(), null, Modifier.fillMaxSize().padding(top = 5.dp).testTag("partner-portrait")
                    .graphicsLayer {
                        val p = pose.value
                        transformOrigin = TransformOrigin(.5f, .92f)
                        val restingTilt = when (mood) {
                            CompanionMood.QUIET -> -5f
                            CompanionMood.STEADY -> 0f
                            CompanionMood.HAPPY -> 2f
                        }
                        rotationZ = restingTilt + p * when (gesture) {
                            CompanionMood.QUIET -> -4f
                            CompanionMood.STEADY -> 3f
                            CompanionMood.HAPPY -> if (grounded) 8f else 5f
                        }
                        val quiet = mood == CompanionMood.QUIET
                        scaleY = (if (quiet) .95f else 1f) + p * (if (gesture == CompanionMood.QUIET) -.035f else .035f)
                        scaleX = 1f - p * .018f
                        translationY = if (gesture == CompanionMood.HAPPY && !grounded) -6.dp.toPx() * p.coerceAtLeast(0f) else 0f
                    })
            }
        }
        Column(Modifier.background(Color(0xEF23382E), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, style = MaterialTheme.typography.labelMedium, color = Color.White)
            Text(mood.label, style = MaterialTheme.typography.labelSmall,
                color = if (mood == CompanionMood.HAPPY) Color(0xFFFFDF9B) else Color(0xFFDFE9DB))
        }
    }
}

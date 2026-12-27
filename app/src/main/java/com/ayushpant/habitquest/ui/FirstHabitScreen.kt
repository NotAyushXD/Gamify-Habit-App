package com.ayushpant.habitquest.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayushpant.habitquest.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pick one to three habits with one tap each. Nothing is saved until Start; "Add my own" opens the regular editor. */
@Composable
fun FirstHabitScreen(onStart: (List<String>) -> Unit, onCustom: () -> Unit, onSkip: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var picked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(listOf<String>()) }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val compact = maxHeight < 715.dp
        Column(Modifier.fillMaxSize()) {
            PaperMasthead { TextButton(onClick = onSkip) { Text("Skip") } }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = if (compact) 15.dp else 20.dp, vertical = if (compact) 10.dp else 18.dp)) {
                WillowbyWelcome()
                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                Text("What do you want to build?", fontFamily = PaperSerif, fontSize = if (compact) 27.sp else 31.sp,
                    lineHeight = 37.sp, letterSpacing = (-.8).sp)
                Text("Pick one to three. Each check-in earns points and grows your egg. You can change them any time.",
                    Modifier.padding(top = 5.dp, bottom = if (compact) 12.dp else 18.dp), style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant)
                Column(Modifier.fillMaxWidth().glass(radius = 20)) {
                    START_HABITS.forEachIndexed { index, name ->
                        val habit = QUICK_HABITS.single { it.name == name }
                        val on = name in picked
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox, onClickLabel = if (on) "Remove ${habit.name}" else "Add ${habit.name}",
                            onClick = { picked = if (on) picked - name else if (picked.size < 3) picked + name else picked })
                            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(habit.emoji, fontSize = 24.sp)
                            Column(Modifier.weight(1f)) {
                                Text(habit.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Any time of day", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) colors.primary else colors.surfaceVariant),
                                contentAlignment = Alignment.Center) { if (on) Text("✓", color = colors.onPrimary, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
                Button(onClick = { onStart(picked) }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (picked.isEmpty()) "Pick a habit to start" else "Start with ${picked.size} habit${if (picked.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Add my own", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun WillowbyWelcome() {
    val assets = LocalContext.current.assets
    val art by produceState<List<ImageBitmap>>(emptyList(), assets) {
        value = withContext(Dispatchers.IO) {
            listOf("scenery/view-c1", "portraits/sprigby", "portraits/cindle", "portraits/shellby").map { path ->
                assets.open("vale/art/$path.webp").use { BitmapFactory.decodeStream(it).asImageBitmap() }
            }
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(max = 218.dp).aspectRatio(1.72f)
        .clip(RoundedCornerShape(22.dp)).background(Color(0xFF34573B))) {
        if (art.isEmpty()) return@Box
        Image(art.first(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Transparent, .55f to Color.Transparent, 1f to Color(0x99455726))))
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 13.dp, vertical = 11.dp)
            .testTag("welcome-partners"), verticalAlignment = Alignment.Bottom) {
            art.drop(1).forEachIndexed { i, portrait ->
                Box(Modifier.weight(1f).aspectRatio(1f).offset(y = if (i == 1) 4.dp else 0.dp),
                    contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.padding(bottom = 3.dp).fillMaxWidth(.5f).height(7.dp)
                        .background(Color(0x332C351B), CircleShape))
                    Image(portrait, null, Modifier.fillMaxSize())
                }
            }
        }
    }
}

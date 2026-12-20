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

private val starterHabits = listOf(
    "Drink water" to R.drawable.paper_drop,
    "Walk" to R.drawable.paper_sprout,
    "Read" to R.drawable.paper_book,
).map { (name, icon) -> QUICK_HABITS.single { it.name == name } to icon }

/** A suggestion opens the regular editor. Only its Add button writes a habit. */
@Composable
fun FirstHabitScreen(onChoose: (String?) -> Unit, onSkip: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val compact = maxHeight < 715.dp
        Column(Modifier.fillMaxSize()) {
            PaperMasthead { TextButton(onClick = onSkip) { Text("Skip") } }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = if (compact) 15.dp else 20.dp, vertical = if (compact) 10.dp else 18.dp)) {
                WillowbyWelcome()
                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                Text("Start with one habit", fontFamily = PaperSerif, fontSize = if (compact) 27.sp else 31.sp,
                    lineHeight = 37.sp, letterSpacing = (-.8).sp)
                Text("Check in to earn trail steps and pitch your tent. Meet your partner in World.",
                    Modifier.padding(top = 5.dp, bottom = if (compact) 12.dp else 18.dp), style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant)
                Column(Modifier.fillMaxWidth().glass(radius = 20)) {
                    starterHabits.forEachIndexed { index, (habit, icon) ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button,
                            onClickLabel = "Customize ${habit.name}", onClick = { onChoose(habit.name) })
                            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center) {
                                Icon(painterResource(icon), null, tint = colors.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(habit.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Daily · ${habit.from}–${habit.to}", style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
                OutlinedButton(onClick = { onChoose(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create my own habit", style = MaterialTheme.typography.titleMedium)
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
                    Box(Modifier.padding(bottom = 2.dp).fillMaxWidth(.68f).height(10.dp)
                        .background(Color(0x752C351B), CircleShape))
                    Image(portrait, null, Modifier.fillMaxSize())
                }
            }
        }
    }
}

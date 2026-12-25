package com.ayushpant.habitquest.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayushpant.habitquest.data.HabitRepository
import com.ayushpant.habitquest.data.SessionStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun InsightsIntro(repo: HabitRepository, history: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("weekly_challenge", 0)
    var today by remember { mutableStateOf(repo.today()) }
    LaunchedEffect(repo) {
        while (true) { delay(30_000); today = repo.today() }
    }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(prefs.getLong("start", today.toEpochDay()))) }
    var goal by remember { mutableIntStateOf(prefs.getInt("goal", 0)) }
    var choosing by remember { mutableStateOf(false) }
    val end = start.plusDays(6)
    Column {
        PaperMasthead { TextButton(onClick = history) { Text("History") } }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Insights", fontFamily = PaperSerif, fontSize = 30.sp)
            if (goal == 0 || choosing) {
                Text("Your next seven days", style = MaterialTheme.typography.titleMedium)
                Text("Choose a check-in goal. Any habit counts, once per day.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (days in listOf(2, 3, 5)) {
                        OutlinedButton(onClick = {
                            start = today
                            goal = days
                            choosing = false
                            prefs.edit().putLong("start", today.toEpochDay()).putInt("goal", days).apply()
                        }) { Text("$days days") }
                    }
                }
                if (goal > 0) TextButton(onClick = { choosing = false }) { Text("Keep current challenge") }
            } else key(start) {
                val range by remember { repo.observeRange(start,end) }.collectAsStateWithLifecycle(null)
                val count = range?.sessions?.filter { it.status == SessionStatus.CONFIRMED && it.day in start..minOf(today,end) }
                    ?.map { it.day }?.distinct()?.size
                val label = when {
                    count == null -> "Your challenge"
                    count >= goal -> "Challenge complete"
                    today > end -> "Week complete"
                    else -> "Your challenge"
                }
                Text(label, style = MaterialTheme.typography.titleMedium)
                val format = DateTimeFormatter.ofPattern("MMM d")
                Text("${start.format(format)} – ${end.format(format)}   ·   ${count ?: "…"} of $goal days")
                LinearProgressIndicator(progress = { ((count ?: 0) / goal.toFloat()).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { choosing = true }) {
                    Text(if (today > end) "Start a new challenge" else "Change goal and restart")
                }
            }
            Text("Trail steps in World", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Habit +20   ·   Task +10   ·   Journal +10 per day", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

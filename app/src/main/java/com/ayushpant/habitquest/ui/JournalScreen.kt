package com.ayushpant.habitquest.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayushpant.habitquest.data.JournalDao
import com.ayushpant.habitquest.data.JournalEntry
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val moods = listOf("Low", "Meh", "Okay", "Good", "Great")
private val journalDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(dao: JournalDao, onHistory: () -> Unit) {
    val entries by remember(dao) { dao.observeAll() }.collectAsStateWithLifecycle(initialValue = null)
    val today = LocalDate.now()
    var selected by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val day = LocalDate.ofEpochDay(selected)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    Scaffold(topBar = { TopAppBar(title = { Text("Journal") }, actions = {
        TextButton(onClick = onHistory) { Text("Habit history") }
    }) }, snackbarHost = { SnackbarHost(snackbar) }) { insets ->
        val rows = entries ?: return@Scaffold
        val entry = rows.find { it.day == day }
        var score by rememberSaveable(selected, entry?.score) { mutableIntStateOf(entry?.score ?: 0) }
        var note by rememberSaveable(selected, entry?.note) { mutableStateOf(entry?.note.orEmpty()) }
        var saving by remember { mutableStateOf(false) }
        LazyColumn(Modifier.fillMaxSize().padding(insets), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected-- }, modifier = Modifier.semantics { contentDescription = "Previous day" }) { Text("‹") }
                    TextButton(onClick = { calendar = true }) { Text(day.format(journalDate)) }
                    TextButton(onClick = { selected++ }, enabled = day < today, modifier = Modifier.semantics { contentDescription = "Next day" }) { Text("›") }
                }
            }
            item { Text("How happy did you feel?", style = MaterialTheme.typography.titleLarge) }
            item {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    moods.forEachIndexed { index, mood ->
                        FilterChip(selected = score == index + 1, onClick = { score = if (score == index + 1) 0 else index + 1 },
                            label = { Text(mood) }, modifier = Modifier.semantics { contentDescription = "${index + 1} of 5, $mood" })
                    }
                }
            }
            item {
                OutlinedTextField(value = note, onValueChange = { if (it.length <= 160) note = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("What made you happy?") }, minLines = 2, supportingText = { Text("${note.length}/160") })
            }
            item {
                Button(enabled = !saving && (score != (entry?.score ?: 0) || note.trim() != entry?.note.orEmpty()),
                    onClick = {
                        val reflection = if (score != 0 || note.isNotBlank()) JournalEntry(day, score.takeIf { it > 0 }, note.trim()) else null
                        saving = true
                        scope.launch {
                            val result = runCatching { if (reflection == null) dao.remove(day) else dao.save(reflection) }
                            saving = false
                            snackbar.showSnackbar(if (result.isFailure) "Could not save. Try again." else if (reflection == null) "Entry removed" else "Entry saved")
                        }
                    }) { Text(if (entry != null && score == 0 && note.isBlank()) "Remove entry" else "Save entry") }
            }
            if (rows.isNotEmpty()) item { Text("Your entries", style = MaterialTheme.typography.titleMedium) }
            items(rows, key = { it.day.toEpochDay() }) { row ->
                OutlinedCard(onClick = { selected = row.day.toEpochDay() }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(row.day.format(journalDate), style = MaterialTheme.typography.labelLarge)
                        row.score?.let { Text("$it/5 · ${moods[it-1]}") }
                        if (row.note.isNotEmpty()) Text(row.note)
                    }
                }
            }
        }
    }
    if (calendar) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, 86400000L) <= today.toEpochDay()
            })
        DatePickerDialog(onDismissRequest = { calendar = false }, confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = { selected = Math.floorDiv(picker.selectedDateMillis!!, 86400000L); calendar = false }) { Text("Open day") }
        }, dismissButton = { TextButton(onClick = { calendar = false }) { Text("Cancel") } }) { DatePicker(state = picker) }
    }
}

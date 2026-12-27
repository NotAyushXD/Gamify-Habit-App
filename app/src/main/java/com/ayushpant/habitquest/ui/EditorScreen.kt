package com.ayushpant.habitquest.ui

import com.ayushpant.habitquest.scoring.ANYTIME_END
import com.ayushpant.habitquest.scoring.ANYTIME_START
import com.ayushpant.habitquest.scoring.isAnytime
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ayushpant.habitquest.reminders.quietClash
import com.ayushpant.habitquest.reminders.inQuietHours
import com.ayushpant.habitquest.reminders.ReminderConfig
import com.ayushpant.habitquest.reminders.ReminderRules
import com.ayushpant.habitquest.reminders.QuietClash
import com.ayushpant.habitquest.HabitQuestApp
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ayushpant.habitquest.balance.Dimension
import com.ayushpant.habitquest.balance.dimensionsOf
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.balance.suggestDimensions
import com.ayushpant.habitquest.data.CreatureLine
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.data.HabitType
import com.ayushpant.habitquest.data.HabitRepository
import com.ayushpant.habitquest.data.Task
import com.ayushpant.habitquest.scoring.EVERY_DAY_MASK
import com.ayushpant.habitquest.scoring.ScoringConfig
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
private val DUE_DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy")
private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

enum class ItemKind { HABIT, TASK }

/**
 * Editor for habits (spec 9) and tasks. [id] = 0 creates a new item, and then a Habit | Task
 * switch is shown. Step 1 makes manual habits only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    repo: HabitRepository, initialKind: ItemKind, id: Long, onDone: () -> Unit,
    startType: HabitType? = null, firstHabit: String? = null, onSaved: () -> Unit = onDone,
) {
    val cfg = ScoringConfig.DEFAULT
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isNew = id == 0L
    val starting = isNew && initialKind == ItemKind.HABIT && firstHabit != null
    val preset = if (starting) QUICK_HABITS.find { it.name == firstHabit } else null
    var saving by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }

    // `remember { mutableStateOf(...) }` is a variable that redraws the screen when it changes.
    var kind by remember { mutableStateOf(initialKind) }
    var name by remember { mutableStateOf(preset?.name.orEmpty()) }
    var cue by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    // Habit fields
    var loadedHabit by remember { mutableStateOf<Habit?>(null) }
    var windowStart by remember { mutableStateOf(preset?.from ?: ANYTIME_START) }
    var windowEnd by remember { mutableStateOf(preset?.to ?: ANYTIME_END) }
    var daysMask by remember { mutableStateOf(EVERY_DAY_MASK) }
    // App habit (Step 3): opens and watches an app, e.g. a meditation app.
    var habitType by remember { mutableStateOf(startType ?: HabitType.MANUAL) }
    var sourcePackage by remember { mutableStateOf<String?>(null) }
    // Zone habit (Step 4): done at a place, e.g. the gym.
    var zoneId by remember { mutableStateOf<Long?>(null) }
    var addingZone by remember { mutableStateOf(false) }
    val zones by repo.observeZones().collectAsStateWithLifecycle(initialValue = emptyList())
    var pickingApp by remember { mutableStateOf(false) }
    // Quiet hours, to warn when a reminder time falls inside them (null in previews and tests).
    val reminderRules by produceState<ReminderRules?>(null) {
        value = (context.applicationContext as? HabitQuestApp)?.reminders?.rules()
    }

    // Mind / Body / Soul: suggested from the name until the user taps a chip.
    var dims by remember { mutableStateOf(preset?.let { suggestDimensions(it.name) } ?: emptySet<Dimension>()) }
    var dimsTouched by remember { mutableStateOf(false) }

    // Early reminder before the window (minutes; null = off)
    var habitRemindBefore by remember { mutableStateOf<Int?>(null) }

    // Task fields
    var loadedTask by remember { mutableStateOf<Task?>(null) }
    var dueDate by remember { mutableStateOf(LocalDate.now()) }
    var dueTime by remember { mutableStateOf<LocalTime?>(null) }
    var taskRemindBefore by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(id) {
        if (isNew) return@LaunchedEffect
        when (initialKind) {
            ItemKind.HABIT -> repo.getHabit(id)?.let { h ->
                loadedHabit = h
                cue = h.cueLine.orEmpty()
                name = h.name
                windowStart = h.windowStart
                windowEnd = h.windowEnd
                daysMask = h.daysMask
                habitType = startType ?: h.type
                sourcePackage = h.sourcePackage
                zoneId = h.zoneId
                dims = dimensionsOf(h.mbsMask)
                dimsTouched = h.mbsMask != 0
                habitRemindBefore = h.remindBefore
            }
            ItemKind.TASK -> repo.getTask(id)?.let { t ->
                loadedTask = t
                name = t.name
                dueDate = t.dueDate
                dueTime = t.dueTime
                taskRemindBefore = t.remindBefore
                dims = dimensionsOf(t.mbsMask)
                dimsTouched = t.mbsMask != 0
            }
        }
    }

    fun pickTime(initial: LocalTime, onPicked: (LocalTime) -> Unit) {
        TimePickerDialog(
            context, { _, h, m -> onPicked(LocalTime.of(h, m)) },
            initial.hour, initial.minute, DateFormat.is24HourFormat(context),
        ).show()
    }

    fun pickDate(initial: LocalDate, onPicked: (LocalDate) -> Unit) {
        // Android's date picker counts months from 0, java.time from 1.
        val dialog = DatePickerDialog(
            context, { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth,
        )
        if (isNew) {
            dialog.datePicker.minDate = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        dialog.show()
    }

    val windowValid = windowStart < windowEnd
    val canSave = !saving && name.isNotBlank() && when (kind) {
        ItemKind.HABIT -> windowValid && daysMask != 0 && when (habitType) {
            HabitType.MANUAL -> true
            HabitType.APP -> sourcePackage != null
            HabitType.ZONE -> zoneId != null && zones.any { it.id == zoneId }
        }
        ItemKind.TASK -> true
    }
    val noun = if (kind == ItemKind.HABIT) "habit" else "task"

    fun save() {
        if (!canSave || saving) return
        saving = true
        scope.launch {
            when (kind) {
                ItemKind.HABIT -> {
                    val base = loadedHabit ?: Habit(
                        name = "", windowStart = windowStart, windowEnd = windowEnd, basePoints = cfg.basePoints,
                        creatureLine = CreatureLine.CALM, daysMask = daysMask, createdDate = LocalDate.now(), // the repository sets the creature line
                    )
                    repo.saveHabit(
                        base.copy(
                            name = name.trim(), windowStart = windowStart, windowEnd = windowEnd,
                            daysMask = daysMask, mbsMask = maskOf(dims),
                            type = habitType, sourcePackage = if (habitType == HabitType.APP) sourcePackage else null,
                            zoneId = if (habitType == HabitType.ZONE) zoneId else null,
                            remindBefore = habitRemindBefore,
                            cueLine = cue.trim().ifBlank { null },
                        )
                    )
                }
                ItemKind.TASK -> {
                    val base = loadedTask ?: Task(
                        name = "", dueDate = dueDate, basePoints = cfg.basePoints, createdDate = LocalDate.now(),
                    )
                    repo.saveTask(
                        base.copy(
                            name = name.trim(), dueDate = dueDate, mbsMask = maskOf(dims),
                            dueTime = dueTime, remindBefore = if (dueTime != null) taskRemindBefore else null,
                        )
                    )
                }
            }
            onSaved()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "New $noun" else "Edit $noun", fontFamily = PaperSerif) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (!isNew) TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
            )
        },
        // The save button is always visible at the bottom.
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Button(
                    enabled = canSave,
                    onClick = ::save,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(52.dp),
                ) { Text(if (isNew) "Add $noun" else "Save", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isNew && !starting) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ItemKind.entries.forEachIndexed { i, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = ItemKind.entries.size),
                        ) { Text(if (k == ItemKind.HABIT) "Habit" else "Task") }
                    }
                }
            }

            // ---- What -----------------------------------------------------------------------------
            FormCard(if (kind == ItemKind.HABIT) "Habit" else "Task") {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (!dimsTouched) dims = suggestDimensions(it)
                    },
                    placeholder = { Text(if (kind == ItemKind.HABIT) "e.g. Meditate" else "e.g. Renew passport") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (kind == ItemKind.HABIT && (starting || showOptions || !isNew && loadedHabit?.cueLine != null)) {
                    OutlinedTextField(
                        value = cue, onValueChange = { cue = it },
                        label = { Text("Link to a routine (optional)") },
                        placeholder = { Text("After breakfast") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (isNew && kind == ItemKind.HABIT && name.isBlank() && !starting) {
                    Text("Or pick one:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChipFlow {
                        for (q in QUICK_HABITS) {
                            AssistChip(onClick = {
                                name = q.name
                                windowStart = q.from
                                windowEnd = q.to
                                if (!dimsTouched) dims = suggestDimensions(q.name)
                            }, label = { Text(q.name) })
                        }
                    }
                }
            }

            when (kind) {
                // ---- When (habit) -------------------------------------------------------------------
                ItemKind.HABIT -> FormCard("Schedule") {
                    if (showOptions || !starting) ChipFlow {
                        for (preset in TIME_PRESETS) {
                            FilterChip(
                                selected = windowStart == preset.from && windowEnd == preset.to,
                                onClick = { windowStart = preset.from; windowEnd = preset.to },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                    if (isAnytime(windowStart, windowEnd)) {
                        Text(
                            "Any time of day. You get full points whenever you check in, and one reminder at 19:00 if it is still open.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { pickTime(windowStart) { windowStart = it } }) { Text(windowStart.format(HHMM)) }
                        Text("to")
                        OutlinedButton(onClick = { pickTime(windowEnd) { windowEnd = it } }) { Text(windowEnd.format(HHMM)) }
                    }
                    if (!windowValid) Text("The end must be after the start.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    reminderRules?.takeIf { windowValid && !isAnytime(windowStart, windowEnd) }?.let { rules ->
                        val quiet = "${rules.quietStart.format(HHMM)}–${rules.quietEnd.format(HHMM)}"
                        val lastChance = windowEnd.minusMinutes(rules.config.lastChanceMinutes).format(HHMM)
                        when (quietClash(windowStart, windowEnd, rules)) {
                            QuietClash.NONE -> Unit
                            QuietClash.START_ONLY -> QuietNote("${windowStart.format(HHMM)} is in your quiet hours ($quiet), so the first reminder won't pop up. You'll get the last-chance one at $lastChance.")
                            QuietClash.ALL -> QuietNote("This time is in your quiet hours ($quiet), so no reminder will pop up. Pick another time, or change quiet hours in Settings.")
                        }
                    }
                    if (showOptions) ChipFlow {
                        for ((label, mask) in DAY_PRESETS) {
                            FilterChip(selected = daysMask == mask, onClick = { daysMask = mask }, label = { Text(label) })
                        }
                    }
                    // Seven equal round buttons: always fit the width.
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DAY_LETTERS.forEachIndexed { i, letter ->
                            val bit = 1 shl i
                            val on = daysMask and bit != 0
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { daysMask = daysMask xor bit },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(letter, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (showOptions) {
                        Text("Early reminder", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ChipFlow {
                            FilterChip(selected = habitRemindBefore == null, onClick = { habitRemindBefore = null }, label = { Text("Off") })
                            for (m in ReminderConfig.DEFAULT.habitEarlyChoices) {
                                FilterChip(selected = habitRemindBefore == m, onClick = { habitRemindBefore = m }, label = { Text("${beforeLabel(m)} before") })
                            }
                        }
                        habitRemindBefore?.takeIf { windowValid }?.let { m ->
                            if (windowStart.toSecondOfDay() < m * 60) {
                                QuietNote("This would be before midnight, so there is no early reminder. Pick a shorter time.")
                            } else {
                                val early = windowStart.minusMinutes(m.toLong())
                                if (reminderRules?.let { inQuietHours(early, it) } == true) {
                                    QuietNote("${early.format(HHMM)} is in your quiet hours, so the early reminder won't pop up.")
                                } else {
                                    Hint("A heads-up at ${early.format(HHMM)}, plus the usual reminder at ${windowStart.format(HHMM)}.")
                                }
                            }
                        }
                    }
                }
                // ---- When (task) --------------------------------------------------------------------
                ItemKind.TASK -> FormCard("Due") {
                    val today = LocalDate.now()
                    ChipFlow {
                        for ((label, date) in duePresets(today)) {
                            FilterChip(selected = dueDate == date, onClick = { dueDate = date }, label = { Text(label) })
                        }
                        AssistChip(onClick = { pickDate(dueDate) { dueDate = it } }, label = { Text("Pick a date") })
                    }
                    Text("Due ${dueDate.format(DUE_DATE)}" + (dueTime?.let { " at ${it.format(HHMM)}" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                    val time = dueTime
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (time == null) {
                            AssistChip(onClick = { pickTime(LocalTime.of(9, 0)) { dueTime = it } }, label = { Text("Add a time") })
                        } else {
                            OutlinedButton(onClick = { pickTime(time) { dueTime = it } }) { Text("${time.format(HHMM)}") }
                            TextButton(onClick = { dueTime = null; taskRemindBefore = null }) { Text("No time") }
                        }
                    }
                    if (time == null) {
                        if (showOptions) Hint("Add a time for reminders.")
                    } else {
                        Text("Reminder at ${time.format(HHMM)}. Also remind me:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ChipFlow {
                            FilterChip(selected = taskRemindBefore == null, onClick = { taskRemindBefore = null }, label = { Text("No") })
                            for (m in ReminderConfig.DEFAULT.taskEarlyChoices) {
                                FilterChip(selected = taskRemindBefore == m, onClick = { taskRemindBefore = m }, label = { Text("${beforeLabel(m)} before") })
                            }
                        }
                        Hint("Points count by the date. The time is only for the reminder.")
                    }
                    if (id != 0L && name.isNotBlank()) {
                        val calendarContext = LocalContext.current
                        OutlinedButton(onClick = {
                            runCatching { calendarContext.startActivity(
                                com.ayushpant.habitquest.calendar.CalendarLink.insertIntent(name.trim(), dueDate, dueTime)) }
                        }) { Text("📅 Add to calendar") }
                    }
                }
            }

            if (!showOptions) {
                TextButton(onClick = { showOptions = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Reminders and more options")
                }
            }
            // ---- How (habits) -------------------------------------------------------------------------
            if (showOptions && kind == ItemKind.HABIT) {
                FormCard("How") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = habitType == HabitType.MANUAL, onClick = { habitType = HabitType.MANUAL }, shape = SegmentedButtonDefaults.itemShape(0, 3)) {
                            Text("I tick it")
                        }
                        SegmentedButton(selected = habitType == HabitType.APP, onClick = { habitType = HabitType.APP }, shape = SegmentedButtonDefaults.itemShape(1, 3)) {
                            Text("App")
                        }
                        SegmentedButton(selected = habitType == HabitType.ZONE, onClick = { habitType = HabitType.ZONE }, shape = SegmentedButtonDefaults.itemShape(2, 3)) {
                            Text("Place")
                        }
                    }
                    when (habitType) {
                        HabitType.APP -> {
                            OutlinedButton(onClick = { pickingApp = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(sourcePackage?.let { "App: ${appLabel(context, it) ?: it}" } ?: "Choose the app")
                            }
                            Hint("When you use the app, you're asked to confirm. You can always tick it yourself too.")
                        }
                        HabitType.ZONE -> {
                            ChipFlow {
                                for (z in zones) FilterChip(selected = zoneId == z.id, onClick = { zoneId = z.id }, label = { Text("${z.name}") })
                                AssistChip(onClick = { addingZone = true }, label = { Text("+ New place") })
                            }
                            Hint("Stay there 5 minutes and you're asked if you're doing it. Leave and you're asked to confirm.")
                        }
                        HabitType.MANUAL -> Hint("Tick it when you've done it.")
                    }
                }
            }

            // ---- Good for -----------------------------------------------------------------------------
            if (showOptions) FormCard("Good for", if (dims.isNotEmpty() && !dimsTouched) "Suggested from the name. Tap to change." else "Its points fill these meters.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dimension.entries.forEach { d ->
                        FilterChip(
                            selected = d in dims,
                            onClick = {
                                dimsTouched = true
                                dims = if (d in dims) dims - d else dims + d
                            },
                            label = { Text(d.label) },
                        )
                    }
                }
            }


        }
    }

    if (addingZone) {
        ZoneEditorDialog(
            initial = null,
            onSave = { z -> scope.launch { zoneId = repo.saveZone(z) }; addingZone = false },
            onDismiss = { addingZone = false },
        )
    }

    if (pickingApp) {
        AppPickerDialog(
            onPick = { app ->
                sourcePackage = app.packageName
                if (name.isBlank() && isMeditationApp(app)) {
                    name = "Meditate"
                    if (!dimsTouched) dims = suggestDimensions(name)
                }
                pickingApp = false
            },
            onDismiss = { pickingApp = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"$name\"?") },
            text = { Text("The $noun leaves the Today screen. Points you already got stay.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        when (kind) {
                            ItemKind.HABIT -> repo.deleteHabit(id)
                            ItemKind.TASK -> repo.deleteTask(id)
                        }
                        onDone()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}


/** A titled white card for one part of the form. */
@Composable
private fun FormCard(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontFamily = PaperSerif)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            content()
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Chips that wrap onto the next line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

internal data class QuickHabit(val emoji: String, val name: String, val from: LocalTime, val to: LocalTime)

/** One tap fills the name, a usual time and the Mind / Body / Soul suggestion. */
internal val QUICK_HABITS = listOf(
    QuickHabit("🧘", "Meditate", LocalTime.of(7, 0), LocalTime.of(7, 30)),
    QuickHabit("🏋️", "Gym", LocalTime.of(18, 0), LocalTime.of(19, 30)),
    QuickHabit("📖", "Read", LocalTime.of(21, 0), LocalTime.of(21, 30)),
    QuickHabit("🚶", "Walk", LocalTime.of(17, 0), LocalTime.of(18, 0)),
    QuickHabit("💧", "Drink water", LocalTime.of(9, 0), LocalTime.of(20, 0)),
    QuickHabit("✍️", "Journal", LocalTime.of(21, 30), LocalTime.of(22, 0)),
    QuickHabit("😴", "Sleep 7+ hours", ANYTIME_START, ANYTIME_END),
    QuickHabit("🌿", "Time for myself", ANYTIME_START, ANYTIME_END),
)

private data class TimePreset(val emoji: String, val label: String, val from: LocalTime, val to: LocalTime)

private val TIME_PRESETS = listOf(
    TimePreset("♾️", "Anytime", ANYTIME_START, ANYTIME_END),
    TimePreset("🌅", "Morning", LocalTime.of(6, 0), LocalTime.of(9, 0)),
    TimePreset("☀️", "Midday", LocalTime.of(12, 0), LocalTime.of(14, 0)),
    TimePreset("🌤️", "Afternoon", LocalTime.of(14, 0), LocalTime.of(17, 0)),
    TimePreset("🌆", "Evening", LocalTime.of(17, 0), LocalTime.of(20, 0)),
    TimePreset("🌙", "Night", LocalTime.of(20, 0), LocalTime.of(23, 0)),
)

/** Monday = bit 0 … Sunday = bit 6. */
private val DAY_PRESETS = listOf("Every day" to EVERY_DAY_MASK, "Weekdays" to 0b001_1111, "Weekends" to 0b110_0000)

/** 15 → "15 min", 60 → "1 h", 1440 → "1 day". */
internal fun beforeLabel(minutes: Int): String = when {
    minutes % 1440 == 0 -> if (minutes == 1440) "1 day" else "${minutes / 1440} days"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "$minutes min"
}

private fun duePresets(today: LocalDate): List<Pair<String, LocalDate>> {
    val saturday = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SATURDAY))
    val nextMonday = today.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY))
    return listOf("Today" to today, "Tomorrow" to today.plusDays(1), "This weekend" to saturday, "Next week" to nextMonday)
}

/** A soft warning line in the editor (not an error: the habit can still be saved). */
@Composable
private fun QuietNote(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.secondaryContainer).padding(10.dp),
    )
}

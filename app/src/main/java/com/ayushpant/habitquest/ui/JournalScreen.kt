package com.ayushpant.habitquest.ui

import com.ayushpant.habitquest.scoring.isAnytime
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalConfiguration
import java.time.format.FormatStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayushpant.habitquest.data.*
import com.ayushpant.habitquest.scoring.isScheduledOn
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val moods = listOf("Low", "Meh", "Okay", "Good", "Great")
private val monthTitle = DateTimeFormatter.ofPattern("MMMM")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(repo: HabitRepository, log: JournalLog,
                  onEditHabit: (Long) -> Unit, onAddHabit: () -> Unit,
                  visit: Int = 0, openToday: Boolean = false, onTodayOpened: () -> Unit = {}) {
    var today by remember(repo) { mutableStateOf(repo.today()) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val activeDay = selected ?: today
    val month = YearMonth.from(activeDay)
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focusOnOpen by rememberUpdatedState(openToday)
    var arrival by remember { mutableIntStateOf(0) }
    var focusNote by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun select(day: LocalDate, write: Boolean) {
        if (day != activeDay || !write) focus.clearFocus()
        selected = day.takeUnless { it == today }
        focusNote = write
    }
    fun browse(delta: Long) {
        val target = month.plusMonths(delta)
        select(if (target == YearMonth.from(today)) today else target.atDay(1), false)
    }
    LaunchedEffect(repo, lifecycle, visit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            today = repo.today()
            select(today, focusOnOpen)
            if (focusOnOpen) onTodayOpened()
            arrival++
            while (true) {
                delay(60_000)
                today = repo.today()
            }
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val pending by log.pendingChecks.collectAsStateWithLifecycle()
    LaunchedEffect(log) { log.checkErrors.collect { snackbar.showSnackbar(it) } }
    val page by log.state.collectAsStateWithLifecycle()
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) PaperMasthead()
            Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 15.dp, top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(bottom = 5.dp)) {
                    Text("Journal", fontFamily = PaperSerif, fontSize = 29.sp, letterSpacing = (-1).sp)
                    Text(today.format(dateFormat), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (activeDay != today) TextButton(onClick = { select(today, false) }) { Text("Today") }
            }
            key(month, visit, arrival) {
                val range by remember(repo, month) { repo.observeRange(month.atDay(1), month.atEndOfMonth()) }
                    .collectAsStateWithLifecycle(initialValue = null)
                val data = range
                val notes = page.entries
                if (data != null && notes != null) {
                    var edit by remember(activeDay) { mutableIntStateOf(0) }
                    val committed = activeDay !in page.pendingWrites
                    var showSaved by remember(activeDay, edit, committed) { mutableStateOf(false) }
                    LaunchedEffect(activeDay, edit, committed) {
                        if (edit > 0 && committed) {
                            delay(550)
                            showSaved = true
                            delay(2200)
                            showSaved = false
                        }
                    }
                    MonthGrid(month, today, activeDay, data, notes, pending,
                        onPrevious = { browse(-1) }, onNext = { browse(1) }, onEditHabit = onEditHabit,
                        onAddHabit = onAddHabit, onDay = ::select, focusNote = focusNote,
                        focusHandled = { focusNote = false }, onScore = { log.score(activeDay, it); edit++ },
                        onNote = { log.note(activeDay, it); edit++ }, showSaved = showSaved, failed = activeDay in page.failed,
                        retry = { log.retry(activeDay) }, onMark = { habit, day, done -> log.checkIn(habit.id, day, done) })
                }
            }
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, activeDay: LocalDate, data: RangeData, notes: Map<LocalDate, JournalEntry>,
                      pending: Map<Pair<Long, LocalDate>, Boolean>, onPrevious: () -> Unit, onNext: () -> Unit,
                      onEditHabit: (Long) -> Unit, onAddHabit: () -> Unit, onDay: (LocalDate, Boolean) -> Unit,
                      focusNote: Boolean, focusHandled: () -> Unit, onScore: (Int?) -> Unit, onNote: (String) -> Unit,
                      showSaved: Boolean, failed: Boolean, retry: () -> Unit, onMark: (Habit, LocalDate, Boolean) -> Unit) {
    val done = remember(data.sessions) { data.sessions.mapTo(hashSetOf()) { it.habitId to it.day } }
    val habits = remember(data.habits, data.sessions) {
        val recorded = data.sessions.mapTo(hashSetOf()) { it.habitId }
        data.habits.filter { it.createdDate <= month.atEndOfMonth() && (it.active || it.id in recorded) }
            .sortedWith(compareBy({ isAnytime(it.windowStart, it.windowEnd) }, { it.windowStart }, { it.id }))
    }
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    val days = rememberLazyListState(initialFirstVisibleItemIndex = (activeDay.dayOfMonth - 2).coerceAtLeast(0))
    val entryHeight = with(LocalDensity.current) { 114.dp.roundToPx() }
    val horizontal = rememberScrollState()
    LaunchedEffect(activeDay, focusNote) {
        val index = activeDay.dayOfMonth - 1
        val layout = days.layoutInfo
        val row = layout.visibleItemsInfo.find { it.index == index }
        if (row == null || layout.viewportEndOffset - row.offset < entryHeight) {
            days.scrollToItem((index - 1).coerceAtLeast(0))
        }
    }
    val frame = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 3.dp)
        .clip(frame).background(colors.surfaceContainerLow).border(1.dp, line, frame).drawBehind {
            val step = 13.dp.toPx()
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    drawCircle(colors.onSurfaceVariant.copy(alpha = .28f), .72.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step
            }
        }.padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, modifier = Modifier.semantics { contentDescription = "Previous month" }) { Text("‹", fontSize = 24.sp) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                Text(month.format(monthTitle), fontFamily = PaperSerif, fontSize = 30.sp, letterSpacing = (-1).sp)
                Text(month.year.toString(), Modifier.padding(start = 7.dp, bottom = 5.dp), style = MaterialTheme.typography.bodyMedium)
            }
            if (month < YearMonth.from(today)) {
                IconButton(onClick = onNext, modifier = Modifier.semantics { contentDescription = "Next month" }) { Text("›", fontSize = 24.sp) }
            } else Spacer(Modifier.width(48.dp))
        }
        if (habits.isEmpty() && month == YearMonth.from(today)) TextButton(onClick = onAddHabit) { Text("Add your first habit") }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val headingsHeight = (maxHeight * .24f).coerceIn(40.dp, 96.dp)
            val dayWidth = 26.dp
            val moodWidth = 29.dp
            // Seven habits fit on a normal phone without a sideways scroll; more than that scroll.
            val available = (maxWidth - dayWidth - moodWidth - 100.dp).coerceAtLeast(0.dp)
            val cell = (available / habits.size.coerceAtLeast(1)).coerceIn(24.dp, 48.dp)
            val habitWidth = (cell * habits.size).coerceAtMost(available)
            val noteWidth = maxWidth - dayWidth - moodWidth - habitWidth
            val habitStrip = Modifier.width(habitWidth).horizontalScroll(horizontal)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.height(headingsHeight), verticalAlignment = Alignment.Bottom) {
                    if (habits.isNotEmpty()) {
                        Box(Modifier.width(dayWidth).height(44.dp).clickable(role = Role.Button, onClick = onAddHabit),
                            contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, "Add habit", Modifier.size(16.dp), tint = colors.primary) }
                    } else Spacer(Modifier.width(dayWidth))
                    Box(Modifier.width(habitWidth).fillMaxHeight()) {
                        Row(Modifier.semantics { contentDescription = "Habit columns" }.then(habitStrip)) {
                            habits.forEach { habit ->
                                VerticalLabel(habit.name, Modifier.width(cell).fillMaxHeight().then(
                                    if (habit.active) Modifier.clickable(onClickLabel = "Edit ${habit.name}") { onEditHabit(habit.id) } else Modifier))
                            }
                        }
                        // More habits than fit: show an arrow so the sideways scroll is not a secret.
                        if (horizontal.maxValue - horizontal.value > with(LocalDensity.current) { 8.dp.toPx() }) {
                            Box(Modifier.align(Alignment.CenterEnd).width(16.dp).fillMaxHeight()
                                .background(colors.surfaceContainerLow.copy(alpha = .9f)), contentAlignment = Alignment.BottomCenter) {
                                Text("›", Modifier.padding(bottom = 4.dp), fontSize = 22.sp, color = colors.primary)
                            }
                        }
                    }
                    VerticalLabel("Happy score", Modifier.width(moodWidth).fillMaxHeight())
                    Text("WHAT MADE ME\nHAPPY", Modifier.width(noteWidth).padding(start = 7.dp, bottom = 6.dp),
                        fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.3.sp, color = colors.onSurfaceVariant)
                }
                HorizontalDivider(color = colors.outline)
                LazyColumn(state = days, modifier = Modifier.fillMaxSize()) {
                    items(month.lengthOfMonth(), key = { it }) { i ->
                        val day = month.atDay(i + 1)
                        val entry = notes[day]
                        val availableDay = day <= today
                        val active = day == activeDay
                        val rowHeight = if (active) 46.dp else 30.dp
                        val rule = Modifier.drawBehind {
                            drawLine(line, Offset.Zero, Offset(0f, size.height), 1.dp.toPx())
                        }
                        Row(Modifier.fillMaxWidth().heightIn(min = rowHeight)
                            .background(if (day == activeDay) colors.primaryContainer.copy(alpha = .65f) else Color.Transparent)
                            .clickable(enabled = availableDay, role = Role.Button, onClickLabel = "Write note for $day") { onDay(day, true) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("%02d".format(i + 1), Modifier.width(dayWidth).padding(start = 2.dp), fontSize = 12.sp,
                                fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                                color = if (day == today) colors.primary else colors.onSurfaceVariant)
                            Row(habitStrip) {
                                habits.forEach { habit ->
                                    val cellKey = habit.id to day
                                    val checked = pending[cellKey] ?: (cellKey in done)
                                    val enabled = availableDay && habit.active && day >= habit.createdDate && cellKey !in pending
                                    Box(Modifier.width(cell).height(rowHeight).then(rule)
                                        .toggleable(checked, enabled = enabled, role = Role.Checkbox) { onMark(habit, day, it) }
                                        .semantics { contentDescription = "${habit.name}, $day, ${if (checked) "done" else "not done"}" },
                                        contentAlignment = Alignment.Center) {
                                        if (checked) {
                                            Box(Modifier.size(20.dp, 21.dp).rotate(((i + habit.id) % 7 - 3).toFloat())
                                                .background(colors.primary.copy(alpha = .66f), RoundedCornerShape(4.dp)),
                                                contentAlignment = Alignment.Center) {
                                                Canvas(Modifier.size(5.dp)) { drawCircle(colors.primary.copy(alpha = .52f)) }
                                            }
                                        } else if (enabled && (day == activeDay || day == today) && isScheduledOn(habit.daysMask, day)) {
                                            Box(Modifier.size(18.dp).border(1.dp, colors.outline.copy(alpha = .6f), RoundedCornerShape(4.dp)))
                                        }
                                    }
                                }
                            }
                            Box(Modifier.width(moodWidth).heightIn(min = rowHeight).then(rule)
                                .clickable(enabled = availableDay, onClickLabel = "Choose happy score for $day") { onDay(day, false) },
                                contentAlignment = Alignment.Center) {
                                Text(entry?.score?.toString().orEmpty(), fontFamily = PaperHand, fontSize = 20.sp)
                            }
                            if (active) {
                                GridNote(entry, day, focusNote, focusHandled, onNote,
                                    Modifier.width(noteWidth).then(rule).padding(horizontal = 6.dp))
                            } else {
                                Box(Modifier.width(noteWidth).heightIn(min = rowHeight).then(rule)
                                    .clickable(enabled = availableDay, onClickLabel = "Write note for $day") { onDay(day, true) }
                                    .semantics { contentDescription = "Note for $day" }.padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.CenterStart) {
                                    Text(entry?.note.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        fontFamily = PaperHand, fontSize = 17.sp, letterSpacing = 0.sp)
                                }
                            }
                        }
                        if (active) {
                            Column(Modifier.fillMaxWidth()
                                .background(colors.primaryContainer.copy(alpha = .35f)).padding(horizontal = 6.dp)) {
                                ScoreLine(day, today, entry?.score, showSaved, onScore)
                                if (failed) TextButton(onClick = retry) { Text("Couldn’t save. Tap to retry") }
                            }
                        }
                        HorizontalDivider(color = line)
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalLabel(label: String, modifier: Modifier) {
    Box(modifier.padding(bottom = 6.dp), contentAlignment = Alignment.BottomCenter) {
        Text(label, Modifier.layout { measurable, constraints ->
            val text = measurable.measure(Constraints(maxWidth = constraints.maxHeight))
            layout(text.height, text.width) {
                text.placeWithLayer((text.height - text.width) / 2, (text.width - text.height) / 2) { rotationZ = -90f }
            }
        }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = PaperSans, fontSize = 12.sp,
            lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScoreLine(day: LocalDate, today: LocalDate, score: Int?, showSaved: Boolean, onScore: (Int?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (day == today) "Today" else day.format(DateTimeFormatter.ofPattern("EEE d")),
                fontFamily = PaperSerif, fontSize = 17.sp, lineHeight = 20.sp)
            if (showSaved) Text("✓ Saved", Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelSmall, color = colors.primary)
            else Text("Happy score", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Row(Modifier.glass(radius = 22).padding(2.dp)) {
            moods.forEachIndexed { i, mood ->
                val value = i + 1
                val chosen = value == score
                Box(Modifier.sizeIn(minWidth = 36.dp, minHeight = 40.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (chosen) colors.primary else Color.Transparent)
                    .toggleable(chosen, role = Role.RadioButton) { onScore(if (chosen) null else value) }
                    .semantics { contentDescription = "$value of 5, $mood" }, contentAlignment = Alignment.Center) {
                    Text("$value", fontSize = 18.sp, fontFamily = PaperHand,
                        color = if (chosen) colors.onPrimary else colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun GridNote(entry: JournalEntry?, day: LocalDate, focusNote: Boolean, focusHandled: () -> Unit,
                     onNote: (String) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var tooLong by remember(day) { mutableStateOf(false) }
    LaunchedEffect(day, focusNote) {
        if (focusNote) { requester.requestFocus(); focusHandled() }
    }
    Column(modifier) {
        BasicTextField(value = entry?.note.orEmpty(), onValueChange = {
            tooLong = it.length > 160
            if (!tooLong) onNote(it)
        }, modifier = Modifier.fillMaxWidth().focusRequester(requester)
            .semantics { contentDescription = "Note for $day" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = PaperHand, fontSize = 19.sp, color = colors.onSurface),
            maxLines = 4, cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { input ->
                Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 5.dp), contentAlignment = Alignment.CenterStart) {
                    if (entry?.note.isNullOrEmpty()) Text("Write a line…", fontFamily = PaperHand, fontSize = 19.sp,
                        color = colors.onSurfaceVariant)
                    input()
                }
            })
        val length = entry?.note?.length ?: 0
        if (tooLong || length >= 145) Text(if (tooLong) "160 characters max" else "$length / 160",
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

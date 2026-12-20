package com.ayushpant.habitquest.ui

import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.progressSemantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.key
import com.ayushpant.habitquest.R
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.SavedStateHandle
import com.ayushpant.habitquest.data.Task
import com.ayushpant.habitquest.data.NextHabit
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.balance.suggestDimensions
import com.ayushpant.habitquest.scoring.ScoringConfig
import androidx.compose.material3.IconButton
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import com.ayushpant.habitquest.data.CampaignDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ayushpant.habitquest.data.HabitRepository
import com.ayushpant.habitquest.data.JournalChange
import com.ayushpant.habitquest.data.HabitToday
import com.ayushpant.habitquest.data.HabitType
import com.ayushpant.habitquest.data.PromiseStatus
import com.ayushpant.habitquest.data.Session
import com.ayushpant.habitquest.data.TaskToday
import com.ayushpant.habitquest.data.TodayData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Holds the Today screen's data. It lives while the screen exists, also across rotation. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repo: HabitRepository, private val saved: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    val taskDraft = saved.getStateFlow("taskDraft", "")
    private val submissions = Channel<Task>(Channel.UNLIMITED)
    private val unsaved = mutableStateListOf<Task>()
    val unsavedTasks: List<Task> get() = unsaved
    var lastAdded by mutableStateOf<String?>(null)
        private set

    fun draftTask(text: String) { saved["taskDraft"] = text }
    fun addTask() {
        val name = taskDraft.value.trim()
        if (name.isEmpty()) return
        val date = repo.today()
        val task = Task(name = name, dueDate = date, createdDate = date, basePoints = ScoringConfig.DEFAULT.basePoints,
            mbsMask = maskOf(suggestDimensions(name)))
        if (submissions.trySend(task).isSuccess) draftTask("")
    }

    fun retryTask(task: Task) {
        if (task in unsaved && submissions.trySend(task).isSuccess) unsaved.remove(task)
    }

    fun clearAddedHint() { lastAdded = null }

    private val day = MutableStateFlow(repo.today())
    private fun currentMinute() = repo.localTimeOf(repo.now()).withSecond(0).withNano(0)
    private val clockMinute = MutableStateFlow(currentMinute())
    val localTime = clockMinute.asStateFlow()

    val state: StateFlow<TodayData?> = day
        .flatMapLatest { repo.observeToday(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            for (task in submissions) {
                try {
                    repo.saveTask(task)
                    lastAdded = task.name
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    unsaved.add(task)
                }
            }
        }
        // If the app stays open past midnight, move to the new day.
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                clockMinute.value = currentMinute()
                if (repo.today() != day.value) refresh()
            }
        }
    }

    /** Called each time the screen comes to the front. */
    fun refresh() = viewModelScope.launch {
        clockMinute.value = currentMinute()
        repo.closePendingDays()
        day.value = repo.today()
    }

    val checkedDays = day.flatMapLatest { date ->
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        repo.observeRange(monday, date).map { range -> range.sessions.mapTo(mutableSetOf()) { it.day } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun start(habitId: Long) = viewModelScope.launch { repo.startSession(habitId) }
    fun finish(sessionId: Long) = viewModelScope.launch { repo.finishSession(sessionId) }
    var latestCheck by mutableStateOf<JournalChange?>(null)
        private set

    fun tick(habitId: Long) = viewModelScope.launch {
        repo.setJournalDone(habitId, repo.today(), true)?.let { latestCheck = it }
    }

    fun undoCheck(change: JournalChange) = viewModelScope.launch {
        if (latestCheck != change) return@launch
        latestCheck = null
        repo.undoJournalChange(change)
    }

    fun confirmDetected(sessionId: Long) = viewModelScope.launch { repo.confirmSuggestion(sessionId) }
    fun rejectDetected(sessionId: Long) = viewModelScope.launch { repo.rejectSuggestion(sessionId) }

    /** App habit tile (spec 5.1): record the launch, then open the linked app. */
    fun openApp(context: android.content.Context, habit: com.ayushpant.habitquest.data.Habit) = viewModelScope.launch {
        repo.recordLaunch(habit.id)
        val launch = habit.sourcePackage?.let { context.packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) context.startActivity(launch) else repo.startSession(habit.id) // app gone: a manual session
    }
    fun remove(sessionId: Long) = viewModelScope.launch { repo.removeSession(sessionId) }
    fun editStart(sessionId: Long, time: LocalTime) = viewModelScope.launch { repo.editSessionStart(sessionId, time) }
    fun timeOf(session: Session): LocalTime = repo.localTimeOf(session.startTime)

    fun completeTask(taskId: Long) = viewModelScope.launch { repo.completeTask(taskId) }
    fun reopenTask(taskId: Long) = viewModelScope.launch { repo.reopenTask(taskId) }
}

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_TITLE = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val DUE_DAY = DateTimeFormatter.ofPattern("EEE d MMM")

private fun timeOfMillis(ms: Long): LocalTime = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalTime()

/**
 * Habits lead the daily page. Check circles log completion, and each row opens its other actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onAdd: (ItemKind) -> Unit,
    onEditHabit: (Long) -> Unit,
    onEditTask: (Long) -> Unit,
    onCollection: () -> Unit = {},
    onRewards: () -> Unit = {},
    onWorld: () -> Unit = {},
    onSettings: () -> Unit = {},
    campaign: CampaignDao? = null,
    onFirstHabit: () -> Unit = { onAdd(ItemKind.HABIT) },
) {
    val data by vm.state.collectAsStateWithLifecycle()
    val week by vm.checkedDays.collectAsStateWithLifecycle()
    val time by vm.localTime.collectAsStateWithLifecycle()
    var showRest by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val journey by remember(campaign) {
        campaign?.observePayload()?.map { raw ->
            val save = raw?.let(::JSONObject)
            val player = save?.optJSONObject("db")
            val partner = save?.optString("partnerForm").orEmpty().takeUnless { it.isBlank() || it == "null" }
                ?: player?.optString("companion").orEmpty().takeUnless { it.isBlank() || it == "null" }
            val badges = player?.optJSONObject("world")?.optJSONArray("badges")
            val earned = badges?.let { rows -> (0 until rows.length()).map { rows.optString(it) }.toSet() }.orEmpty()
            val missing = crestNames.indices.filter { "c${it + 1}" !in earned }
            JourneyCardData(partner, missing.firstOrNull(), crestNames.size - missing.size)
        }?.distinctUntilChanged()?.flowOn(Dispatchers.Default) ?: flowOf(JourneyCardData())
    }.collectAsStateWithLifecycle(initialValue = JourneyCardData())
    var editing by remember { mutableStateOf<Session?>(null) }
    var selectedHabit by remember { mutableStateOf<Long?>(null) }

    val animateMilestones = android.animation.ValueAnimator.areAnimatorsEnabled()

    // Celebrate what was just finished: compare with the data before the change.
    var previous by remember { mutableStateOf<TodayData?>(null) }
    var celebration by remember { mutableStateOf<Celebration?>(null) }
    LaunchedEffect(data) {
        val now = data ?: return@LaunchedEffect
        previous?.let { before ->
            if (before.day != now.day || now.habits.count { it.isDone } < before.habits.count { it.isDone } ||
                now.tasks.count { it.isDone } < before.tasks.count { it.isDone }) celebration = null
            celebrationFor(before, now)?.let { celebration = it }
        }
        previous = now
    }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold { padding ->
            val today = data ?: return@Scaffold
            val planned = today.habits.filter { it.plannedToday || it.isDone || it.inProgress != null || it.suggested != null }
            val resting = today.habits - planned.toSet()
            val scheduled = today.habits.count { it.plannedToday }
            val logged = today.habits.count { it.plannedToday && it.isDone }
            val order = compareBy<HabitToday>({ it.habit.windowStart }, { it.habit.id })
            val focus = planned.asSequence().filter { !it.isDone && (it.inProgress != null || it.suggested != null || (it.plannedToday && it.skip == null)) }
                .minWithOrNull(compareBy<HabitToday> {
                    when {
                        it.inProgress != null -> 0
                        it.suggested != null -> 1
                        time in it.habit.windowStart..it.habit.windowEnd -> 2
                        time < it.habit.windowStart -> 3
                        else -> 4
                    }
                }.then(order))
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    item {
                        PaperMasthead {
                            GlassAction(onClick = onRewards) { Text("Lv ${today.level.number} · ${today.coins} coins", style = MaterialTheme.typography.labelLarge) }
                            GlassAction(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings", Modifier.size(17.dp)) }
                        }
                        val title = when {
                            scheduled > 0 && logged == scheduled && focus == null -> "Habits complete"
                            scheduled == 0 && today.habits.isNotEmpty() && focus == null -> "A rest day"
                            else -> greeting(time.hour)
                        }
                        TodayScenery(journey, today.day, title, companionMood(today.habits, time),
                            today.habits.count { it.isDone }, onWorld, onCollection)
                        if (today.habits.isNotEmpty()) WeekCheckIns(today.day, week)
                    }
                    item {
                        SectionHeading("Your habits") {
                            if (scheduled > 0) Text("$logged of $scheduled", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                            if (today.habits.isNotEmpty()) IconButton(onClick = { onAdd(ItemKind.HABIT) }) {
                                Icon(Icons.Default.Add, "Add habit", Modifier.size(18.dp))
                            }
                        }
                        if (scheduled > 0) DayProgress(logged, scheduled)
                    }
                    if (today.habits.isEmpty()) item {
                        Text("Start small. Even one habit can move your adventure forward.",
                            Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = onFirstHabit, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Add your first habit") }
                    }
                    items((if (showRest) planned + resting else planned).sortedWith(order), key = { "habit-${it.habit.id}" }) { h ->
                        HabitRow(
                            h = h,
                            focused = h.habit.id == focus?.habit?.id, time = time,
                            onCheck = {
                                val done = h.done.firstOrNull()
                                when {
                                    done != null -> editing = done
                                    h.inProgress != null -> vm.finish(h.inProgress.id)
                                    h.suggested != null -> vm.confirmDetected(h.suggested.id)
                                    else -> vm.tick(h.habit.id)
                                }
                            },
                            onOpen = { selectedHabit = h.habit.id },
                            onConfirmDetected = { vm.confirmDetected(it.id) },
                            onRejectDetected = { vm.rejectDetected(it.id) },
                            onFinish = { vm.finish(it.id) },
                            onCancel = { vm.remove(it.id) },
                        )
                    }
                    if (focus == null && today.next != null) item(key = "next-visit") {
                        NextVisit(today.day, today.next)
                    }
                    if (resting.isNotEmpty()) item {
                        TextButton(onClick = { showRest = !showRest }, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(if (showRest) "Hide resting habits" else "Show resting habits (${resting.size})")
                        }
                    }
                    if (today.tasks.isNotEmpty()) item { SectionHeading("Tasks", "Hold a task to edit") }
                    items(today.tasks, key = { "task-${it.task.id}" }) { t ->
                        TaskRow(t, onCheck = { if (t.isDone) vm.reopenTask(t.task.id) else vm.completeTask(t.task.id) },
                            onOpen = { onEditTask(t.task.id) })
                    }

                }
                celebration?.let { result ->
                    val change = vm.latestCheck?.takeIf { it.addedId != null && it.addedId == result.sessionId && it.day == today.day }
                    val task = result.completedTaskId
                    val undo: (() -> Unit)? = when {
                        change != null -> { { vm.undoCheck(change) } }
                        task != null -> { { vm.reopenTask(task) } }
                        else -> null
                    }
                    CheckInReceipt(result, onUndo = undo, onDone = {
                        if (celebration?.id == result.id) celebration = null
                    })
                }
                QuickTaskEntry(vm)
            }
        }
        celebration?.takeIf { it.big && animateMilestones }?.let { MilestoneConfetti(it.id) }
    }

    // ---- Panels and dialogs ----------------------------------------------------------------------
    data?.habits?.firstOrNull { it.habit.id == selectedHabit }?.let { h ->
            ModalBottomSheet(onDismissRequest = { selectedHabit = null }) {
                HabitActions(
                    h = h,
                    timeOf = vm::timeOf,
                    onAction = { action ->
                        selectedHabit = null
                        when (action) {
                            HabitAction.DONE_NOW -> vm.tick(h.habit.id)
                            HabitAction.START -> vm.start(h.habit.id)
                            HabitAction.OPEN_APP -> vm.openApp(context, h.habit)
                            HabitAction.CHANGE -> h.done.firstOrNull()?.let { editing = it }
                            HabitAction.CANT_TODAY -> context.startActivity(
                                com.ayushpant.habitquest.reminders.PopupActivity.promiseIntent(context, -1L, h.habit.id)
                            )
                            HabitAction.EDIT -> onEditHabit(h.habit.id)
                        }
                    },
                )
            }
        }

    editing?.let { s ->
        SessionDialog(
            session = s,
            start = vm.timeOf(s),
            onChangeStart = { vm.editStart(s.id, it); editing = null },
            onRemove = { vm.remove(s.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Hello"
}

@Composable
private fun DayProgress(logged: Int, scheduled: Int) {
    val colors = MaterialTheme.colorScheme
    val fraction = logged.toFloat() / scheduled
    val track = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 7.dp)
    if (scheduled <= 12) {
        Row(track.progressSemantics(fraction), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(scheduled) { index ->
                val ink by animateColorAsState(if (index < logged) colors.primary else colors.outlineVariant,
                    animationSpec = tween(180), label = "Habit logged")
                Spacer(Modifier.weight(1f).height(4.dp).background(ink, CircleShape))
            }
        }
    } else {
        LinearProgressIndicator(progress = { fraction }, modifier = track.height(4.dp),
            color = colors.primary, trackColor = colors.outlineVariant, drawStopIndicator = {})
    }
}

@Composable
private fun SectionHeading(name: String, count: String = "", action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action()
        if (count.isNotEmpty()) Text(count, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val crestNames = listOf("Stone Crest", "Spark Crest", "Bloom Crest", "Wave Crest", "Forge Crest", "Grove Crest", "Frost Crest", "Summit Crest")
private data class JourneyCardData(val partner: String? = null, val nextCrest: Int? = 0, val earned: Int = 0)

@Composable
private fun TodayScenery(journey: JourneyCardData, day: LocalDate, title: String, mood: CompanionMood,
                         checkIns: Int, onWorld: () -> Unit, onCollection: () -> Unit) {
    val context = LocalContext.current
    val partner = journey.partner
    val chapter = (journey.nextCrest ?: crestNames.lastIndex) + 1
    val scene by produceState<Bitmap?>(null, chapter) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("vale/art/scenery/view-c$chapter.webp").use { BitmapFactory.decodeStream(it) }
        }
    }
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp)
        .clip(shape).background(Color(0xFF244638))) {
        scene?.let { Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            Color(0xF019352F), Color(0xC3234133), Color(0x461E3529), Color(0x15183228)))))
        Row(Modifier.fillMaxWidth().heightIn(min = 139.dp).padding(start = 17.dp, end = 9.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(day.format(DAY_TITLE), color = Color.White, style = MaterialTheme.typography.labelLarge)
                Text(title, color = Color.White, fontFamily = PaperSerif, fontSize = 31.sp, lineHeight = 35.sp,
                    letterSpacing = (-.8).sp)
                val destination = when {
                    partner == null && checkIns > 0 -> "Choose a partner"
                    partner == null -> "Visit Willowby"
                    else -> journey.nextCrest?.let { crestNames[it] } ?: "Explore the Vale"
                }
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open World, ${journey.earned} of ${crestNames.size} crests earned", onClick = onWorld)
                    .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.background(Color(0xC7223F35), CircleShape).border(1.dp, Color(0x7EF1EFCE), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(painterResource(R.drawable.paper_map), null, Modifier.size(14.dp), tint = Color.White)
                        Text(destination, style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Text("›", color = Color.White)
                    }
                }
            }
            if (partner != null) {
                key(partner, day) {
                    TodayCompanion(partner, mood, checkIns, onCollection)
                }
            }
        }
    }
}

@Composable
private fun NextVisit(day: LocalDate, next: NextHabit) {
    val colors = MaterialTheme.colorScheme
    val date = if (next.date == day.plusDays(1)) "Tomorrow" else next.date.format(DUE_DAY)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)
        .background(colors.primaryContainer.copy(alpha = .58f), RoundedCornerShape(14.dp))
        .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.paper_sun), null, tint = colors.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text("$date · ${next.time.format(HHMM)}" + if (next.promised) " · Promised" else "",
                style = MaterialTheme.typography.labelMedium, color = colors.primary)
            val cue = next.habit.cueLine?.takeIf { it.isNotBlank() }
            Text(listOfNotNull(next.habit.name, cue).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        }
    }
}

@Composable
private fun WeekCheckIns(day: LocalDate, week: Set<LocalDate>) {
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val colors = MaterialTheme.colorScheme
    val count = week.count { it in monday..day }
    Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 16.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(2.8f)) {
            Text("This week", style = MaterialTheme.typography.labelLarge)
            Text(when (count) {
                0 -> "No logs yet"
                1 -> "1 day logged"
                else -> "$count days logged"
            }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        repeat(7) { index ->
            val date = monday.plusDays(index.toLong())
            val logged = date in week
            val current = date == day
            val status = when {
                logged -> "checked in"
                date > day -> "upcoming"
                else -> "no check-in"
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                contentDescription = "$date, $status"
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.format(DateTimeFormatter.ofPattern("EEEEE")), style = MaterialTheme.typography.labelSmall,
                    color = if (current) colors.primary else colors.onSurfaceVariant)
                Box(Modifier.size(25.dp)
                    .background(if (logged) colors.primary else Color.Transparent, CircleShape)
                    .then(if (current) Modifier.border(1.5.dp, colors.primary, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center) {
                    if (logged) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
                    else Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) colors.primary else colors.onSurfaceVariant)
                }
            }
        }
    }
}

/** The main row logs or finishes a habit. Its trailing menu holds the other actions. */
@Composable
private fun HabitRow(
    h: HabitToday,
    focused: Boolean,
    time: LocalTime,
    onCheck: () -> Unit,
    onOpen: () -> Unit,
    onConfirmDetected: (Session) -> Unit,
    onRejectDetected: (Session) -> Unit,
    onFinish: (Session) -> Unit,
    onCancel: (Session) -> Unit,
) {
    val firstDone = h.done.firstOrNull()
    val actionLabel = when {
        h.isDone -> "${h.habit.name} done. Change or undo"
        h.inProgress != null -> "Finish ${h.habit.name}"
        h.suggested != null -> "Confirm ${h.habit.name}"
        else -> "Mark ${h.habit.name} done"
    }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val surface = if (focused) Modifier.background(colors.primaryContainer, shape)
        .border(1.dp, colors.primary.copy(alpha = .38f), shape) else Modifier
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).then(surface)) {
        Row(Modifier.fillMaxWidth().clip(shape).clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onCheck)
            .heightIn(min = 55.dp).padding(start = 12.dp, end = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            val outline = if (focused || h.isDone) colors.primary else colors.outline
            Box(Modifier.size(25.dp)
                .background(if (h.isDone) colors.primaryContainer else Color.Transparent, CircleShape)
                .border(if (focused) 2.dp else 1.dp, outline, CircleShape), contentAlignment = Alignment.Center) {
                if (h.isDone) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = colors.primary)
                else if (focused) Box(Modifier.size(7.dp).background(colors.primary, CircleShape))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                Text(h.habit.name, style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, color = colors.onSurface)
                val (status, color) = habitStatus(h)
                val detail = buildList {
                    if (status == null || (firstDone == null && h.inProgress == null && h.suggested == null)) {
                        if (focused && status == null) {
                            if (time in h.habit.windowStart..h.habit.windowEnd) add("Open now")
                            else if (time < h.habit.windowStart) add("Up next")
                        }
                        add("${h.habit.windowStart.format(HHMM)}–${h.habit.windowEnd.format(HHMM)}")
                    }
                    if (status != null) add(status)
                    else when (h.habit.type) {
                        HabitType.APP -> add("Linked app")
                        HabitType.ZONE -> add("Location")
                        HabitType.MANUAL -> Unit
                    }
                    if (h.streakDays > 1) add("${h.streakDays}-day streak")
                }.joinToString(" · ")
                if (focused) h.habit.cueLine?.takeIf { it.isNotBlank() }?.let { cue ->
                    Text(cue, style = MaterialTheme.typography.bodyMedium, color = colors.primary)
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = color ?: colors.onSurfaceVariant)
            }
            if (focused) {
                val verb = when {
                    h.inProgress != null -> "Finish"
                    h.suggested != null -> "Confirm"
                    else -> "Check in"
                }
                Text(verb, Modifier.background(colors.primary, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.onPrimary)
            } else if (firstDone != null) {
                Text("+${h.points}", style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            IconButton(onClick = onOpen) { Icon(Icons.Default.MoreVert, "Options for ${h.habit.name}",
                Modifier.size(17.dp), tint = colors.onSurfaceVariant) }
        }
        if (firstDone == null && (h.inProgress != null || h.suggested != null)) {
            Row(Modifier.padding(start = 44.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (h.inProgress != null) {
                    if (!focused) TextButton(onClick = { onFinish(h.inProgress) }) { Text("Finish") }
                    TextButton(onClick = { onCancel(h.inProgress) }) { Text("Cancel timer") }
                } else if (h.suggested != null) {
                    if (!focused) TextButton(onClick = { onConfirmDetected(h.suggested) }) { Text("Confirm") }
                    TextButton(onClick = { onRejectDetected(h.suggested) }) { Text("Not me") }
                }
            }
        }
        if (!focused) HorizontalDivider(Modifier.padding(start = 49.dp, end = 8.dp), color = colors.outlineVariant)
    }
}

/** One short line under the habit name, or null when the chips say enough. Colour: null = default. */
@Composable
private fun habitStatus(h: HabitToday): Pair<String?, Color?> {
    val firstDone = h.done.firstOrNull()
    return when {
        firstDone != null -> {
            val kept = if (h.promise?.status == PromiseStatus.KEPT) " · 🤝 promise kept" else ""
            "Done at ${timeOfMillis(firstDone.startTime).format(HHMM)}$kept" to MaterialTheme.colorScheme.primary
        }
        h.suggested != null -> {
            val s = h.suggested
            "🎧 ${(s.endTime!! - s.startTime) / 60_000} min detected (${timeOfMillis(s.startTime).format(HHMM)}). Was it you?" to null
        }
        h.inProgress != null && h.habit.type == HabitType.ZONE -> "📍 There since ${timeOfMillis(h.inProgress.startTime).format(HHMM)}" to MaterialTheme.colorScheme.primary
        h.inProgress != null -> "● Going since ${timeOfMillis(h.inProgress.startTime).format(HHMM)}" to MaterialTheme.colorScheme.primary
        h.promise != null -> "🤝 You promised: ${timeOfMillis(h.promise.dueAt).format(HHMM)} today" to MaterialTheme.colorScheme.tertiary
        h.skip != null -> (if (h.skip.promised) "Skipped today · promise made" else "Skipped today") to null
        !h.scheduledToday -> "Rest day" to null
        else -> null to null
    }
}

private enum class HabitAction { DONE_NOW, START, OPEN_APP, CHANGE, CANT_TODAY, EDIT }

/** The panel that opens when a habit is tapped: every action in plain words. */
@Composable
private fun HabitActions(h: HabitToday, timeOf: (Session) -> LocalTime, onAction: (HabitAction) -> Unit) {
    val done = h.done.firstOrNull()
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(h.habit.name, style = MaterialTheme.typography.titleLarge)
        Text(
            buildString {
                append("Planned ${h.habit.windowStart.format(HHMM)}–${h.habit.windowEnd.format(HHMM)}")
                if (h.streakDays > 0) append(" · 🔥 ${h.streakDays}-day streak")
                if (done != null) append(" · done at ${timeOf(done).format(HHMM)}, +${h.points}")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (done == null) {
            SheetButton("✓  I did it", primary = true) { onAction(HabitAction.DONE_NOW) }
            when (h.habit.type) {
                HabitType.APP -> SheetButton("🎧  Open the app") { onAction(HabitAction.OPEN_APP) }
                else -> if (h.inProgress == null) SheetButton("▶  Start now, finish later") { onAction(HabitAction.START) }
            }
            if (h.skip == null) SheetButton("🤝  Can't today") { onAction(HabitAction.CANT_TODAY) }
        } else {
            SheetButton("🕖  Change time or undo") { onAction(HabitAction.CHANGE) }
        }
        SheetButton("✏️  Edit habit") { onAction(HabitAction.EDIT) }
    }
}

@Composable
private fun SheetButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    if (primary) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }
    } else {
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(text, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun QuickTaskEntry(vm: TodayViewModel) {
    val name by vm.taskDraft.collectAsStateWithLifecycle()
    val added = vm.lastAdded
    LaunchedEffect(added) {
        if (added != null) { delay(1_600); vm.clearAddedHint() }
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        BasicTextField(value = name, onValueChange = vm::draftTask,
            modifier = Modifier.fillMaxWidth().glass(radius = 25).semantics { contentDescription = "Add a task for today" },
            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { vm.addTask() }),
            decorationBox = { input ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (name.isEmpty()) Text(added?.let { "Added · $it" } ?: "Add a task for today…",
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (added == null) colors.onSurfaceVariant else colors.primary)
                        input()
                    }
                    if (name.isNotBlank()) IconButton(onClick = vm::addTask) {
                        Icon(Icons.Default.Check, "Save task", tint = colors.primary)
                    }
                }
            })
        vm.unsavedTasks.firstOrNull()?.let { task ->
            TextButton(onClick = { vm.retryTask(task) }) { Text("Retry adding “${task.name}”", color = colors.error) }
        }
    }
}

@Composable
private fun TaskRow(t: TaskToday, onCheck: () -> Unit, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val action = if (t.isDone) "Reopen task" else "Complete task"
        Row(Modifier.fillMaxWidth().combinedClickable(role = Role.Checkbox, onClickLabel = action,
            onClick = onCheck, onLongClickLabel = "Edit task", onLongClick = onOpen)
            .semantics { toggleableState = ToggleableState(t.isDone) }.heightIn(min = 52.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).background(if (t.isDone) colors.primary else Color.Transparent, CircleShape)
                .border(1.4.dp, if (t.isDone) colors.primary else colors.outline, CircleShape),
                contentAlignment = Alignment.Center) {
                if (t.isDone) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = colors.onPrimary)
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(t.task.name, style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (t.isDone) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                val due = when {
                    t.isDone -> if (t.daysLate > 0) "Done late" else "Done on time"
                    t.daysLate > 0 -> "Overdue ${dayCount(t.daysLate)}"
                    t.daysLate == 0L -> "Today"
                    else -> t.task.dueDate.format(DUE_DAY)
                }
                Text(if (!t.isDone && t.task.dueTime != null) "$due · ${t.task.dueTime.format(HHMM)}" else due,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text("+${t.points}", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

private fun dayCount(days: Long) = if (days == 1L) "1 day" else "$days days"

/** Opens for a done habit: fix the time, or remove a mistaken tick. Also used by History. */
@Composable
internal fun SessionDialog(
    session: Session,
    start: LocalTime,
    onChangeStart: (LocalTime) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var confirmRemove by remember(session.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirmRemove) "Remove this session?" else "Done at ${start.format(HHMM)}") },
        text = {
            Text(
                if (confirmRemove) "Its points are removed from today."
                else "+${session.points} points. If you did it at another time, change the time: points follow the time."
            )
        },
        confirmButton = {
            if (confirmRemove) {
                TextButton(onClick = onRemove) { Text("Remove") }
            } else {
                TextButton(onClick = {
                    TimePickerDialog(
                        context,
                        { _, h, m -> onChangeStart(LocalTime.of(h, m)) },
                        start.hour, start.minute, DateFormat.is24HourFormat(context),
                    ).show()
                }) { Text("Change time") }
            }
        },
        dismissButton = {
            Row {
                if (!confirmRemove) TextButton(onClick = { confirmRemove = true }) { Text("Not done") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

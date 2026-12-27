package com.ayushpant.habitquest.ui

import com.ayushpant.habitquest.scoring.PauseRules
import com.ayushpant.habitquest.stats.NextGoal
import com.ayushpant.habitquest.stats.nextGoal
import com.ayushpant.habitquest.reminders.ReminderScheduler
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import com.ayushpant.habitquest.scoring.isAnytime
import com.ayushpant.habitquest.scoring.windowLabel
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.foundation.lazy.LazyListScope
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
import kotlinx.coroutines.flow.combine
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

    // Bumping this restarts the data stream, so a Today page that never got its data can recover.
    private val reloads = MutableStateFlow(0)
    fun reload() { reloads.value++ }

    val state: StateFlow<TodayData?> = combine(day, reloads) { date, _ -> date }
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
        repo.fillMissingDimensions()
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

    /**
     * Ticking a calendar event is the user's own action: it becomes a normal task due today, completed right away,
     * so it earns the usual task points. Nothing happens unless the user taps Done.
     */
    fun completeEvent(title: String) = viewModelScope.launch {
        val day = repo.today()
        val name = title.trim().take(120).ifBlank { return@launch }
        val id = repo.saveTask(com.ayushpant.habitquest.data.Task(name = name, dueDate = day, basePoints = 0, createdDate = day,
            mbsMask = com.ayushpant.habitquest.balance.maskOf(com.ayushpant.habitquest.balance.suggestDimensions(name))))
        repo.completeTask(id)
    }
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
    onEndEasyWeek: () -> Unit = {},
    /** The new-user walkthrough: null when finished or never started. */
    coach: CoachStep? = null,
    onCoach: (CoachStep?) -> Unit = {},
    onCoachWorld: () -> Unit = {},
    /** Today's calendar events. The default reads the phone's calendar, only when the user switched it on. */
    calendarSource: suspend (android.content.Context, java.time.LocalDate) -> List<com.ayushpant.habitquest.calendar.CalendarEvent> = { c, d ->
        if (com.ayushpant.habitquest.calendar.CalendarPrefs.on(c)) com.ayushpant.habitquest.calendar.CalendarEvents.today(c, d) else emptyList()
    },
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

    // Reminders need either the notification permission or "display over other apps". A new user has neither
    // (Android asks nothing by itself), so ask once after the first habit exists, and keep a card until it is on.
    var resumes by remember { mutableIntStateOf(0) }
    val canRemind = remember(resumes) { ReminderScheduler.canNotify(context) || ReminderScheduler.canDrawOverlays(context) }
    val prefs = remember { context.getSharedPreferences("habitquest_ui", android.content.Context.MODE_PRIVATE) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumes++ }
    fun turnOnReminders() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Android will not show its question again after a refusal: open the app's notification page instead.
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
    val hasHabits = data?.habits?.isNotEmpty() == true
    // A new user is in the first two walkthrough steps: do not stack Android's question and the reminder card on top.
    // The question comes after "Got it" (or "Skip the tour"), once the first win has been seen.
    val firstWinInProgress = coach == CoachStep.CHECK_IN || coach == CoachStep.FIRST_WIN
    LaunchedEffect(hasHabits, canRemind, firstWinInProgress) {
        if (hasHabits && !canRemind && !firstWinInProgress && !prefs.getBoolean("asked_notifications", false)) turnOnReminders()
    }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        resumes++
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold { padding ->
            val today = data ?: run {
                // No data yet. Show a message instead of an empty page, and ask again every 3 seconds.
                LaunchedEffect(Unit) { while (true) { delay(3_000); vm.reload() } }
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Loading your day…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                return@Scaffold
            }
            val planned = today.habits.filter { it.plannedToday || it.isDone || it.inProgress != null || it.suggested != null }
            val resting = today.habits - planned.toSet()
            val scheduled = today.habits.count { it.plannedToday }
            val logged = today.habits.count { it.plannedToday && it.isDone }
            // Habits with a time come first; "Anytime" habits follow, so they never crowd out a timed one.
            val order = compareBy<HabitToday>({ isAnytime(it.habit.windowStart, it.habit.windowEnd) }, { it.habit.windowStart }, { it.habit.id })
            val focus = planned.asSequence().filter { !it.isDone && (it.inProgress != null || it.suggested != null || (it.plannedToday && it.skip == null)) }
                .minWithOrNull(compareBy<HabitToday> {
                    when {
                        it.inProgress != null -> 0
                        it.suggested != null -> 1
                        isAnytime(it.habit.windowStart, it.habit.windowEnd) -> 5
                        time in it.habit.windowStart..it.habit.windowEnd -> 2
                        time < it.habit.windowStart -> 3
                        else -> 4
                    }
                }.then(order))
            // Today's calendar events (read only), only when the user switched it on and allowed it.
            val calendarContext = LocalContext.current
            val calendarEvents by androidx.compose.runtime.produceState(emptyList<com.ayushpant.habitquest.calendar.CalendarEvent>(), today.day) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { calendarSource(calendarContext, today.day) }
            }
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
                    PauseRules.activeUntil(today.day)?.let { until ->
                        item(key = "easy-week") { EasyWeekCard(until, onResume = onEndEasyWeek) }
                    }
                    if (coach != null && today.habits.isNotEmpty()) item(key = "coach") {
                        CoachCard(coach, anyDone = today.habits.any { it.isDone }, onCoach = onCoach, onWorld = onCoachWorld)
                    }
                    if (!canRemind && !firstWinInProgress && today.habits.isNotEmpty()) item(key = "reminder-permission") {
                        ReminderPermissionCard(onTurnOn = ::turnOnReminders)
                    }
                    if (today.idleDays >= 3 && today.habits.isNotEmpty()) item {
                        WelcomeBackCard(today.idleDays)
                    }
                    // While an easy week is on, paused days cannot build a streak, so the line would only confuse.
                    if (today.habits.isNotEmpty() && today.rewards.starterChoices.isEmpty() && PauseRules.activeUntil(today.day) == null) {
                        val goal = nextGoal(
                            eggCoinsLeft = today.rewards.egg?.let { it.needed - it.total },
                            pointsToLevel = today.level.toNext, nextLevel = today.level.number + 1,
                            streak = today.habits.maxOfOrNull { it.streakDays } ?: 0,
                            doneToday = scheduled > 0 && logged == scheduled,
                        )
                        if (goal != null) item(key = "next-goal") { NextGoalCard(goal) }
                    }
                    // Open tasks come first: they have a due date and can go overdue. With none open the list stays below.
                    val tasksFirst = today.tasks.any { !it.isDone }
                    fun LazyListScope.taskSection() {
                        // A calendar event with the same name as a task today is that task (for example one added to the calendar).
                        val events = calendarEvents.filter { e -> today.tasks.none { it.task.name.trim().equals(e.title.trim(), ignoreCase = true) } }
                        val sorted = today.tasks.sortedWith(compareBy({ it.isDone }, { it.task.dueDate }, { it.task.dueTime ?: LocalTime.MAX }))
                        if (sorted.isNotEmpty() || events.isNotEmpty()) item(key = "tasks-heading") {
                            SectionHeading("Tasks", if (today.tasks.isEmpty()) "" else "${today.tasks.count { it.isDone }} of ${today.tasks.size}")
                        }
                        items(sorted.filter { !it.isDone }, key = { "task-${it.task.id}" }) { t ->
                            TaskRow(t, onCheck = { vm.completeTask(t.task.id) }, onOpen = { onEditTask(t.task.id) })
                        }
                        items(events, key = { "event-${it.begin}-${it.title}" }) { e ->
                            EventRow(e, onDone = { vm.completeEvent(e.title) })
                        }
                        items(sorted.filter { it.isDone }, key = { "task-${it.task.id}" }) { t ->
                            TaskRow(t, onCheck = { vm.reopenTask(t.task.id) }, onOpen = { onEditTask(t.task.id) })
                        }
                    }
                    if (tasksFirst) taskSection()
                    item {
                        SectionHeading("Your habits") {
                            if (scheduled > 0) Text("$logged of $scheduled", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                            if (today.habits.isNotEmpty()) TextButton(onClick = { onAdd(ItemKind.HABIT) }) {
                                Text("Add habit")
                            }
                        }

                    }
                    if (today.habits.isEmpty()) item {
                        Text("One small habit earns 20 trail steps. A task earns 10.",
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
                    if (!tasksFirst) taskSection()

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
                    partner == null -> "Open World"
                    else -> journey.nextCrest?.let { crestNames[it] } ?: "Explore the Vale"
                }
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open World, ${journey.earned} of ${crestNames.size} crests earned", onClick = onWorld)
                    .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.background(Color(0xC7223F35), CircleShape).border(1.dp, Color(0x7EF1EFCE), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
        Column(Modifier.weight(1f)) {
            val at = if (isAnytime(next.habit.windowStart, next.habit.windowEnd) && !next.promised) "Anytime" else next.time.format(HHMM)
            Text("$date · $at" + if (next.promised) " · Promised" else "",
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
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                Text(h.habit.name, style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, color = colors.onSurface)
                val (status, color) = habitStatus(h)
                val detail = buildList {
                    if (status == null || (firstDone == null && h.inProgress == null && h.suggested == null)) {
                        if (status == null && h.plannedToday) {
                            // Every open habit says where its window stands, not only the highlighted one.
                            when {
                                isAnytime(h.habit.windowStart, h.habit.windowEnd) -> add("Anytime today")
                                time in h.habit.windowStart..h.habit.windowEnd -> add("Open now")
                                time < h.habit.windowStart -> add(if (focused) "Up next" else "Later today")
                                else -> add("Window passed")
                            }
                        }
                        if (!isAnytime(h.habit.windowStart, h.habit.windowEnd)) add(windowLabel(h.habit.windowStart, h.habit.windowEnd))
                    }
                    if (status != null) add(status)
                    else when (h.habit.type) {
                        HabitType.APP -> add("Linked app")
                        HabitType.ZONE -> add("Location")
                        HabitType.MANUAL -> Unit
                    }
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
            } else if (!h.isDone && h.inProgress == null && h.suggested == null && h.plannedToday && h.skip == null) {
                // The whole row logs the habit, so every open row shows the same button (outlined when not highlighted).
                Text("Check in", Modifier.border(1.dp, colors.primary.copy(alpha = .6f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary)
            }
            TextButton(onClick = onOpen, modifier = Modifier.semantics {
                contentDescription = "Options for ${h.habit.name}"
            }) { Text("Edit", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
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
        if (!focused) HorizontalDivider(Modifier.padding(start = 12.dp, end = 8.dp), color = colors.outlineVariant)
    }
}

/** One short line under the habit name, or null when the chips say enough. Colour: null = default. */
@Composable
private fun habitStatus(h: HabitToday): Pair<String?, Color?> {
    val firstDone = h.done.firstOrNull()
    return when {
        firstDone != null -> {
            val kept = if (h.promise?.status == PromiseStatus.KEPT) " · promise kept" else ""
            "Done at ${timeOfMillis(firstDone.startTime).format(HHMM)}$kept" to MaterialTheme.colorScheme.primary
        }
        h.suggested != null -> {
            val s = h.suggested
            "${(s.endTime!! - s.startTime) / 60_000} min detected (${timeOfMillis(s.startTime).format(HHMM)}). Was it you?" to null
        }
        h.inProgress != null && h.habit.type == HabitType.ZONE -> "There since ${timeOfMillis(h.inProgress.startTime).format(HHMM)}" to MaterialTheme.colorScheme.primary
        h.inProgress != null -> "Going since ${timeOfMillis(h.inProgress.startTime).format(HHMM)}" to MaterialTheme.colorScheme.primary
        h.promise != null -> "You promised: ${timeOfMillis(h.promise.dueAt).format(HHMM)} today" to MaterialTheme.colorScheme.tertiary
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
                append("Planned ${windowLabel(h.habit.windowStart, h.habit.windowEnd)}")
                if (h.streakDays > 0) append(" · ${h.streakDays}-day streak")
                if (h.bestStreak > h.streakDays && h.bestStreak >= 3) append(" · best ${h.bestStreak}")
                if (done != null) append(" · done at ${timeOf(done).format(HHMM)}, +${h.points}")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (done == null) {
            SheetButton("Check in", primary = true) { onAction(HabitAction.DONE_NOW) }
            when (h.habit.type) {
                HabitType.APP -> SheetButton("Open the app") { onAction(HabitAction.OPEN_APP) }
                else -> if (h.inProgress == null) SheetButton("Start now, finish later") { onAction(HabitAction.START) }
            }
            if (h.skip == null) SheetButton("Can't today") { onAction(HabitAction.CANT_TODAY) }
        } else {
            SheetButton("Change time or undo") { onAction(HabitAction.CHANGE) }
        }
        SheetButton("Edit habit") { onAction(HabitAction.EDIT) }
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
                    Box(Modifier.weight(1f)) {
                        if (name.isEmpty()) Text(added?.let { "Added · $it" } ?: "Add a task for today…",
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (added == null) colors.onSurfaceVariant else colors.primary)
                        input()
                    }
                    if (name.isNotBlank()) TextButton(onClick = vm::addTask, modifier = Modifier.semantics { contentDescription = "Save task" }) {
                        Text("Add")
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
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(t.task.name, style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (t.isDone) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                val due = when {
                    t.isDone -> "Done"
                    t.daysLate > 0 -> "Overdue ${dayCount(t.daysLate)}"
                    t.daysLate == 0L -> "Today"
                    else -> t.task.dueDate.format(DUE_DAY)
                }
                Text(if (!t.isDone && t.task.dueTime != null) "$due · ${t.task.dueTime.format(HHMM)}" else due,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(if (t.isDone) "Reopen" else "Complete", style = MaterialTheme.typography.labelLarge, color = colors.primary)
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
        title = { Text(if (confirmRemove) "Undo this check-in?" else "Done at ${start.format(HHMM)}") },
        text = {
            Text(
                if (confirmRemove) "Its points are taken off today."
                else "+${session.points} points. If you did it at another time, change the time: points follow the time."
            )
        },
        confirmButton = {
            if (confirmRemove) {
                TextButton(onClick = onRemove) { Text("Undo check-in") }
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
                if (!confirmRemove) TextButton(onClick = { confirmRemove = true }) { Text("Undo check-in") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

/**
 * Shown when the user has been away a few days. Warm and short: nothing was lost, and any one
 * habit counts as coming back. No numbers about what was missed.
 */
@Composable
private fun WelcomeBackCard(idleDays: Int) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .background(colors.primaryContainer, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Welcome back", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            if (idleDays >= 7) "Your points, level and World are exactly where you left them. Check in one habit, even a short one, and you are back."
            else "Your points and World are safe. Check in any one habit today and you are back on the trail.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Shown while no reminder can reach the user (no notification permission and no overlay permission). */
@Composable
private fun ReminderPermissionCard(onTurnOn: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .background(colors.secondaryContainer, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Reminders are off", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Allow notifications so Habit Quest can nudge you when a habit is due.", style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = onTurnOn) { Text("Turn on") }
    }
}

/** One line that says what the next reward is, so there is always a reason to come back. */
@Composable
private fun NextGoalCard(goal: NextGoal) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
            .background(colors.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(goal.emoji, style = MaterialTheme.typography.titleMedium)
        Text(goal.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Shown while an easy week is on: nothing is missed and nothing is lost. */
@Composable
private fun EasyWeekCard(until: java.time.LocalDate, onResume: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .background(colors.primaryContainer, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Easy week 🌿", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Resting until ${until.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))}. Streaks and points are safe. Check in anything you like.",
                style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(onClick = onResume) { Text("Resume") }
    }
}

/** Three short steps for a new user, shown on Today one at a time. Every step can be skipped. */
@Composable
private fun CoachCard(step: CoachStep, anyDone: Boolean, onCoach: (CoachStep?) -> Unit, onWorld: () -> Unit) {
    // Checking in moves the first step on by itself.
    androidx.compose.runtime.LaunchedEffect(step, anyDone) {
        val next = nextCoachStep(step, anyDone)
        if (next != step) onCoach(next)
    }
    val colors = MaterialTheme.colorScheme
    val (title, text) = when (step) {
        CoachStep.CHECK_IN -> "Your first win 🌱" to "Tap Check in next to a habit when you have done it. That is all it takes."
        CoachStep.FIRST_WIN -> "That is your first win!" to "You earned points and coins, and your egg grew. The Next reward line shows what is coming next."
        CoachStep.WORLD -> "Your check-ins become steps" to "Open World to walk the trail with your partner. Every habit you finish moves you along."
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .background(colors.primaryContainer, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                CoachStep.CHECK_IN -> TextButton(onClick = { onCoach(null) }) { Text("Skip the tour") }
                CoachStep.FIRST_WIN -> Button(onClick = { onCoach(CoachStep.WORLD) }) { Text("Got it") }
                CoachStep.WORLD -> {
                    Button(onClick = onWorld) { Text("Take a look") }
                    TextButton(onClick = { onCoach(null) }) { Text("Later") }
                }
            }
        }
    }
}

/** A calendar event in the Tasks list. It scores nothing until the user taps Done, which turns it into a completed task. */
@Composable
private fun EventRow(e: com.ayushpant.habitquest.calendar.CalendarEvent, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val time = if (e.allDay) "All day" else timeOfMillis(e.begin).format(HHMM)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Mark ${e.title} done", onClick = onDone)
            .heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("\uD83D\uDCC5 $time · Calendar", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text("Done", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

package com.ayushpant.habitquest.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import com.ayushpant.habitquest.data.CampaignSave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.ayushpant.habitquest.data.JournalLog
import com.ayushpant.habitquest.data.JournalEntry
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.balance.suggestDimensions
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.promise.PromiseScreen
import com.ayushpant.habitquest.reminders.PromiseContext
import com.ayushpant.habitquest.data.CreatureLine
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.data.HabitRepository
import com.ayushpant.habitquest.data.OwnedCreature
import com.ayushpant.habitquest.data.Task
import com.ayushpant.habitquest.scoring.EVERY_DAY_MASK
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import androidx.lifecycle.viewModelScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private class StepClock(var now: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone() = zone
    override fun withZone(zone: ZoneId) = StepClock(now, zone)
    override fun instant() = now
}

/**
 * Renders the Summary screen with sample data to PNG files in app/build/render, to check how it looks
 * without a phone. Robolectric draws real pixels in NATIVE graphics mode.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h2300dp-xhdpi")
class SummaryRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun challengeCountsDistinctDaysAndSurvivesReopening() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = LocalDate.of(2026, 12, 18)
        val clock = StepClock(start.atTime(9, 0).atZone(zone).toInstant(), zone)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        val ids = runBlocking {
            listOf("Read", "Walk").map { name ->
                repo.saveHabit(Habit(name = name, windowStart = LocalTime.of(7, 0), windowEnd = LocalTime.of(10, 0),
                    basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = start))
            }
        }
        val mounted = mutableStateOf(true)
        compose.setContent { HabitQuestTheme { if (mounted.value) InsightsIntro(repo) {} } }
        fun waitForLine(line: String) = compose.waitUntil(5_000) {
            compose.onAllNodesWithText(line, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("2 days").performClick()
        waitForLine("0 of 2 days")
        runBlocking { ids.forEach { repo.tickHabit(it) } }
        waitForLine("1 of 2 days")
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        clock.now = start.plusDays(2).atTime(9, 0).atZone(zone).toInstant()
        runBlocking { repo.tickHabit(ids.first()) }
        compose.runOnIdle { mounted.value = true }
        waitForLine("Challenge complete")
        waitForLine("2 of 2 days")
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        db.close()
    }

    @Test
    fun render() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = LocalDate.of(2026, 10, 26)
        val clock = StepClock(start.atTime(6, 0).atZone(zone).toInstant(), zone)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        fun at(d: LocalDate, h: Int) { clock.now = d.atTime(h, 0).atZone(zone).toInstant() }
        runBlocking {
            val names = listOf("Meditate", "Gym", "Read")
            val ids = names.map {
                repo.saveHabit(Habit(name = it, windowStart = LocalTime.of(7, 0), windowEnd = LocalTime.of(8, 0), basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = start, mbsMask = maskOf(suggestDimensions(it))))
            }
            val t1 = repo.saveTask(Task(name = "Passport", dueDate = start.plusDays(9), basePoints = 10, createdDate = start))
            val t2 = repo.saveTask(Task(name = "Bank", dueDate = start.plusDays(8), basePoints = 10, createdDate = start))
            repo.saveTask(Task(name = "Taxes", dueDate = start.plusDays(9), basePoints = 10, createdDate = start))
            for (d in 0L..10L) {
                val day = start.plusDays(d)
                at(day, 7)
                if (d % 4 != 3L) repo.tickHabit(ids[0])
                if (d % 2 == 0L) repo.tickHabit(ids[1])
                if (d != 5L) repo.tickHabit(ids[2])
                if (d == 7L) repo.completeTask(t1)
                if (d == 10L) repo.completeTask(t2)
            }
        }
        val out = File(System.getProperty("renderDir") ?: "build/render").apply { mkdirs() }
        val today = mutableStateOf(false)
        val summaryVm = SummaryViewModel(repo)
        val todayVm = TodayViewModel(repo)
        compose.setContent {
            HabitQuestTheme {
                if (today.value) TodayScreen(todayVm, onAdd = {}, onEditHabit = {}, onEditTask = {}) else SummaryScreen(summaryVm)
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        save(out, "summary-week.png")
        compose.onNodeWithText("Habit rings").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        save(out, "summary-week-habit-rings.png")
        compose.onNodeWithText("Month").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        save(out, "summary-month.png")
        today.value = true
        compose.mainClock.advanceTimeBy(2_000)
        save(out, "today.png")
        // The Today view model runs the day-close task in the background: stop it before closing the database.
        todayVm.viewModelScope.cancel()
        runBlocking { delay(300) }
        db.close()
    }

    @Test
    fun journalGridEditsCheckInsAndReflections() {
        val day = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.of("Asia/Kolkata")
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(day.atTime(12, 0).atZone(zone).toInstant(), zone))
        val habitId = runBlocking {
            repo.saveHabit(Habit(name = "Read", windowStart = LocalTime.of(8, 0), windowEnd = LocalTime.of(20, 0),
                basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = day))
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val log = JournalLog(db.journal(), repo, scope)
        val mounted = mutableStateOf(true)
        compose.setContent { HabitQuestTheme {
            if (mounted.value) JournalScreen(repo, log, {}, {})
        } }
        fun awaitCell(state: String) = compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Read, $day, $state") and isEnabled()).fetchSemanticsNodes().size == 1
        }
        awaitCell("not done")
        compose.onNodeWithContentDescription("Read, $day, not done").performClick()
        awaitCell("done")
        assertEquals(1, runBlocking { db.sessions().getConfirmed(habitId, day).size })
        val original = runBlocking { db.sessions().getConfirmed(habitId, day) }
        compose.onNodeWithContentDescription("Read, $day, done").performClick()
        awaitCell("not done")
        compose.onNodeWithContentDescription("Read, $day, not done").performClick()
        awaitCell("done")
        assertEquals(original, runBlocking { db.sessions().getConfirmed(habitId, day) })
        compose.onNodeWithContentDescription("Read, $day, done").performClick()
        awaitCell("not done")
        compose.onNodeWithContentDescription("4 of 5, Good").performClick()
        val note = compose.onNodeWithContentDescription("Note for $day")
        note.performTextReplacement("Finished a chapter")
        compose.runOnIdle { mounted.value = false }
        fun entry(date: LocalDate) = runBlocking { db.journal().observeAll().first() }.find { it.day == date }
        compose.waitUntil(5_000) { entry(day) == JournalEntry(day, 4, "Finished a chapter") }
        compose.runOnIdle { mounted.value = true }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Finished a chapter").fetchSemanticsNodes().isNotEmpty() }
        val previousNote = compose.onNodeWithContentDescription("Note for ${day.minusDays(1)}")
        previousNote.performClick()
        previousNote.assertIsFocused()
        previousNote.performTextReplacement("An evening walk")
        compose.waitUntil(5_000) { entry(day.minusDays(1))?.note == "An evening walk" }
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            day.minusDays(1) !in log.state.value.pendingWrites
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("✓ Saved").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("✓ Saved").assertIsDisplayed()
        assertEquals(JournalEntry(day, 4, "Finished a chapter"), entry(day))
        previousNote.performTextReplacement("")
        compose.waitUntil(5_000) { entry(day.minusDays(1)) == null }
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        scope.cancel()
        db.close()
    }

    @Test
    fun openingJournalUsesTheCurrentLocalDateAfterBrowsingAndAcrossMidnight() {
        val lastDay = LocalDate.of(2026, 12, 31)
        val zone = ZoneId.of("Asia/Kolkata")
        val clock = StepClock(lastDay.atTime(23, 58).atZone(zone).toInstant(), zone)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val log = JournalLog(db.journal(), repo, scope)
        val visit = mutableStateOf(0)
        val write = mutableStateOf(false)
        val mounted = mutableStateOf(true)
        compose.setContent { HabitQuestTheme {
            if (mounted.value) JournalScreen(repo, log, {}, {}, visit = visit.value,
                openToday = write.value, onTodayOpened = { write.value = false })
        } }
        val format = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
            .withLocale(context.resources.configuration.locales[0])
        fun waitForDay(day: LocalDate) {
            compose.waitUntil(5_000) {
                compose.onAllNodesWithContentDescription("Note for $day").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText(day.format(format)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Note for $day").assertIsDisplayed()
        }
        waitForDay(lastDay)
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("November").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { visit.value++ }
        waitForDay(lastDay)
        compose.onNodeWithText("30").performClick()
        compose.onNodeWithContentDescription("Note for ${lastDay.minusDays(1)}").assertIsFocused()
        compose.runOnIdle {
            clock.now = lastDay.plusDays(1).atStartOfDay(zone).toInstant()
            write.value = true
            visit.value++
        }
        waitForDay(lastDay.plusDays(1))
        compose.onNodeWithContentDescription("Note for ${lastDay.plusDays(1)}").assertIsFocused()
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        scope.cancel()
        db.close()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun compactJournalKeepsTheWritingLineBesideScrollableHabits() {
        val day = LocalDate.of(2026, 12, 31)
        val zone = ZoneId.of("Asia/Kolkata")
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(day.atTime(12, 0).atZone(zone).toInstant(), zone))
        val ids = runBlocking {
            (1..12).map { index ->
                repo.saveHabit(Habit(name = "Habit $index", windowStart = LocalTime.of(index, 0),
                    windowEnd = LocalTime.of(22, 0), basePoints = 10, creatureLine = CreatureLine.CALM,
                    daysMask = EVERY_DAY_MASK, createdDate = day.minusMonths(1)))
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val log = JournalLog(db.journal(), repo, scope)
        val mounted = mutableStateOf(true)
        compose.setContent { HabitQuestTheme {
            if (mounted.value) JournalScreen(repo, log, {}, {})
        } }
        val note = "Note for $day"
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(note).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(note).assertIsDisplayed()
        repeat(5) {
            compose.onNodeWithContentDescription("Habit columns", useUnmergedTree = true).performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
        compose.onNodeWithContentDescription("Habit 12, $day, not done").assertIsDisplayed()
        compose.onNodeWithContentDescription(note).assertIsDisplayed()
        compose.onNodeWithContentDescription("4 of 5, Good").assertIsDisplayed()
        compose.onNodeWithContentDescription("Habit 12, $day, not done").assertIsEnabled().performClick()
        compose.runOnIdle { mounted.value = false }
        compose.waitUntil(5_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            log.pendingChecks.value.isEmpty()
        }
        assertEquals(1, runBlocking { db.sessions().getConfirmed(ids.last(), day).size })
        scope.cancel()
        compose.waitForIdle()
        db.close()
    }

    @Test
    fun quickTaskAddsCompletesAndReopensFromToday() {
        val day = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.of("Asia/Kolkata")
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(day.atTime(12, 0).atZone(zone).toInstant(), zone))
        val vm = TodayViewModel(repo)
        val mounted = mutableStateOf(true)
        var editedId: Long? = null
        compose.setContent { HabitQuestTheme {
            if (mounted.value) TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = { editedId = it })
        } }
        fun awaitAction(label: String) = compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
        }
        val label = "Add a task for today"
        awaitAction(label)
        val input = compose.onNodeWithContentDescription(label)
        input.performClick()
        input.performTextReplacement("  Pack lunch  ")
        input.performImeAction()
        fun tasks() = runBlocking { db.tasks().observeForDay(day).first() }
        input.assertIsFocused()
        input.performTextReplacement("Walk outside")
        compose.onNodeWithContentDescription("Save task").performClick()
        compose.waitUntil(5_000) { tasks().size == 2 }
        val task = tasks().first()
        assertEquals(listOf("Pack lunch", "Walk outside"), tasks().map { it.name })
        assertEquals(day, task.dueDate)
        assertEquals(null, task.dueTime)
        val row = compose.onNodeWithText("Pack lunch")
        row.performClick()
        compose.waitUntil(5_000) { tasks().first { it.id == task.id }.doneDay == day }
        row.performClick()
        compose.waitUntil(5_000) { tasks().first { it.id == task.id }.doneDay == null }
        row.performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(task.id, editedId)
        assertEquals(null, tasks().first { it.id == task.id }.doneDay)
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        vm.viewModelScope.cancel()
        db.close()
    }

    @Test
    fun dailyHabitRowsLogInPlaceAndKeepOptionsSeparate() {
        val date = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.of("Asia/Kolkata")
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(date.atTime(10, 0).atZone(zone).toInstant(), zone))
        val vm = TodayViewModel(repo)
        val mounted = mutableStateOf(true)
        var edited: Long? = null
        compose.setContent { HabitQuestTheme {
            if (mounted.value) TodayScreen(vm, onAdd = {}, onEditHabit = { edited = it }, onEditTask = {})
        } }
        fun awaitText(label: String) = compose.waitUntil(5_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        awaitText("Add your first habit")
        val ids = runBlocking {
            listOf("Read", "Walk").mapIndexed { i, name ->
                repo.saveHabit(Habit(name = name, windowStart = LocalTime.of(8 + i, 0), windowEnd = LocalTime.of(20, 0),
                    basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = date))
            }
        }
        awaitText("Walk")
        compose.onNodeWithContentDescription("Options for Read").performClick()
        compose.onNodeWithText("Edit habit").performClick()
        assertEquals(ids.first(), edited)
        assertEquals(0, runBlocking { db.sessions().getConfirmed(ids.first(), date).size })
        compose.onNodeWithText("Read").performClick()
        awaitText("1 of 2")
        awaitText("Undo")
        compose.onNodeWithText("Undo").performClick()
        awaitText("0 of 2")
        assertEquals(0, runBlocking { db.sessions().getConfirmed(ids.first(), date).size })
        compose.onNodeWithText("Read").performClick()
        awaitText("1 of 2")
        val readRow = compose.onNodeWithText("Read")
        val walkRow = compose.onNodeWithText("Walk")
        org.junit.Assert.assertTrue(readRow.fetchSemanticsNode().boundsInRoot.top < walkRow.fetchSemanticsNode().boundsInRoot.top)
        compose.runOnIdle { vm.tick(ids.first()) }
        walkRow.performClick()
        awaitText("Habits complete")
        assertEquals(1, runBlocking { db.sessions().getConfirmed(ids.first(), date).size })
        assertEquals(1, runBlocking { db.sessions().getConfirmed(ids.last(), date).size })
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        vm.viewModelScope.cancel()
        db.close()
    }

    @Test
    fun companionMoodFollowsTodaysPlanAndSelectedPartner() {
        val day = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.systemDefault()
        val clock = StepClock(day.atTime(8, 0).atZone(zone).toInstant(), zone)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        fun selectPartner(id: String) = runBlocking {
            db.campaign().put(CampaignSave(revision = id, payload = """{"db":{"companion":"$id"}}"""))
        }
        selectPartner("cindle")
        val vm = TodayViewModel(repo)
        try {
            compose.setContent { HabitQuestTheme {
                TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign())
            } }
            fun expect(name: String, mood: String) = compose.waitUntil(5_000) {
                compose.onAllNodes(hasText(name) and hasText(mood)).fetchSemanticsNodes().size == 1 &&
                    compose.onAllNodesWithTag("partner-portrait", useUnmergedTree = true).fetchSemanticsNodes().size == 1
            }
            expect("Cindle", "Steady")
            val ids = runBlocking {
                listOf("Walk", "Read", "Stretch").map { name -> repo.saveHabit(Habit(name = name,
                    windowStart = LocalTime.of(8, 0), windowEnd = LocalTime.of(9, 0), basePoints = 10,
                    creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = day.minusDays(1))) }
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("0 of 3").fetchSemanticsNodes().isNotEmpty() }
            expect("Cindle", "Steady")
            clock.now = day.atTime(9, 1).atZone(zone).toInstant()
            compose.runOnIdle { vm.refresh() }
            expect("Cindle", "Quiet")
            runBlocking { ids.forEach { repo.skipToday(it, promised = false) } }
            expect("Cindle", "Steady")
            runBlocking { ids.forEach { repo.undoSkip(it, day) } }
            expect("Cindle", "Quiet")
            compose.onNode(hasText("Walk") and hasText("Check in")).performClick()
            expect("Cindle", "Steady")
            selectPartner("shellby")
            expect("Shellby", "Steady")
            compose.onNode(hasText("Read") and hasText("Check in")).performClick()
            expect("Shellby", "Happy")
            selectPartner("breezlet")
            expect("Breezlet", "Happy")
            assertEquals(1, runBlocking { db.sessions().getConfirmed(ids[0], day).size })
            assertEquals(1, runBlocking { db.sessions().getConfirmed(ids[1], day).size })
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { delay(150) }
            db.close()
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-xhdpi")
    fun sixHabitsOnToday() {
        // A user with reminders on does not see the "Reminders are off" card.
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val day = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.systemDefault()
        val clock = StepClock(day.atTime(7, 0).atZone(zone).toInstant(), zone)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        runBlocking {
            val schedule = listOf("Meditate" to 7, "Drink water" to 8, "Walk" to 12,
                "Gym" to 18, "Read" to 20, "Journal" to 21)
            schedule.forEachIndexed { i, (name, hour) ->
                val id = repo.saveHabit(Habit(name = name, windowStart = LocalTime.of(hour, 0),
                    windowEnd = LocalTime.of(hour + 1, 0), basePoints = 10, creatureLine = CreatureLine.CALM,
                    daysMask = EVERY_DAY_MASK, createdDate = day.minusDays(7)))
                if (i < 3) {
                    clock.now = day.atTime(hour, 10).atZone(zone).toInstant()
                    repo.tickHabit(id)
                }
            }
            clock.now = day.atTime(18, 15).atZone(zone).toInstant()
            db.campaign().put(CampaignSave(revision = "preview", payload = """{"db":{"companion":"cindle"}}"""))
        }
        val vm = TodayViewModel(repo)
        var requestedTab: String? = null
        try {
            compose.setContent { HabitQuestTheme {
                Scaffold(Modifier.fillMaxSize().testTag("today-phone"), bottomBar = { PaperNavigation("today") { requestedTab = it } }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign())
                    }
                }
            } }
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Gym").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("partner-portrait", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            val gym = compose.onNode(hasText("Gym") and hasText("Check in") and hasText("Open now", substring = true))
            gym.assertIsDisplayed()
            compose.onNodeWithText("Write in Journal").assertDoesNotExist()
            val out = File("build/render").apply { mkdirs() }
            val image = compose.onNodeWithTag("today-phone").captureToImage().asAndroidBitmap()
            File(out, "today-six-habits.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            gym.performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("4 of 6").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("Read") and hasText("Check in") and hasText("Up next", substring = true)).assertIsDisplayed()
            // A user can name a habit "Journal". Its row still logs it and the tab still navigates.
            compose.onNode(hasText("Journal") and hasText("21:00–22:00", substring = true)).performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("5 of 6").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(null, requestedTab)
            compose.onNode(hasText("Journal") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
            assertEquals("journal", requestedTab)
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { delay(150) }
            db.close()
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-xhdpi")
    fun paperJournalAndTodayPreview() {
        val first = LocalDate.of(2026, 12, 1)
        val zone = ZoneId.of("Asia/Kolkata")
        val clock = StepClock(first.atTime(9, 0).atZone(zone).toInstant(), zone)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, clock)
        runBlocking {
            val ids = listOf("Meditate", "Drink water", "Gym", "Read 20 pages", "Journal").mapIndexed { i, name ->
                val days = if (i in listOf(0, 3)) EVERY_DAY_MASK else EVERY_DAY_MASK xor (1 shl 3)
                repo.saveHabit(Habit(name = name, windowStart = LocalTime.of(7 + i, 0),
                    windowEnd = LocalTime.of(20, 0), basePoints = 10, creatureLine = CreatureLine.CALM,
                    daysMask = days, createdDate = first))
            }
            val marks = listOf("0134", "01234", "0134", "0124", "0134", "0134", "01", "013", "01234", "0")
            val notes = listOf("Cooked something new", "Helped a neighbour", "", "", "Laughed at dinner",
                "Tidy desk, calm mind", "Rain while reading", "", "")
            marks.forEachIndexed { i, row ->
                val date = first.plusDays(i.toLong())
                clock.now = date.atTime(9, 0).atZone(zone).toInstant()
                row.forEach { repo.tickHabit(ids[it.digitToInt()]) }
                if (i < notes.size && i != 2) {
                    db.journal().save(JournalEntry(date, listOf(4, 5, 3, 4, 4, 4, 3, 3, 5)[i], notes[i]))
                }
            }
            repo.saveTask(Task(name = "Water the plants", dueDate = repo.today(), createdDate = repo.today(), basePoints = 10))
            db.campaign().put(CampaignSave(revision = "preview", payload = """{"db":{"companion":"cindle"}}"""))
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val log = JournalLog(db.journal(), repo, scope)
        val screen = mutableStateOf("journal")
        var destination = ""
        var paperBackground = androidx.compose.ui.graphics.Color.Transparent
        val todayVm = TodayViewModel(repo)
        compose.setContent {
            HabitQuestTheme {
                paperBackground = androidx.compose.material3.MaterialTheme.colorScheme.background
                Scaffold(Modifier.fillMaxSize().testTag("paper-screen"), bottomBar = {
                    PaperNavigation(screen.value) { screen.value = it }
                }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                        if (screen.value == "journal") JournalScreen(repo, log, {}, {})
                        else TodayScreen(todayVm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign(),
                            onWorld = { destination = "world" }, onCollection = { destination = "companions" })
                    }
                }
            }
        }
        val out = File("build/render").apply { mkdirs() }
        fun shot(name: String) {
            val image = compose.onNodeWithTag("paper-screen").captureToImage().asAndroidBitmap()
            File(out, name).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.waitUntil(8_000) { compose.onAllNodesWithContentDescription("Note for ${repo.today()}").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF5F4ED), paperBackground)
        shot("paper-journal.png")
        compose.onNode(hasText("Today") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithTag("partner-portrait", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        shot("paper-today.png")
        compose.onNodeWithText("Stone Crest").performClick()
        assertEquals("world", destination)
        compose.onNodeWithText("Cindle").performClick()
        assertEquals("companions", destination)
        compose.onNodeWithText("Read 20 pages").performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithText("Habits complete").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        shot("paper-today-complete.png")
        scope.cancel()
        todayVm.viewModelScope.cancel()
        runBlocking { delay(150) }
        db.close()
    }

    @Test
    fun renderSettings() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db)
        val reminders = com.ayushpant.habitquest.reminders.ReminderRepository(db, repo)
        compose.setContent { HabitQuestTheme { SettingsScreen(reminders) } }
        compose.mainClock.advanceTimeBy(1_000)
        save(File("build/render").apply { mkdirs() }, "settings.png")
        db.close()
    }

    @Test
    fun renderCollection() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db)
        runBlocking {
            repo.closePendingDays() // makes the first egg
            val day = LocalDate.of(2026, 11, 10)
            val creatures = com.ayushpant.habitquest.rewards.Themes.CREATURES.creatures
            listOf(0, 4, 8).forEachIndexed { i, c ->
                db.creatures().insert(OwnedCreature(themeId = com.ayushpant.habitquest.rewards.Themes.DEFAULT_ID, creatureId = creatures[c].id, hatchDay = day, companion = i == 0))
            }
        }
        compose.setContent { HabitQuestTheme { CollectionScreen(repo, onBack = {}) } }
        compose.mainClock.advanceTimeBy(1_000)
        save(File("build/render").apply { mkdirs() }, "collection.png")
        db.close()
    }

    @Test
    fun renderRewards() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db)
        val out = File("build/render").apply { mkdirs() }
        compose.setContent { HabitQuestTheme { RewardsScreen(repo, onBack = {}) } }
        compose.mainClock.advanceTimeBy(1_000)
        save(out, "rewards-empty.png") // the three ideas
        runBlocking {
            val t = repo.saveTask(Task(name = "Passport", dueDate = repo.today(), basePoints = 10, createdDate = repo.today()))
            repo.completeTask(t) // 12 coins
            repo.saveReward(com.ayushpant.habitquest.data.PersonalReward(name = "Sticker", cost = 10))
            repo.saveReward(com.ayushpant.habitquest.data.PersonalReward(name = "A coffee outside", cost = 150))
            repo.redeemReward(db.rewards().getActive().first().id)
        }
        compose.mainClock.advanceTimeBy(1_000) // the screen follows the database
        save(out, "rewards.png") // one to redeem, one with "more needed", and the redeemed list
        db.close()
    }

    @Test
    fun renderSpar() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db)
        runBlocking {
            val habit = repo.saveHabit(Habit(name = "Meditate", windowStart = LocalTime.of(0, 0), windowEnd = LocalTime.of(23, 59), basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = repo.today()))
            repo.tickHabit(habit) // one ticket
            val creatures = com.ayushpant.habitquest.rewards.Themes.CREATURES.creatures
            listOf(0, 7).forEachIndexed { i, c ->
                db.creatures().insert(OwnedCreature(themeId = com.ayushpant.habitquest.rewards.Themes.DEFAULT_ID, creatureId = creatures[c].id, hatchDay = repo.today(), companion = i == 0))
            }
        }
        val out = File("build/render").apply { mkdirs() }
        compose.setContent { HabitQuestTheme { SparScreen(repo, onBack = {}) } }
        compose.mainClock.advanceTimeBy(1_000)
        save(out, "spar-pick.png")
        compose.onNodeWithText("Start a spar (uses 1 ticket)").performClick()
        // Starting writes the spar in the background; wait for the battle before the picture.
        runCatching { compose.waitUntil(5_000) { compose.onAllNodesWithText("HP:", substring = true).fetchSemanticsNodes().isNotEmpty() } }
        compose.mainClock.advanceTimeBy(1_000)
        save(out, "spar-battle.png")
        db.close()
    }

    @Test
    fun renderEditor() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        compose.setContent { HabitQuestTheme { EditorScreen(HabitRepository(db), ItemKind.HABIT, 0L, onDone = {}) } }
        compose.mainClock.advanceTimeBy(1_000)
        save(File("build/render").apply { mkdirs() }, "editor-new.png")
        db.close()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun newUserPicksHabitsAndIsWalkedThroughTheFirstWin() {
        val date = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.systemDefault()
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(date.atTime(9, 15).atZone(zone).toInstant(), zone))
        val vm = TodayViewModel(repo)
        val screen = mutableStateOf("start")
        val coach = mutableStateOf<CoachStep?>(CoachStep.CHECK_IN)
        var worldOpened = false
        val out = File("build/render").apply { mkdirs() }
        fun await(label: String) = compose.waitUntil(8_000) {
            compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        try {
            compose.setContent { HabitQuestTheme {
                when (screen.value) {
                    "start" -> FirstHabitScreen(
                        onStart = { names -> runBlocking { names.forEach { repo.saveHabit(startingHabit(it, date)) } }; screen.value = "today" },
                        onCustom = { screen.value = "custom" }, onSkip = { screen.value = "today" })
                    else -> Scaffold(bottomBar = { PaperNavigation("today") {} }) { pad ->
                        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                            TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign(),
                                coach = coach.value, onCoach = { coach.value = it }, onCoachWorld = { worldOpened = true; coach.value = null })
                        }
                    }
                }
            } }
            compose.waitUntil(8_000) { compose.onAllNodesWithTag("welcome-partners").fetchSemanticsNodes().isNotEmpty() }
            save(out, "quick-start.png")
            // Nothing is saved before Start, and Start needs a pick.
            assertEquals(0, runBlocking { repo.observeToday(date).first().habits.size })
            compose.onNodeWithText("Pick a habit to start").assertIsDisplayed()
            compose.onNodeWithText("Read").performClick()
            compose.onNodeWithText("Gym").performClick()
            compose.onNodeWithText("Start with 2 habits").performClick()
            await("Your first win")
            // No notification permission yet: the reminder card must wait until the first win has been seen.
            compose.onNodeWithText("Reminders are off").assertDoesNotExist()
            save(out, "first-today.png")
            val habits = runBlocking { repo.observeToday(date).first().habits.map { it.habit } }
            assertEquals(setOf("Read", "Gym"), habits.map { it.name }.toSet())
            // Anytime, so a late check-in still pays in full.
            assertEquals(true, habits.all { com.ayushpant.habitquest.scoring.isAnytime(it.windowStart, it.windowEnd) })
            // The first check-in moves the coach on by itself.
            compose.onAllNodesWithText("Check in").onFirst().performClick()
            await("That is your first win")
            assertEquals(CoachStep.FIRST_WIN, coach.value)
            save(out, "first-win.png")
            compose.onNodeWithText("Got it").performClick()
            await("Your check-ins become steps")
            // After the first win the reminder card may appear.
            await("Reminders are off")
            compose.onNodeWithText("Take a look").performClick()
            assertEquals(true, worldOpened)
            compose.onNodeWithText("Your check-ins become steps").assertDoesNotExist()
        } finally {
            vm.viewModelScope.cancel()
            db.close()
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    fun smallScreenStartLimitsThePicksAndSupportsCustomHabitsAndSkipping() {
        var started: List<String>? = null
        var custom = false
        var skipped = false
        compose.setContent { HabitQuestTheme {
            FirstHabitScreen(onStart = { started = it }, onCustom = { custom = true }, onSkip = { skipped = true })
        } }
        compose.waitUntil(8_000) { compose.onAllNodesWithTag("welcome-partners").fetchSemanticsNodes().isNotEmpty() }
        for (name in listOf("Gym", "Read", "Meditate", "Sleep 7+ hours")) compose.onNodeWithText(name).performScrollTo().performClick()
        save(File("build/render").apply { mkdirs() }, "quick-start-compact.png")
        compose.onNodeWithText("Start with 3 habits").performScrollTo().performClick()   // a fourth pick is ignored
        assertEquals(listOf("Gym", "Read", "Meditate"), started)
        compose.onNodeWithText("Add my own").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(true, custom)
        compose.onNodeWithText("Skip").performClick()
        assertEquals(true, skipped)
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-xhdpi")
    fun openTasksSitAboveHabitsAndTasksStayBelowWhenNoneAreOpen() {
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val date = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.systemDefault()
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(date.atTime(9, 15).atZone(zone).toInstant(), zone))
        val vm = TodayViewModel(repo)
        try {
            runBlocking {
                repo.saveHabit(startingHabit("Read", date))
                repo.saveTask(com.ayushpant.habitquest.data.Task(name = "Call the bank", dueDate = date.minusDays(1),
                    basePoints = 10, createdDate = date.minusDays(2)))
            }
            compose.setContent { HabitQuestTheme {
                Scaffold(bottomBar = { PaperNavigation("today") {} }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign())
                    }
                }
            } }
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Call the bank").fetchSemanticsNodes().isNotEmpty() }
            val taskTop = compose.onNodeWithText("Call the bank").fetchSemanticsNode().boundsInRoot.top
            val habitTop = compose.onNodeWithText("Read").fetchSemanticsNode().boundsInRoot.top
            assertEquals("an open task should be above the habits", true, taskTop < habitTop)
            save(File("build/render").apply { mkdirs() }, "tasks-first.png")
            compose.onNodeWithText("Complete").performClick()
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Reopen").fetchSemanticsNodes().isNotEmpty() }
            val doneTop = compose.onNodeWithText("Call the bank").fetchSemanticsNode().boundsInRoot.top
            val habitTop2 = compose.onNodeWithText("Read").fetchSemanticsNode().boundsInRoot.top
            assertEquals("with no open task the list goes below the habits", true, doneTop > habitTop2)
        } finally {
            vm.viewModelScope.cancel()
            db.close()
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h960dp-xhdpi")
    fun aCalendarEventInTasksScoresOnlyWhenTheUserTapsDone() {
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val date = LocalDate.of(2026, 12, 18)
        val zone = ZoneId.systemDefault()
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db, Clock.fixed(date.atTime(9, 15).atZone(zone).toInstant(), zone))
        val vm = TodayViewModel(repo)
        val at = { h: Int -> date.atTime(h, 0).atZone(zone).toInstant().toEpochMilli() }
        val events = listOf(
            com.ayushpant.habitquest.calendar.CalendarEvent("Dentist", at(15), at(16), false),
            com.ayushpant.habitquest.calendar.CalendarEvent("Call the bank", at(11), at(12), false), // the same as a task: hidden
        )
        try {
            runBlocking {
                repo.saveHabit(startingHabit("Read", date))
                repo.saveTask(com.ayushpant.habitquest.data.Task(name = "call the bank", dueDate = date, basePoints = 10, createdDate = date))
            }
            compose.setContent { HabitQuestTheme {
                Scaffold(bottomBar = { PaperNavigation("today") {} }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        TodayScreen(vm, onAdd = {}, onEditHabit = {}, onEditTask = {}, campaign = db.campaign(),
                            calendarSource = { _, _ -> events })
                    }
                }
            } }
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Dentist").fetchSemanticsNodes().isNotEmpty() }
            save(File("build/render").apply { mkdirs() }, "calendar-in-tasks.png")
            assertEquals("a calendar event with a task's name is shown once, as the task", 1,
                compose.onAllNodesWithText("Call the bank", ignoreCase = true).fetchSemanticsNodes().size)
            // Nothing is scored before the tap.
            assertEquals(1, runBlocking { repo.observeToday(date).first().tasks.size })
            assertEquals(0, runBlocking { repo.observeToday(date).first().tasks.count { it.isDone } })
            compose.onNodeWithText("Dentist").performClick()
            compose.waitUntil(8_000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                runBlocking { repo.observeToday(date).first().tasks.any { it.task.name == "Dentist" && it.isDone } }
            }
            val dentist = runBlocking { repo.observeToday(date).first().tasks.single { it.task.name == "Dentist" } }
            assertEquals(true, dentist.isDone)
            assertEquals(true, dentist.points > 0)
            compose.waitUntil(8_000) { compose.onAllNodesWithText("Reopen").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("it is now a task, not an event row", 1, compose.onAllNodesWithText("Dentist").fetchSemanticsNodes().size)
        } finally {
            vm.viewModelScope.cancel()
            db.close()
        }
    }

    @Test
    fun renderWelcome() {
        compose.setContent { HabitQuestTheme { WelcomeScreen {} } }
        compose.mainClock.advanceTimeBy(500)
        save(File("build/render").apply { mkdirs() }, "welcome-1.png")
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        save(File("build/render"), "welcome-2.png")
    }

    @Test
    fun renderGuide() {
        compose.setContent { HabitQuestTheme { GuideScreen(onBack = {}, onAction = {}) } }
        compose.onNodeWithText("Points").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        save(File("build/render").apply { mkdirs() }, "guide.png")
    }

    @Test
    fun renderPromise() {
        val out = File("build/render").apply { mkdirs() }
        val ctx = PromiseContext(logId = 1, habitId = 1, habitName = "Meditate", suggestedTime = LocalTime.of(7, 0), priorMisses = 2, oathRequired = true)
        compose.setContent {
            HabitQuestTheme { PromiseScreen(ctx, LocalDate.of(2026, 11, 9), onPromise = { _, _, _ -> }, onBack = {}) }
        }
        compose.mainClock.advanceTimeBy(1_000)
        save(out, "promise.png")
    }

    private fun save(dir: File, name: String) {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

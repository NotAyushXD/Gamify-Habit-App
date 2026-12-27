package com.ayushpant.habitquest.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ayushpant.habitquest.balance.Dimension
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.rewards.Themes
import com.ayushpant.habitquest.scoring.EVERY_DAY_MASK
import com.ayushpant.habitquest.scoring.ScoringConfig
import com.ayushpant.habitquest.ui.celebrationFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** A clock the test can move forward, to simulate days passing. */
private class MutableClock(var now: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone() = zone
    override fun withZone(zone: ZoneId) = MutableClock(now, zone)
    override fun instant() = now
}

/**
 * Drives the real repository and an in-memory Room database through several days.
 * Robolectric runs the Android parts on the Mac, so no phone is needed.
 */
@RunWith(RobolectricTestRunner::class)
class HabitRepositoryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val monday = LocalDate.of(2026, 11, 2)
    private val clock = MutableClock(at(monday, 6, 0), zone)
    private lateinit var db: AppDatabase
    private lateinit var repo: HabitRepository

    private fun at(day: LocalDate, h: Int, m: Int): Instant = day.atTime(h, m).atZone(zone).toInstant()
    private fun setTime(day: LocalDate, h: Int, m: Int) { clock.now = at(day, h, m) }
    private fun today() = runBlocking { repo.observeToday(repo.today()).first() }
    private fun habitToday(id: Long) = today().habits.single { it.habit.id == id }

    private fun newHabit(name: String = "Meditate", daysMask: Int = EVERY_DAY_MASK) = runBlocking {
        repo.saveHabit(
            Habit(
                name = name, windowStart = LocalTime.of(6, 30), windowEnd = LocalTime.of(7, 30),
                basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = daysMask, createdDate = monday,
            )
        )
    }

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = HabitRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `first World visit retains an earned check-in but never restarts a saved adventure`() = runBlocking {
        val store = CampaignStore(db)
        store.migrateLegacy(null)
        val habit = newHabit()
        assertNull(store.firstRewardDay(store.open()))
        setTime(monday, 14, 0)
        repo.tickHabit(habit)
        setTime(monday.plusDays(5), 14, 0)
        repo.tickHabit(habit)
        val fresh = store.open()
        assertEquals(monday, store.firstRewardDay(fresh))
        assertNull(store.firstRewardDay(fresh.copy(payload = "{}")))
        repo.setJournalDone(habit, monday, false)
        assertEquals(monday.plusDays(5), store.firstRewardDay(fresh))
        repo.setJournalDone(habit, monday.plusDays(5), false)
        assertNull(store.firstRewardDay(fresh))
    }

    @Test
    fun `journal history cannot start the game but a one-day catch-up can`() = runBlocking {
        val habit = newHabit()
        setTime(monday.plusDays(5), 14, 0)
        repo.setJournalDone(habit, monday, true)
        assertNull(db.campaign().firstRewardDay())
        repo.setJournalDone(habit, monday.plusDays(4), true)
        assertEquals(monday.plusDays(4), db.campaign().firstRewardDay())
    }

    @Test
    fun `eight days in the window - day 7 and 8 get the 1_2 streak multiplier`() = runBlocking {
        val id = newHabit()
        val points = (0L until 8).map { d ->
            setTime(monday.plusDays(d), 7, 10)
            repo.tickHabit(id)
            habitToday(id).points
        }
        // Manual entry, so evidence is 1.0: 10 × 1.0 × streak × 1.0
        assertEquals(listOf(10, 10, 10, 10, 10, 10, 12, 12), points)
        assertEquals(8, habitToday(id).streakDays)
    }

    @Test
    fun `an anytime habit scores full points late at night and a weekend off keeps its streak`() = runBlocking {
        val id = runBlocking {
            repo.saveHabit(Habit(name = "Sleep", windowStart = com.ayushpant.habitquest.scoring.ANYTIME_START,
                windowEnd = com.ayushpant.habitquest.scoring.ANYTIME_END, basePoints = 10, creatureLine = CreatureLine.CALM,
                daysMask = EVERY_DAY_MASK, createdDate = monday))
        }
        for (d in 0L..4L) { setTime(monday.plusDays(d), 23, 10); repo.tickHabit(id) }   // Mon–Fri, all late evening
        assertEquals(10, habitToday(id).points)   // full points at 23:10, no timing cut
        // Saturday and Sunday off, back on Monday.
        setTime(monday.plusDays(7), 9, 0)
        repo.closePendingDays()
        assertEquals(5, db.streaks().get(id)!!.currentDays)   // two freezes kept it
        repo.tickHabit(id)
        assertEquals(6, habitToday(id).streakDays)
    }

    @Test
    fun `an easy week keeps the streak with no freeze used and no miss`() = runBlocking {
        val id = newHabit()
        try {
            for (d in 0L..2L) { setTime(monday.plusDays(d), 7, 0); repo.tickHabit(id) }   // Mon–Wed done: streak 3
            // Thursday the user starts a 5-day easy week and does nothing until the next Wednesday.
            setTime(monday.plusDays(3), 8, 0)
            com.ayushpant.habitquest.scoring.PauseRules.set(
                com.ayushpant.habitquest.scoring.PauseRules.withPause(emptyList(), monday.plusDays(3), 5))
            setTime(monday.plusDays(8), 7, 0)   // Tuesday after: Thu–Mon paused, Tuesday itself is a normal day
            repo.closePendingDays()
            val streak = db.streaks().get(id)!!
            assertEquals(3, streak.currentDays)       // nothing was missed
            assertEquals(0, streak.freezesUsed)       // and no free miss was spent
            repo.tickHabit(id)
            assertEquals(4, habitToday(id).streakDays)
        } finally {
            com.ayushpant.habitquest.scoring.PauseRules.set(emptyList())
        }
    }

    @Test
    fun `idle days count the days since the last check-in and reset when the user checks in`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        assertEquals(0, today().idleDays)
        setTime(monday.plusDays(4), 9, 0)
        assertEquals(4, today().idleDays)
        repo.tickHabit(id)
        assertEquals(0, today().idleDays)
    }

    @Test
    fun `day close catches up after days with no run - freeze, reset, comeback`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)   // Mon: done, streak 1
        setTime(monday.plusDays(1), 7, 0); repo.tickHabit(id) // Tue: done, streak 2
        // Wed, Thu, Fri missed. The app does not run until Saturday.
        setTime(monday.plusDays(5), 9, 0)
        // Tuesday's tick already closed Monday. Now Tue–Fri close in one go.
        assertEquals(4, repo.closePendingDays())

        val streak = db.streaks().get(id)!!
        assertEquals(0, streak.currentDays)      // Wed freeze (2), Thu reset (0), Fri stays 0
        assertEquals(2, streak.bestDays)
        assertTrue(streak.comebackPending)

        setTime(monday.plusDays(5), 7, 0)
        val beforeReturn = today()
        repo.tickHabit(id)
        val receipt = celebrationFor(beforeReturn, today())!!
        assertEquals("Level 2!", receipt.title)
        assertTrue(receipt.subtitle.contains("Includes 5 comeback points"))
        assertEquals(1, habitToday(id).streakDays) // starts again
        // streak 1 → 1.0; comeback +5
        assertEquals(15, habitToday(id).points)
        assertEquals(5, habitToday(id).done.single().bonusPoints)
    }

    @Test
    fun `returning after a missed window acknowledges the existing bonus only once`() = runBlocking {
        val id = newHabit()
        setTime(monday.plusDays(2), 7, 0)
        repo.closePendingDays()
        val before = today()
        repo.tickHabit(id)
        val after = today()
        val receipt = celebrationFor(before, after)!!
        assertEquals("Welcome back", receipt.title)
        assertTrue(receipt.subtitle.contains("Includes 5 comeback points"))
        assertEquals(15, after.habits.single().points)
        assertNull(celebrationFor(after, today()))
    }

    @Test
    fun `future promise on a rest day becomes an actionable habit when that day arrives`() = runBlocking {
        val id = newHabit(daysMask = 1) // Mondays only
        val tomorrow = monday.plusDays(1)
        val due = tomorrow.atTime(11, 30)
        repo.makePromise(id, due, OathMethod.TAP, null)
        val plan = today()
        assertNull(plan.habits.single().promise)
        assertEquals(due.toLocalTime(), plan.next?.time)
        assertEquals(tomorrow, plan.next?.date)
        setTime(tomorrow, 11, 30)
        val promised = habitToday(id)
        assertFalse(promised.scheduledToday)
        assertTrue(promised.plannedToday)
        repo.tickHabit(id)
        val done = today()
        assertEquals(PromiseStatus.KEPT, done.habits.single().promise?.status)
        assertEquals(monday.plusWeeks(1), done.next?.date)
    }

    @Test
    fun `closing twice does nothing the second time`() = runBlocking {
        newHabit()
        setTime(monday.plusDays(3), 9, 0)
        assertEquals(3, repo.closePendingDays())
        assertEquals(0, repo.closePendingDays())
    }

    @Test
    fun `daily bonus comes when the last habit is done and goes if one is removed`() = runBlocking {
        val a = newHabit("Meditate")
        val b = newHabit("Read")
        setTime(monday, 7, 0)
        repo.tickHabit(a)
        assertEquals(0, today().dailyBonus)
        repo.tickHabit(b)
        assertEquals(10, today().dailyBonus)
        assertEquals(30, today().totalPoints)

        repo.removeSession(habitToday(b).done.single().id)
        assertEquals(0, today().dailyBonus)
        assertEquals(10, today().totalPoints)
    }

    @Test
    fun `unscheduled days are not misses`() = runBlocking {
        val monWedFri = 0b001_0101
        val id = newHabit(daysMask = monWedFri)
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(2), 7, 0); repo.tickHabit(id) // Wed; Tue was not scheduled
        setTime(monday.plusDays(3), 9, 0); repo.closePendingDays()
        val streak = db.streaks().get(id)!!
        assertEquals(2, streak.currentDays)
        assertFalse(streak.comebackPending)
        assertEquals(0, streak.freezesUsed)
    }

    @Test
    fun `a habit not done on its creation day is not a miss`() = runBlocking {
        val id = newHabit()
        setTime(monday.plusDays(1), 9, 0)
        repo.closePendingDays()
        assertFalse(db.streaks().get(id)!!.comebackPending)
    }

    @Test
    fun `changing the time of a tick changes the points`() = runBlocking {
        val id = newHabit()
        setTime(monday, 21, 0)
        repo.tickHabit(id)
        assertEquals(3, habitToday(id).points) // 0.3: not near the window
        repo.editSessionStart(habitToday(id).done.single().id, LocalTime.of(7, 0))
        assertEquals(10, habitToday(id).points)
    }

    @Test
    fun `only the first session of the day scores`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday, 20, 0); repo.tickHabit(id)
        val done = habitToday(id).done
        assertEquals(listOf(10, 0), done.map { it.points })
        assertEquals(10, habitToday(id).points)
    }

    @Test
    fun `a started session is not confirmed until Done, and does not count at day close`() = runBlocking {
        val id = newHabit()
        setTime(monday.plusDays(1), 7, 0)
        repo.startSession(id)
        val h = habitToday(id)
        assertFalse(h.isDone)
        assertEquals(SessionStatus.SUGGESTED, h.inProgress!!.status)

        setTime(monday.plusDays(2), 9, 0)
        repo.closePendingDays()
        assertTrue(db.streaks().get(id)!!.comebackPending) // Tuesday was a miss
    }

    @Test
    fun `start then Done confirms with the start time`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 20); repo.startSession(id)
        setTime(monday, 7, 45); repo.finishSession(habitToday(id).inProgress!!.id)
        val h = habitToday(id)
        assertNull(h.inProgress)
        assertEquals(10, h.points) // started in the window
        assertEquals(LocalTime.of(7, 20), repo.localTimeOf(h.done.single().startTime))
    }

    @Test
    fun `deleted habit keeps its points and leaves today`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        repo.deleteHabit(id)
        assertTrue(today().habits.isEmpty())
        assertEquals(10, db.sessions().getConfirmed(id, monday).single().points)
    }

    // ---- Tasks ------------------------------------------------------------------------------------

    private fun newTask(due: LocalDate, base: Int = 10) = runBlocking {
        repo.saveTask(Task(name = "Renew passport", dueDate = due, basePoints = base, createdDate = monday))
    }
    private fun taskToday(id: Long) = today().tasks.single { it.task.id == id }

    @Test
    fun `task done by the due date gets the on-time bonus`() = runBlocking {
        val id = newTask(due = monday.plusDays(2))
        setTime(monday, 10, 0)
        assertEquals(12, taskToday(id).points) // worth, while open
        repo.completeTask(id)
        assertTrue(taskToday(id).isDone)
        assertEquals(12, taskToday(id).points)
        assertEquals(12, today().totalPoints)
    }

    @Test
    fun `overdue task stays on Today and its worth drops, then it scores for the day it is done`() = runBlocking {
        val id = newTask(due = monday)
        setTime(monday.plusDays(4), 10, 0) // Friday, 4 days late
        val open = taskToday(id)
        assertFalse(open.isDone)
        assertEquals(4L, open.daysLate)
        assertEquals(6, open.points)
        repo.completeTask(id)
        assertEquals(6, taskToday(id).points)
    }

    @Test
    fun `done task leaves Today the next day`() = runBlocking {
        val id = newTask(due = monday)
        setTime(monday, 10, 0); repo.completeTask(id)
        setTime(monday.plusDays(1), 10, 0)
        assertTrue(today().tasks.none { it.task.id == id })
    }

    @Test
    fun `reopening a task removes its points`() = runBlocking {
        val id = newTask(due = monday)
        setTime(monday, 10, 0); repo.completeTask(id)
        repo.reopenTask(id)
        val t = taskToday(id)
        assertFalse(t.isDone)
        assertEquals(0, db.tasks().get(id)!!.points)
        assertEquals(0, today().totalPoints)
    }

    @Test
    fun `tasks do not count toward the daily bonus`() = runBlocking {
        val habit = newHabit()
        newTask(due = monday) // open task due today
        setTime(monday, 7, 0); repo.tickHabit(habit)
        assertEquals(10, today().dailyBonus) // the open task does not block the bonus
    }

    // ---- History edits on closed days (replay) ----------------------------------------------------

    @Test
    fun `overnight focus only confirms its original day once and preserves today`() = runBlocking {
        val id = newHabit()
        val tue = monday.plusDays(1)
        val start = LocalTime.of(23, 58)
        setTime(monday, 23, 58)
        assertFalse(repo.confirmPastFocus(id, monday, start))
        setTime(tue, 0, 4)
        repo.tickHabit(id)
        val todayId = db.sessions().getConfirmed(id, tue).single().id
        assertTrue(db.sessions().getConfirmed(id, monday).isEmpty())
        assertTrue(repo.confirmPastFocus(id, monday, start))
        assertFalse(repo.confirmPastFocus(id, monday, start))
        assertEquals(start, repo.localTimeOf(db.sessions().getConfirmed(id, monday).single().startTime))
        assertEquals(todayId, db.sessions().getConfirmed(id, tue).single().id)
        assertFalse(repo.confirmPastFocus(id, monday.minusDays(1), start))
        assertFalse(repo.confirmPastFocus(id, tue.plusDays(1), start))
    }

    @Test
    fun `adding a missed session in History restores the streak and the points`() = runBlocking {
        val id = newHabit()
        val tue = monday.plusDays(1)
        val wed = monday.plusDays(2)
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(wed, 7, 0); repo.tickHabit(id) // Tuesday missed: freeze, comeback +5 on Wednesday
        assertEquals(15, habitToday(id).points)

        setTime(monday.plusDays(3), 9, 0) // Thursday
        repo.addSession(id, tue, LocalTime.of(7, 0), SessionSource.MANUAL)

        assertEquals(10, db.sessions().getConfirmed(id, tue).single().points)
        assertEquals(10, db.sessions().getConfirmed(id, wed).single().points) // no comeback any more
        val streak = db.streaks().get(id)!!
        assertEquals(3, streak.currentDays)
        assertEquals(0, streak.freezesUsed)
        assertFalse(streak.comebackPending)
    }

    @Test
    fun `replay leaves points before the edited day alone`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(3), 9, 0)
        repo.closePendingDays() // Monday is closed and final now
        db.sessions().setPoints(db.sessions().getConfirmed(id, monday).single().id, 99, 0) // e.g. old config
        repo.addSession(id, monday.plusDays(1), LocalTime.of(7, 0), SessionSource.MANUAL)
        assertEquals(99, db.sessions().getConfirmed(id, monday).single().points)
    }

    @Test
    fun `changing the time of a past session scores it again`() = runBlocking {
        val id = newHabit()
        setTime(monday, 21, 0); repo.tickHabit(id)
        setTime(monday.plusDays(1), 9, 0)
        val session = db.sessions().getConfirmed(id, monday).single()
        assertEquals(3, session.points)
        repo.editSessionStart(session.id, LocalTime.of(7, 0))
        assertEquals(10, db.sessions().getConfirmed(id, monday).single().points)
    }

    @Test
    fun `adding a past session can earn that day's daily bonus`() = runBlocking {
        val a = newHabit("Meditate")
        val b = newHabit("Read")
        setTime(monday, 7, 0); repo.tickHabit(a)
        setTime(monday.plusDays(1), 9, 0)
        assertNull(db.dayBonus().observe(monday).first())
        repo.addSession(b, monday, LocalTime.of(20, 0), SessionSource.MANUAL)
        assertEquals(10, db.dayBonus().observe(monday).first()!!.points)
    }

    @Test
    fun `a session cannot be added before the habit existed or in the future`() = runBlocking {
        val id = newHabit()
        setTime(monday, 9, 0)
        repo.addSession(id, monday.minusDays(1), LocalTime.of(7, 0), SessionSource.MANUAL)
        repo.addSession(id, monday.plusDays(1), LocalTime.of(7, 0), SessionSource.MANUAL)
        assertTrue(db.sessions().getConfirmed(id, monday.minusDays(1)).isEmpty())
        assertTrue(db.sessions().getConfirmed(id, monday.plusDays(1)).isEmpty())
    }

    @Test
    fun `skip shows on Today and is still a miss`() = runBlocking {
        val id = newHabit()
        setTime(monday.plusDays(1), 10, 0)
        repo.skipToday(id, promised = true)
        assertTrue(habitToday(id).skip!!.promised)
        setTime(monday.plusDays(2), 9, 0)
        repo.closePendingDays()
        assertTrue(db.streaks().get(id)!!.comebackPending)
    }

    @Test
    fun `old streaks are walked once with the new reset rule`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(1), 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(5), 9, 0); repo.closePendingDays() // streak now 0 under the new rule
        // Pretend the phone still has an old-rule streak and the rules flag is old.
        db.streaks().upsert(db.streaks().get(id)!!.copy(currentDays = 1))
        db.appState().put(AppState("streak_rules_version", "1"))
        repo.closePendingDays()
        assertEquals(0, db.streaks().get(id)!!.currentDays)
    }

    // ---- Mind / Body / Soul ------------------------------------------------------------------------

    @Test
    fun `old habits get dimensions from their name once, and the creature follows`() = runBlocking {
        val id = newHabit("Gym")
        db.habits().update(db.habits().get(id)!!.copy(mbsMask = 0)) // as on a phone before v4
        db.appState().delete("mbs_backfill")
        repo.closePendingDays()
        val h = db.habits().get(id)!!
        assertEquals(maskOf(setOf(Dimension.BODY, Dimension.MIND)), h.mbsMask)
        assertEquals(CreatureLine.STRONG, h.creatureLine)
    }

    @Test
    fun `points are fixed at 10 whatever the habit says`() = runBlocking {
        val id = repo.saveHabit(
            Habit(name = "Read", windowStart = LocalTime.of(6, 30), windowEnd = LocalTime.of(7, 30), basePoints = 20,
                creatureLine = CreatureLine.WISE, daysMask = EVERY_DAY_MASK, createdDate = monday)
        )
        setTime(monday, 7, 0); repo.tickHabit(id)
        assertEquals(10, habitToday(id).points)
    }

    @Test
    fun `today's meters - meditation feeds mind and soul, gym not done yet`() = runBlocking {
        val meditate = repo.saveHabit(
            Habit(name = "Meditate", windowStart = LocalTime.of(6, 30), windowEnd = LocalTime.of(7, 30), basePoints = 10,
                creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = monday,
                mbsMask = maskOf(setOf(Dimension.MIND, Dimension.SOUL)))
        )
        repo.saveHabit(
            Habit(name = "Gym", windowStart = LocalTime.of(18, 0), windowEnd = LocalTime.of(19, 0), basePoints = 10,
                creatureLine = CreatureLine.STRONG, daysMask = EVERY_DAY_MASK, createdDate = monday,
                mbsMask = maskOf(setOf(Dimension.BODY, Dimension.MIND)))
        )
        setTime(monday, 7, 0); repo.tickHabit(meditate)
        val meters = today().balance.associateBy { it.dimension }
        assertEquals(0.5, meters[Dimension.MIND]!!.rate!!, 1e-9)
        assertEquals(1.0, meters[Dimension.SOUL]!!.rate!!, 1e-9)
        assertEquals(0.0, meters[Dimension.BODY]!!.rate!!, 1e-9)
    }

    // ---- Promises ---------------------------------------------------------------------------------

    @Test
    fun `misses before today decide whether the oath is needed`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(1), 20, 0)
        assertEquals(0, repo.priorConsecutiveMisses(id)) // only today missed so far: a tap is enough
        setTime(monday.plusDays(3), 20, 0)
        assertEquals(2, repo.priorConsecutiveMisses(id)) // Tue and Wed missed too: oath
    }

    @Test
    fun `a kept promise gives the bonus, undoing the session takes it back`() = runBlocking {
        val id = newHabit()
        setTime(monday, 20, 0)
        repo.makePromise(id, monday.plusDays(1).atTime(7, 0), OathMethod.TAP, null)
        assertTrue(db.skips().getForDay(monday).single().promised)

        setTime(monday.plusDays(1), 7, 5); repo.tickHabit(id)
        val today = habitToday(id)
        assertEquals(PromiseStatus.KEPT, today.promise!!.status)
        assertEquals(10 + ScoringConfig.DEFAULT.promiseKeptBonus, today.points)

        repo.removeSession(today.done.single().id)
        assertEquals(PromiseStatus.OPEN, habitToday(id).promise!!.status)
    }

    @Test
    fun `a promise not kept is broken when its day closes, and a late History entry still keeps it`() = runBlocking {
        val id = newHabit()
        val tue = monday.plusDays(1)
        setTime(monday, 20, 0)
        repo.makePromise(id, tue.atTime(7, 0), OathMethod.TYPED, "I promise I will Meditate tomorrow at 07:00")
        setTime(monday.plusDays(2), 9, 0); repo.closePendingDays()
        assertEquals(PromiseStatus.BROKEN, db.promises().getDueOn(tue).single().status)

        repo.addSession(id, tue, LocalTime.of(7, 0), SessionSource.MANUAL)
        assertEquals(PromiseStatus.KEPT, db.promises().getDueOn(tue).single().status)
    }

    @Test
    fun `promising again breaks the earlier open promise`() = runBlocking {
        val id = newHabit()
        setTime(monday, 20, 0)
        repo.makePromise(id, monday.plusDays(1).atTime(7, 0), OathMethod.TAP, null)
        setTime(monday.plusDays(1), 20, 0)
        repo.makePromise(id, monday.plusDays(2).atTime(7, 0), OathMethod.TYPED, "x")
        assertEquals(PromiseStatus.BROKEN, db.promises().getDueOn(monday.plusDays(1)).single().status)
        assertEquals(PromiseStatus.OPEN, db.promises().getDueOn(monday.plusDays(2)).single().status)
        assertNull(habitToday(id).promise) // today's promise is broken, so no banner
    }

    // ---- Motivation ------------------------------------------------------------------------------

    @Test
    fun `celebrations - a normal tick, then the perfect day`() = runBlocking {
        val a = newHabit("Meditate")
        val b = newHabit("Read")
        setTime(monday, 7, 0)
        val start = today()
        repo.tickHabit(a)
        val afterOne = today()
        val first = celebrationFor(start, afterOne)!!
        assertFalse(first.big)
        assertEquals("Meditate logged", first.title)
        // Coins come with points (5a); while the first egg grows its progress is shown too (20 head start + 10 = 30%).
        assertEquals("+10 points · +10 coins · Egg 30%", first.subtitle)

        repo.tickHabit(b)
        val perfect = celebrationFor(afterOne, today())!!
        assertFalse(perfect.big)
        assertEquals("Daily habit bonus", perfect.title)
        assertNull(celebrationFor(today(), today())) // nothing new: nothing to celebrate
    }

    @Test
    fun `lifetime points add habits, bonuses and tasks, and give the level`() = runBlocking {
        val a = newHabit("Meditate")
        val t = repo.saveTask(Task(name = "Call bank", dueDate = monday, basePoints = 10, createdDate = monday))
        setTime(monday, 7, 0)
        repo.tickHabit(a) // 10 + daily bonus 10
        repo.completeTask(t) // 12
        assertEquals(32, today().lifetimePoints)
        assertEquals(1, today().level.number)
    }


    // ---- Coins (Step 5a) --------------------------------------------------------------------------

    @Test
    fun `coins equal points - habits, the daily bonus and tasks`() = runBlocking {
        val a = newHabit("Meditate")
        val t = repo.saveTask(Task(name = "Call bank", dueDate = monday, basePoints = 10, createdDate = monday))
        setTime(monday, 7, 0)
        repo.tickHabit(a) // 10 + daily bonus 10
        repo.completeTask(t) // 12
        assertEquals(32, today().lifetimePoints)
        assertEquals(32, today().coins)
        assertEquals(32, db.coins().balance())
    }

    @Test
    fun `a session that is not confirmed gives no coins`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0)
        repo.startSession(id) // started, not Done
        assertEquals(0, today().coins)
        val app = appHabit()
        repo.suggestDetected("meditofoundation.medito", ms(7, 0), ms(7, 10), evidence = true, source = SessionSource.LIVE)
        assertEquals(0, today().coins) // only suggested
        assertTrue(db.coins().observeRecent(10).first().isEmpty())
        assertNotNull(app)
    }

    @Test
    fun `fewer points after an edit take no coins back, and the same points are never paid twice`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0)
        repo.tickHabit(id) // 10 + the perfect-day bonus 10
        assertEquals(20, today().coins)
        val session = habitToday(id).done.single().id
        setTime(monday, 22, 0) // an edit can not move a session into the future
        repo.editSessionStart(session, LocalTime.of(21, 0)) // 0.3 → 3 points
        assertEquals(3, habitToday(id).points)
        assertEquals(20, today().coins) // kept
        repo.editSessionStart(session, LocalTime.of(7, 0)) // back to 10 points
        assertEquals(20, today().coins) // not paid again
        // A second habit done late: 3 points → 3 coins. Then moved in the window: 10 → +7 more.
        val b = newHabit("Read")
        setTime(monday, 21, 0); repo.tickHabit(b)
        assertEquals(23, today().coins)
        repo.editSessionStart(habitToday(b).done.single().id, LocalTime.of(7, 0))
        assertEquals(30, today().coins)
    }

    @Test
    fun `points from before coins existed give no coins`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        // Simulate an app that scored before coins existed: forget the coins, keep the points.
        db.appState().delete("coins_started")
        db.openHelper.writableDatabase.execSQL("DELETE FROM coin_ledger")
        db.openHelper.writableDatabase.execSQL("DELETE FROM coin_credit")
        setTime(monday.plusDays(1), 7, 0)
        repo.closePendingDays()
        assertEquals(0, today().coins) // old points recorded as paid, no coins
        repo.tickHabit(id) // 10 + bonus 10
        assertEquals(20, today().coins) // new points pay
    }

    // ---- Undo takes coins back (developer decision, Nov 10, 2026) ---------------------------------

    @Test
    fun `reopening a task takes its coins and growth back, ticking again pays again, day close pays nothing twice`() = runBlocking {
        val t = bodyTask()
        setTime(monday, 10, 0); repo.completeTask(t)
        assertEquals(12, today().coins)
        assertEquals(32, openEgg().total) // head start 20 + 12
        repo.reopenTask(t)
        assertEquals(0, today().coins)
        assertEquals(20, openEgg().total)
        repo.completeTask(t)
        assertEquals(12, today().coins)
        assertEquals(32, openEgg().total)
        setTime(monday.plusDays(1), 1, 0)
        repo.closePendingDays()
        repo.closePendingDays()
        assertEquals(12, today().coins)
    }

    @Test
    fun `removing a tick takes back its coins, the day bonus it ended, its growth and its bond`() = runBlocking {
        val id = newHabit()
        setTime(monday, 6, 0); repo.closePendingDays()
        db.creatures().insert(OwnedCreature(themeId = themeId, creatureId = Themes.CREATURES.creatures.first().id, hatchDay = monday, companion = true))
        setTime(monday, 7, 0); repo.tickHabit(id) // 10 + the perfect-day bonus 10
        assertEquals(20, today().coins)
        assertEquals(40, openEgg().total)
        assertEquals(1, today().rewards.companion!!.owned.bond)

        repo.removeSession(habitToday(id).done.single().id)
        assertEquals(0, today().coins)
        assertEquals(20, openEgg().total)
        assertEquals(0, today().rewards.companion!!.owned.bond)
    }

    @Test
    fun `an undo never takes the balance below 0, and ticking again pays back only what was taken`() = runBlocking {
        val t = bodyTask()
        setTime(monday, 10, 0); repo.completeTask(t) // 12
        assertTrue(repo.spendCoins(10, CoinReason.REWARD, "Coffee")) // 2 left
        repo.reopenTask(t)
        assertEquals(0, today().coins)
        repo.completeTask(t)
        assertEquals(2, today().coins)
    }

    @Test
    fun `an undo never takes coins that old points did not give`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0); repo.tickHabit(id)
        // As on a phone updated from before coins: Monday's points are recorded as paid, with no coins.
        db.appState().delete("coins_started")
        db.openHelper.writableDatabase.execSQL("DELETE FROM coin_ledger")
        db.openHelper.writableDatabase.execSQL("DELETE FROM coin_credit")
        setTime(monday.plusDays(1), 7, 0)
        repo.closePendingDays()
        repo.tickHabit(id) // Tuesday: 10 + bonus 10
        assertEquals(20, today().coins)
        repo.removeSession(db.sessions().getConfirmed(id, monday).single().id)
        assertEquals(20, today().coins)
    }

    // ---- Egg, creatures and companion (Step 5b) ---------------------------------------------------

    private val themeId = Themes.DEFAULT_ID
    private fun openEgg() = runBlocking { db.eggs().getOpen(themeId)!! }
    private fun bodyTask(name: String = "Lift") = runBlocking {
        repo.saveTask(Task(name = name, dueDate = monday, basePoints = 10, createdDate = monday, mbsMask = maskOf(setOf(Dimension.BODY))))
    }

    @Test
    fun `the first egg shows at once with its head start, and a session that is not confirmed grows nothing`() = runBlocking {
        val id = newHabit()
        setTime(monday, 7, 0)
        repo.startSession(id) // started, not Done
        val egg = openEgg()
        assertEquals(100, egg.needed)
        assertEquals(20, egg.total)
        assertEquals(0, egg.growthMind + egg.growthBody + egg.growthSoul)
        assertEquals(1, today().rewards.egg!!.number)
    }

    @Test
    fun `every coin earned is 1 growth, shared by the dimensions of its source`() = runBlocking {
        val id = repo.saveHabit(
            Habit(name = "Meditate", windowStart = LocalTime.of(6, 30), windowEnd = LocalTime.of(7, 30), basePoints = 10,
                creatureLine = CreatureLine.CALM, daysMask = EVERY_DAY_MASK, createdDate = monday,
                mbsMask = maskOf(setOf(Dimension.MIND, Dimension.SOUL)))
        )
        setTime(monday, 7, 0); repo.tickHabit(id) // 10 coins + the perfect-day bonus 10
        val egg = openEgg()
        assertEquals(20 + 20, egg.total)
        // The habit: 5 Mind + 5 Soul. The bonus has no dimension: 4 Mind + 3 Body + 3 Soul.
        assertEquals(9, egg.growthMind)
        assertEquals(3, egg.growthBody)
        assertEquals(8, egg.growthSoul)
    }

    @Test
    fun `spending coins never lowers growth, and too few coins spends nothing`() = runBlocking {
        val t = bodyTask()
        setTime(monday, 10, 0); repo.completeTask(t) // 12 coins, 12 growth
        val growth = openEgg().total
        assertTrue(repo.spendCoins(10, CoinReason.REWARD, "Coffee"))
        assertEquals(2, today().coins)
        assertEquals(growth, openEgg().total)
        assertFalse(repo.spendCoins(5, CoinReason.REWARD, "Too dear"))
        assertEquals(2, today().coins)
    }

    @Test
    fun `the first egg hatches into a starter choice, and the next egg starts with its head start`() = runBlocking {
        setTime(monday, 10, 0)
        repeat(7) { repo.completeTask(bodyTask("Lift $it")) } // 7 × 12 = 84 growth; the egg needed 80 more
        assertTrue(db.creatures().getOwned(themeId).isEmpty()) // no creature yet: the user chooses
        assertEquals(listOf("bulbavulpis", "charignis", "squirtgorgon"), today().rewards.starterChoices.map { it.id })
        val egg = openEgg()
        assertEquals(300, egg.needed)
        assertEquals(30 + 4, egg.total) // head start + the 4 growth above the first egg's target
        assertEquals(2, today().rewards.egg!!.number)
        assertEquals(84, today().coins) // a hatch takes no coins

        assertFalse(repo.chooseStarter("geodudonis")) // not a starter
        assertTrue(repo.chooseStarter("charignis"))
        val owned = db.creatures().getOwned(themeId).single()
        assertEquals("charignis", owned.creatureId)
        assertTrue(owned.companion) // the starter becomes the companion
        assertTrue(today().rewards.starterChoices.isEmpty())
        assertFalse(repo.chooseStarter("squirtgorgon")) // once only
    }

    /** A repository whose later eggs need only 60 growth (head start 30), so tests can hatch them quickly. */
    private fun quickEggs() = HabitRepository(db, clock, ScoringConfig.DEFAULT.copy(eggLaterGrowth = 60))

    /** Hatches the first egg (84 growth) and picks a Soul starter. Returns the repository. */
    private fun withStarter(r: HabitRepository = quickEggs()) = runBlocking {
        setTime(monday, 10, 0)
        repeat(7) { r.completeTask(r.saveTask(Task(name = "Lift $it", dueDate = monday, basePoints = 10, createdDate = monday, mbsMask = maskOf(setOf(Dimension.BODY))))) }
        assertTrue(r.chooseStarter("bulbavulpis"))
        r
    }

    @Test
    fun `a later egg hatches a creature of the dimension that grew it most`() = runBlocking {
        val r = withStarter() // egg 2: needs 60, starts at 30 + 4
        repeat(3) { r.completeTask(r.saveTask(Task(name = "Run $it", dueDate = monday, basePoints = 10, createdDate = monday, mbsMask = maskOf(setOf(Dimension.BODY))))) }
        val hatched = db.creatures().getOwned(themeId).last()
        assertEquals(Dimension.BODY, Themes.CREATURES.creature(hatched.creatureId)!!.dimension)
        assertFalse(hatched.companion) // the starter stays the companion
        assertEquals(3, r.observeToday(r.today()).first().rewards.egg!!.number)
    }

    @Test
    fun `a hatch is a big celebration, and the first one asks for the starter`() = runBlocking {
        setTime(monday, 10, 0)
        val tasks = (0 until 7).map { bodyTask("Lift $it") }
        tasks.dropLast(1).forEach { repo.completeTask(it) }
        val before = today()
        repo.completeTask(tasks.last())
        val c = celebrationFor(before, today())!!
        assertTrue(c.big)
        assertEquals("🥚 It hatched!", c.title)
        assertTrue(c.subtitle.startsWith("Choose your starter!"))
    }

    @Test
    fun `undoing the tick that hatched an egg today puts the creature back in the egg`() = runBlocking {
        val r = withStarter()
        val ids = (0 until 3).map { r.saveTask(Task(name = "Run $it", dueDate = monday, basePoints = 10, createdDate = monday, mbsMask = maskOf(setOf(Dimension.BODY)))) }
        ids.forEach { r.completeTask(it) } // 34 + 36 = 70 ≥ 60: egg 2 hatches
        assertEquals(2, db.creatures().getOwned(themeId).size)
        val egg2 = db.eggs().lastHatched(themeId)!!

        r.reopenTask(ids.last()) // takes back 12: 58 < 60
        val owned = db.creatures().getOwned(themeId)
        assertEquals(listOf("bulbavulpis"), owned.map { it.creatureId })
        assertTrue(owned.single().companion)
        val open = db.eggs().getOpen(themeId)!!
        assertEquals(egg2.id, open.id) // the same egg is open again
        assertEquals(58, open.total)
        assertEquals(2, r.observeToday(r.today()).first().rewards.egg!!.number)

        r.completeTask(ids.last()) // ticked again: it hatches again
        assertEquals(2, db.creatures().getOwned(themeId).size)
    }

    @Test
    fun `from the next day a hatched creature stays, whatever is undone`() = runBlocking {
        val r = withStarter()
        val ids = (0 until 3).map { r.saveTask(Task(name = "Run $it", dueDate = monday, basePoints = 10, createdDate = monday, mbsMask = maskOf(setOf(Dimension.BODY)))) }
        ids.forEach { r.completeTask(it) }
        setTime(monday.plusDays(1), 10, 0)
        r.reopenTask(ids.last())
        assertEquals(2, db.creatures().getOwned(themeId).size)
        assertNotNull(db.eggs().lastHatched(themeId)!!.hatchedDay)
    }

    @Test
    fun `undoing on the day of the first hatch takes back the starter choice too`() = runBlocking {
        setTime(monday, 10, 0)
        val ids = (0 until 7).map { bodyTask("Lift $it") }
        ids.forEach { repo.completeTask(it) } // the first egg hatched: choose a starter
        assertTrue(today().rewards.starterChoices.isNotEmpty())
        repo.reopenTask(ids.last()) // 92 < 100: back in the egg, no choice
        assertTrue(today().rewards.starterChoices.isEmpty())
        assertEquals(1, today().rewards.egg!!.number)
        assertEquals(92, openEgg().total)
    }

    @Test
    fun `a user who hatched before starters existed gets the starter choice once, and keeps their creature`() = runBlocking {
        newHabit()
        setTime(monday, 6, 0); repo.closePendingDays()
        db.creatures().insert(OwnedCreature(themeId = themeId, creatureId = "geodudonis", hatchDay = monday, companion = true))
        db.appState().delete("starter_gift:$themeId")
        repo.closePendingDays()
        assertEquals(3, today().rewards.starterChoices.size)
        assertTrue(repo.chooseStarter("squirtgorgon"))
        val owned = db.creatures().getOwned(themeId)
        assertEquals(setOf("geodudonis", "squirtgorgon"), owned.map { it.creatureId }.toSet())
        assertEquals("squirtgorgon", owned.single { it.companion }.creatureId)
        repo.closePendingDays()
        assertTrue(today().rewards.starterChoices.isEmpty()) // once only
    }

    @Test
    fun `with every creature owned a full egg gives 100 coins instead, which grow nothing, and still celebrates`() = runBlocking {
        setTime(monday, 10, 0)
        repo.closePendingDays() // makes the first egg
        for (c in Themes.CREATURES.creatures) db.creatures().insert(OwnedCreature(themeId = themeId, creatureId = c.id, hatchDay = monday))
        val tasks = (0 until 7).map { bodyTask("Lift $it") }
        tasks.dropLast(1).forEach { repo.completeTask(it) }
        val before = today()
        repo.completeTask(tasks.last())
        assertEquals(Themes.CREATURES.creatures.size, db.creatures().getOwned(themeId).size)
        assertEquals(84 + ScoringConfig.DEFAULT.fullCollectionCoins, today().coins)
        assertEquals(30 + 4, openEgg().total) // the 100 coins are not growth
        val c = celebrationFor(before, today())!!
        assertTrue(c.big)
        assertEquals("🎉 It hatched!", c.title)
    }

    @Test
    fun `a creature hatched under a first-draft id is kept under its new name, with its bond`() = runBlocking {
        val id = newHabit()
        setTime(monday, 6, 0); repo.closePendingDays()
        // As on a phone with the first draft: an owned "pebbit" companion, from egg 1.
        db.appState().delete("creature_names")
        val owned = db.creatures().insert(OwnedCreature(themeId = themeId, creatureId = "pebbit", hatchDay = monday, companion = true))
        db.eggs().insert(Egg(themeId = themeId, needed = 100, headStart = 20, startedDay = monday, hatchedDay = monday, creatureId = "pebbit"))
        setTime(monday, 7, 0); repo.tickHabit(id) // 1 bond; the tick also runs the rename

        val view = today().rewards.companion!!
        assertEquals(owned, view.owned.ownedId)
        assertEquals("charignis", view.owned.def.id)
        assertEquals(monday, view.owned.hatchDay)
        assertEquals(1, view.owned.bond)
        assertTrue(db.creatures().getOwned(themeId).none { it.creatureId == "pebbit" })
    }

    // ---- Sparring (Step 5h) -----------------------------------------------------------------------

    /** A habit, the first egg, and one creature the user owns (the companion). Returns (habit, owned id). */
    private fun sparSetup(): Pair<Long, Long> = runBlocking {
        val habit = newHabit()
        setTime(monday, 6, 0); repo.closePendingDays()
        val owned = db.creatures().insert(OwnedCreature(themeId = themeId, creatureId = Themes.CREATURES.creatures.first().id, hatchDay = monday, companion = true))
        habit to owned
    }

    @Test
    fun `no spar without a ticket, one ticket per confirmed session, each used once`() = runBlocking {
        val (habit, owned) = sparSetup()
        assertEquals(0, repo.sparTicketsLeft())
        assertNull(repo.startSpar(owned, "anyone", 10))
        setTime(monday, 7, 0); repo.tickHabit(habit)
        assertEquals(1, repo.sparTicketsLeft())
        assertNotNull(repo.startSpar(owned, "anyone", 10)) // left without finishing: the ticket stays used
        assertEquals(0, repo.sparTicketsLeft())
        assertNull(repo.startSpar(owned, "anyone", 10))
    }

    @Test
    fun `tickets are for today only`() = runBlocking {
        val (habit, _) = sparSetup()
        setTime(monday, 7, 0); repo.tickHabit(habit)
        assertEquals(1, repo.sparTicketsLeft())
        setTime(monday.plusDays(1), 6, 0)
        assertEquals(0, repo.sparTicketsLeft())
        assertEquals(0, repo.observeSparTickets(monday.plusDays(1)).first())
    }

    @Test
    fun `a win pays coins, egg growth and bond, once`() = runBlocking {
        val (habit, owned) = sparSetup()
        setTime(monday, 7, 0); repo.tickHabit(habit) // 10 + bonus 10 = 20 coins, 1 bond
        val coins = today().coins
        val growth = openEgg().total
        val id = repo.startSpar(owned, "anyone", 10)!!
        assertTrue(repo.finishSpar(id, SparResult.WON))
        val cfg = ScoringConfig.DEFAULT
        assertEquals(coins + cfg.sparWinCoins, today().coins)
        assertEquals(growth + cfg.sparWinCoins, openEgg().total)
        assertEquals(1 + cfg.sparWinBond, today().rewards.companion!!.owned.bond)
        assertFalse(repo.finishSpar(id, SparResult.WON)) // finishing again pays nothing
        assertEquals(coins + cfg.sparWinCoins, today().coins)
    }

    @Test
    fun `a loss or a draw changes no coins, growth, bond or streak`() = runBlocking {
        val (habit, owned) = sparSetup()
        setTime(monday, 7, 0); repo.tickHabit(habit)
        repo.addSession(habit, monday, LocalTime.of(7, 30), SessionSource.MANUAL) // a second session: a second ticket
        val coins = today().coins
        val growth = openEgg().total
        val bond = today().rewards.companion!!.owned.bond
        val streak = habitToday(habit).streakDays
        for (result in listOf(SparResult.LOST, SparResult.DRAW)) {
            assertTrue(repo.finishSpar(repo.startSpar(owned, "anyone", 10)!!, result))
        }
        assertEquals(coins, today().coins)
        assertEquals(growth, openEgg().total)
        assertEquals(bond, today().rewards.companion!!.owned.bond)
        assertEquals(streak, habitToday(habit).streakDays)
    }

    @Test
    fun `only the user's own creatures of the current theme can spar`() = runBlocking {
        val (habit, _) = sparSetup()
        setTime(monday, 7, 0); repo.tickHabit(habit)
        val other = db.creatures().insert(OwnedCreature(themeId = "another-theme", creatureId = "x", hatchDay = monday))
        assertNull(repo.startSpar(other, "anyone", 10))
        assertNull(repo.startSpar(9999, "anyone", 10))
        assertEquals(1, repo.sparTicketsLeft()) // nothing was used
    }

    // ---- Personal rewards (Step 5c) ---------------------------------------------------------------

    @Test
    fun `a personal reward needs a name and a cost of 10 to 5000`() = runBlocking {
        assertFalse(repo.saveReward(PersonalReward(name = "Coffee", cost = 9)))
        assertFalse(repo.saveReward(PersonalReward(name = "Coffee", cost = 5001)))
        assertFalse(repo.saveReward(PersonalReward(name = "  ", cost = 100)))
        assertTrue(repo.saveReward(PersonalReward(name = "  Coffee  ", cost = 10)))
        assertTrue(repo.saveReward(PersonalReward(name = "Weekend away", cost = 5000)))
        assertEquals(listOf("Coffee", "Weekend away"), db.rewards().getActive().map { it.name }) // trimmed, cheapest first
    }

    @Test
    fun `redeeming takes the cost, records it with the date, and never lowers growth`() = runBlocking {
        setTime(monday, 10, 0)
        repo.completeTask(bodyTask()) // 12 coins
        repo.saveReward(PersonalReward(name = "Sticker", cost = 10))
        val growth = openEgg().total
        assertTrue(repo.redeemReward(db.rewards().getActive().single().id))
        assertEquals(2, today().coins)
        assertEquals(growth, openEgg().total)
        val r = db.rewards().getRedemptions().single()
        assertEquals("Sticker" to 10, r.name to r.cost)
        assertEquals(monday, r.day)
        assertEquals(CoinReason.REWARD, db.coins().observeRecent(1).first().single().reason)
    }

    @Test
    fun `with too few coins redeeming changes nothing`() = runBlocking {
        setTime(monday, 10, 0)
        repo.completeTask(bodyTask()) // 12 coins
        repo.saveReward(PersonalReward(name = "A coffee outside", cost = 150))
        assertFalse(repo.redeemReward(db.rewards().getActive().single().id))
        assertEquals(12, today().coins)
        assertTrue(db.rewards().getRedemptions().isEmpty())
    }

    @Test
    fun `editing or deleting a reward keeps the redeemed history`() = runBlocking {
        setTime(monday, 10, 0)
        repo.completeTask(bodyTask()) // 12 coins
        repo.saveReward(PersonalReward(name = "Sticker", cost = 10))
        val reward = db.rewards().getActive().single()
        repo.redeemReward(reward.id)
        repo.saveReward(reward.copy(name = "Big sticker", cost = 40))
        repo.deleteReward(reward.id)
        assertTrue(db.rewards().getActive().isEmpty())
        assertFalse(repo.redeemReward(reward.id)) // a deleted reward cannot be redeemed
        val r = db.rewards().getRedemptions().single()
        assertEquals("Sticker" to 10, r.name to r.cost)
        assertEquals(2, today().coins)
    }

    @Test
    fun `each confirmed session is 1 bond for the companion`() = runBlocking {
        val id = newHabit()
        setTime(monday, 6, 0); repo.closePendingDays()
        val companion = db.creatures().insert(
            OwnedCreature(themeId = themeId, creatureId = Themes.CREATURES.creatures.first().id, hatchDay = monday, companion = true)
        )
        setTime(monday, 7, 0); repo.tickHabit(id)
        setTime(monday.plusDays(1), 7, 0); repo.tickHabit(id)
        val view = today().rewards.companion!!
        assertEquals(companion, view.owned.ownedId)
        assertEquals(2, view.owned.bond)
        assertEquals(1, view.stage)
    }

    // ---- App habits: detected sessions -----------------------------------------------------------

    private fun appHabit(pkg: String = "meditofoundation.medito") = runBlocking {
        repo.saveHabit(
            Habit(name = "Meditate", type = HabitType.APP, sourcePackage = pkg, windowStart = LocalTime.of(6, 30),
                windowEnd = LocalTime.of(7, 30), basePoints = 10, creatureLine = CreatureLine.CALM,
                daysMask = EVERY_DAY_MASK, createdDate = monday)
        )
    }
    private fun ms(h: Int, m: Int) = at(monday, h, m).toEpochMilli()

    @Test
    fun `a detected session is only a suggestion until confirmed, then scores with evidence`() = runBlocking {
        val id = appHabit()
        setTime(monday, 7, 20)
        val sid = repo.suggestDetected("meditofoundation.medito", ms(7, 5), ms(7, 17), evidence = true, source = SessionSource.LIVE)!!
        val before = habitToday(id)
        assertFalse(before.isDone)
        assertEquals(0, before.points)
        assertEquals(sid, before.suggested!!.id)

        repo.confirmSuggestion(sid)
        val after = habitToday(id)
        assertTrue(after.isDone)
        assertEquals(12, after.points) // 10 × in window 1.0 × streak 1.0 × evidence 1.2
        assertNull(after.suggested)
    }

    @Test
    fun `not done rejects the suggestion and it never counts`() = runBlocking {
        val id = appHabit()
        setTime(monday, 7, 20)
        val sid = repo.suggestDetected("meditofoundation.medito", ms(7, 5), ms(7, 17), true, SessionSource.LIVE)!!
        repo.rejectSuggestion(sid)
        assertNull(habitToday(id).suggested)
        assertEquals(SessionStatus.REJECTED, db.sessions().get(sid)!!.status)
        repo.confirmSuggestion(sid) // too late: a rejected one cannot be confirmed
        assertFalse(habitToday(id).isDone)
    }

    @Test
    fun `no suggestion for an unknown app, a done day, or the same session twice`() = runBlocking {
        val id = appHabit()
        setTime(monday, 7, 20)
        assertNull(repo.suggestDetected("com.spotify.music", ms(7, 0), ms(7, 10), true, SessionSource.LIVE))
        assertNotNull(repo.suggestDetected("meditofoundation.medito", ms(7, 0), ms(7, 10), true, SessionSource.LIVE))
        assertNull(repo.suggestDetected("meditofoundation.medito", ms(7, 5), ms(7, 12), true, SessionSource.LIVE)) // overlaps
        repo.tickHabit(id)
        assertNull(repo.suggestDetected("meditofoundation.medito", ms(7, 15), ms(7, 25), true, SessionSource.LIVE)) // done
    }

    @Test
    fun `catch-up does not ask again about a time the user said Not done to`() = runBlocking {
        val id = appHabit()
        setTime(monday, 9, 0)
        val live = repo.suggestDetected("meditofoundation.medito", ms(7, 0), ms(7, 12), true, SessionSource.LIVE)!!
        repo.rejectSuggestion(live)
        assertNull(repo.suggestDetected("meditofoundation.medito", ms(6, 58), ms(7, 14), false, SessionSource.CATCH_UP))
        // A different time the same day is still asked about.
        val later = repo.suggestDetected("meditofoundation.medito", ms(8, 0), ms(8, 15), false, SessionSource.CATCH_UP)!!
        assertEquals(SessionSource.CATCH_UP, habitToday(id).suggested!!.source)
        repo.confirmSuggestion(later)
        assertEquals(6, habitToday(id).points) // 08:00 is within 1 h after 07:30: 0.6; catch-up has no evidence
    }

    // ---- Zone habits (spec 5.3) -------------------------------------------------------------------

    private fun gymHabit(): Pair<Long, Long> = runBlocking {
        val zone = repo.saveZone(Zone(name = "Gym", latitude = 12.97, longitude = 77.59, radiusM = 100))
        val habit = repo.saveHabit(
            Habit(name = "Gym", type = HabitType.ZONE, zoneId = zone, windowStart = LocalTime.of(18, 0),
                windowEnd = LocalTime.of(19, 30), basePoints = 10, creatureLine = CreatureLine.STRONG,
                daysMask = EVERY_DAY_MASK, createdDate = monday)
        )
        zone to habit
    }

    @Test
    fun `gym - dwell asks, yes starts at arrival, exit asks to confirm, 30 min is evidence`() = runBlocking {
        val (zone, habit) = gymHabit()
        assertEquals(150, repo.zone(zone)!!.radiusM) // never below 150 m
        setTime(monday, 18, 10)
        assertEquals(listOf(habit), repo.onZoneDwell(zone).map { it.id })
        repo.startZoneSession(habit, dwellAt = ms(18, 10))
        val going = habitToday(habit).inProgress!!
        assertEquals(LocalTime.of(18, 5), repo.localTimeOf(going.startTime)) // arrived 5 min before the dwell
        assertTrue(repo.onZoneDwell(zone).isEmpty()) // already going on: not asked again

        setTime(monday, 19, 0)
        val toConfirm = repo.onZoneExit(zone, ms(19, 0))
        assertEquals(1, toConfirm.size)
        val h = habitToday(habit)
        assertFalse(h.isDone) // still needs the user's confirmation
        assertTrue(h.suggested!!.evidenceFound) // 55 min in the zone

        repo.confirmSuggestion(toConfirm.single())
        assertEquals(12, habitToday(habit).points) // in the window, ×1.2 evidence
        assertTrue(repo.onZoneDwell(zone).isEmpty()) // done today: no more questions
    }

    @Test
    fun `a short gym visit has no evidence, and leaving without a session does nothing`() = runBlocking {
        val (zone, habit) = gymHabit()
        setTime(monday, 18, 10)
        assertTrue(repo.onZoneExit(zone, ms(18, 10)).isEmpty()) // drove past / said No
        repo.startZoneSession(habit, ms(18, 10))
        setTime(monday, 18, 25)
        val id = repo.onZoneExit(zone, ms(18, 25)).single()
        assertFalse(repo.session(id)!!.evidenceFound) // 20 min
    }

    @Test
    fun `deleting a zone makes its habits manual and keeps them`() = runBlocking {
        val (zone, habit) = gymHabit()
        repo.deleteZone(zone)
        val h = db.habits().get(habit)!!
        assertEquals(HabitType.MANUAL, h.type)
        assertNull(h.zoneId)
        assertTrue(repo.watchedZones().isEmpty())
    }
    @Test fun journalCellRestoresEveryOriginalSessionAndScore() = runBlocking {
        val id = newHabit()
        repo.addSession(id, monday, LocalTime.of(6, 31), SessionSource.CHECKLIST)
        repo.addSession(id, monday, LocalTime.of(7, 8), SessionSource.MANUAL)
        val original = db.sessions().getConfirmed(id, monday).sortedBy { it.id }
        val total = today().totalPoints
        val edit = requireNotNull(repo.setJournalDone(id, monday, false))
        assertTrue(db.sessions().getConfirmed(id, monday).isEmpty())
        assertTrue(repo.undoJournalChange(edit))
        assertEquals(original, db.sessions().getConfirmed(id, monday).sortedBy { it.id })
        assertEquals(total, today().totalPoints)
        assertFalse(repo.undoJournalChange(edit))
    }

    @Test fun journalRetriesAndNewerSessionsDoNotDuplicateOrEraseAnotherCheckIn() = runBlocking {
        val id = newHabit()
        val edit = requireNotNull(repo.setJournalDone(id, monday, true))
        assertNull(repo.setJournalDone(id, monday, true))
        repo.addSession(id, monday, LocalTime.of(7, 9), SessionSource.MANUAL)
        assertTrue(repo.undoJournalChange(edit))
        assertEquals(1, db.sessions().getConfirmed(id, monday).size)
        assertNull(repo.setJournalDone(id, monday.minusDays(1), true))
        assertNull(repo.setJournalDone(id, monday.plusDays(1), true))
    }

}

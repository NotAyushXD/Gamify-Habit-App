package com.ayushpant.habitquest.data

import com.ayushpant.habitquest.scoring.usualTime
import com.ayushpant.habitquest.scoring.isAnytime
import com.ayushpant.habitquest.scoring.ANYTIME_END
import android.util.Log
import androidx.room.withTransaction
import com.ayushpant.habitquest.balance.BalanceItem
import com.ayushpant.habitquest.balance.Dimension
import com.ayushpant.habitquest.balance.DimensionScore
import com.ayushpant.habitquest.balance.balance
import com.ayushpant.habitquest.balance.dimensionsOf
import com.ayushpant.habitquest.balance.maskOf
import com.ayushpant.habitquest.balance.suggestDimensions
import com.ayushpant.habitquest.scoring.DayOutcome
import com.ayushpant.habitquest.scoring.HabitRules
import com.ayushpant.habitquest.scoring.ScoringConfig
import com.ayushpant.habitquest.scoring.SessionInput
import com.ayushpant.habitquest.scoring.StreakState
import com.ayushpant.habitquest.scoring.closeDay
import com.ayushpant.habitquest.scoring.dailyBonus
import com.ayushpant.habitquest.scoring.dayOutcome
import com.ayushpant.habitquest.scoring.isScheduledOn
import com.ayushpant.habitquest.scoring.daysLate
import com.ayushpant.habitquest.scoring.scoreHabitDay
import com.ayushpant.habitquest.scoring.taskPoints
import com.ayushpant.habitquest.scoring.weekStart
import com.ayushpant.habitquest.stats.Level
import com.ayushpant.habitquest.stats.NudgeHabit
import com.ayushpant.habitquest.stats.dailyNudge
import com.ayushpant.habitquest.stats.levelFor
import com.ayushpant.habitquest.rewards.CompanionState
import com.ayushpant.habitquest.rewards.CreatureDef
import com.ayushpant.habitquest.rewards.Theme
import com.ayushpant.habitquest.rewards.Themes
import com.ayushpant.habitquest.rewards.companionStage
import com.ayushpant.habitquest.rewards.companionState
import com.ayushpant.habitquest.rewards.eggTarget
import com.ayushpant.habitquest.rewards.hatchDimension
import com.ayushpant.habitquest.rewards.pickHatchling
import com.ayushpant.habitquest.rewards.splitGrowth
import com.ayushpant.habitquest.rewards.welcomesBack
import com.ayushpant.habitquest.rewards.starterChoices
import com.ayushpant.habitquest.rewards.REWARD_NAME_MAX
import com.ayushpant.habitquest.rewards.rewardCostValid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

const val LOG_TAG = "HabitQuest"

/** The check-ins changed by one Journal cell edit, including their original reward attribution. */
data class JournalChange(
    val habitId: Long, val day: LocalDate, val before: List<Session>,
    val bonds: List<BondEvent>, val addedId: Long?,
)

/** One habit as the Today screen shows it. */
data class HabitToday(
    val habit: Habit,
    val scheduledToday: Boolean,
    val inProgress: Session?,
    /** Confirmed sessions today, earliest first. */
    val done: List<Session>,
    /** Streak including today, once today is done. */
    val streakDays: Int,
    /** This week's freeze was used: the next miss resets the streak. */
    val freezeUsed: Boolean = false,
    /** The longest streak this habit has ever had (kept after a reset, so a miss never erases it). */
    val bestStreak: Int = 0,
    /** Set when the user chose "Skip today" or "Can't today". */
    val skip: HabitSkip? = null,
    /** A promise for today (open or kept). */
    val promise: Promise? = null,
    /** A detected session waiting for the user's confirmation (app habits, spec 5.1). */
    val suggested: Session? = null,
) {
    val isDone get() = done.isNotEmpty()
    val plannedToday get() = scheduledToday || promise != null
    val points get() = done.sumOf { it.points }
}

/** A future promise replaces that day's usual time, even if it's a rest day. */
data class NextHabit(val habit: Habit, val date: LocalDate, val time: LocalTime, val promised: Boolean)

fun nextHabit(
    day: LocalDate, habits: List<HabitToday>, promises: List<Promise>, zone: ZoneId,
): NextHabit? {
    val open = promises.filter { it.status == PromiseStatus.OPEN && it.dueDay > day }
        .associateBy { it.habitId to it.dueDay }
    for (offset in 1L..7L) {
        val date = day.plusDays(offset)
        val first = habits.mapNotNull { row ->
            val h = row.habit
            if (!h.active || h.createdDate > date) return@mapNotNull null
            val promise = open[h.id to date]
            if (promise == null && !isScheduledOn(h.daysMask, date)) return@mapNotNull null
            val time = promise?.let { Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalTime() } ?: if (isAnytime(h.windowStart, h.windowEnd)) ANYTIME_END else h.windowStart
            NextHabit(h, date, time, promise != null)
        }.minWithOrNull(compareBy({ it.time }, { !it.promised }, { it.habit.id }))
        if (first != null) return first
    }
    return null
}

/** One task as the Today screen shows it. */
data class TaskToday(
    val task: Task,
    /** Days past the due date: when it was done, or today if it is still open. 0 or less = on time. */
    val daysLate: Long,
    /** Points it got (done), or points it is worth if done today (open). */
    val points: Int,
) {
    val isDone get() = task.doneDay != null
}

/** The open egg, as the screens show it. [number] is 1 for the first egg. */
data class EggView(val number: Int, val needed: Int, val total: Int, val mind: Int, val body: Int, val soul: Int) {
    val progress: Float get() = (total.toFloat() / needed).coerceIn(0f, 1f)
}

/** A creature the user has, with its bond (confirmed sessions done together). */
data class OwnedView(val ownedId: Long, val def: CreatureDef, val hatchDay: LocalDate, val bond: Int, val companion: Boolean)

data class CompanionView(val owned: OwnedView, val stage: Int, val state: CompanionState, val welcomeBack: Boolean)

/** Everything of the reward layer for the current theme (Step 5). */
data class RewardsView(
    val theme: Theme = Themes.CREATURES,
    val egg: EggView? = null,
    val owned: List<OwnedView> = emptyList(),
    val companion: CompanionView? = null,
    /** Set while the first egg has hatched and the user still picks a starter (or gets one as a gift). */
    val starterChoices: List<CreatureDef> = emptyList(),
)

/** The reward rows before today's state is known (the companion's mood needs today's sessions). */
private data class RewardsRaw(
    val theme: Theme, val egg: Egg?, val hatched: Int, val owned: List<OwnedCreature>, val bonds: Map<Long, Int>, val lastDoneBefore: LocalDate?,
    val starterPending: Boolean = false,
)

data class TodayData(
    val day: LocalDate,
    val habits: List<HabitToday>,
    val dailyBonus: Int,
    /** Open tasks (soonest due first), then tasks done today. */
    val tasks: List<TaskToday> = emptyList(),
    /** Every point ever earned: habits, daily bonuses and tasks. Gives the level. */
    val lifetimePoints: Int = 0,
    /** Coins the user has now: earned with points, spent on rewards (Step 5). */
    val coins: Int = 0,
    val rewards: RewardsView = RewardsView(),
    val next: NextHabit? = null,
    /** Days since the last check-in before today (0 = none yet or checked in today). Used for the welcome-back card. */
    val idleDays: Int = 0,
) {
    val level: Level get() = levelFor(lifetimePoints)

    val nudge: String?
        get() = dailyNudge(
            habits.map {
                NudgeHabit(
                    it.habit.name, it.scheduledToday, it.isDone, it.habit.mbsMask,
                    promisedAt = it.promise?.takeIf { p -> p.status == PromiseStatus.OPEN }?.let { p ->
                        Instant.ofEpochMilli(p.dueAt).atZone(ZoneId.systemDefault()).toLocalTime().toString()
                    },
                )
            },
            balance,
            ScoringConfig.DEFAULT.dailyBonus,
        )

    val totalPoints get() = habits.sumOf { it.points } + dailyBonus + tasks.filter { it.isDone }.sumOf { it.points }

    /**
     * Today's Mind / Body / Soul meters. Planned: habits scheduled today (or done anyway) and tasks
     * due today or earlier (or done today). Tasks due later are not part of today.
     */
    val balance: List<DimensionScore>
        get() = balance(
            habits.filter { it.scheduledToday || it.isDone }
                .map { BalanceItem(it.habit.mbsMask, planned = true, done = it.isDone, points = it.points) } +
                tasks.filter { it.isDone || it.task.dueDate <= day }
                    .map { BalanceItem(it.task.mbsMask, planned = true, done = it.isDone, points = if (it.isDone) it.points else 0) }
        )
}

/** The creature line follows the habit's main dimension: Body → strong, Soul → calm, Mind → wise. */
fun creatureLineFor(mask: Int): CreatureLine {
    val dims = dimensionsOf(mask)
    return when {
        Dimension.BODY in dims -> CreatureLine.STRONG
        Dimension.SOUL in dims -> CreatureLine.CALM
        else -> CreatureLine.WISE
    }
}

/** Raw records for a date range. History and Summary build their views from it. */
data class RangeData(
    val from: LocalDate,
    val to: LocalDate,
    /** All habits, deleted ones too (for names). */
    val habits: List<Habit>,
    val sessions: List<Session>,
    val bonuses: List<DayBonus>,
    /** Tasks done or due in the range. */
    val tasks: List<Task>,
    val skips: List<HabitSkip>,
    val openTasks: List<Task> = emptyList(),
    val streaks: List<Streak> = emptyList(),
    /** Promises due in the range. */
    val promises: List<Promise> = emptyList(),
)

/**
 * The only class that changes the database. Screens and background tasks call it.
 *
 * Points for a day are always recalculated from that day's confirmed sessions ([rescoreDay]),
 * so editing or removing a session can never leave wrong points behind.
 */
class HabitRepository(
    private val db: AppDatabase,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val cfg: ScoringConfig = ScoringConfig.DEFAULT,
    /** Called after every change, so reminders can be planned again. */
    private val onChange: () -> Unit = {},
) {
    fun today(): LocalDate = LocalDate.now(clock)

    fun now(): Long = clock.millis()

    fun localTimeOf(epochMillis: Long): LocalTime =
        Instant.ofEpochMilli(epochMillis).atZone(clock.zone).toLocalTime()

    // ---- Reading -------------------------------------------------------------------------------

    fun observeToday(day: LocalDate): Flow<TodayData> = combine(
        // Starting or ending an easy week writes a row that wakes this flow, so Today re-reads what is scheduled.
        db.habits().observeActive().combine(db.appState().observe(PauseStore.KEY)) { habits, _ -> habits },
        db.sessions().observeForDay(day),
        db.streaks().observeAll(),
        db.dayBonus().observe(day),
        db.tasks().observeForDay(day),
    ) { habits, sessions, streaks, bonus, tasks ->
        val streakByHabit = streaks.associateBy { it.habitId }
        TodayData(
            day = day,
            habits = habits.map { habit ->
                val mine = sessions.filter { it.habitId == habit.id }
                val done = mine.filter { it.status == SessionStatus.CONFIRMED }
                val row = streakByHabit[habit.id]
                val stored = row?.currentDays ?: 0
                HabitToday(
                    habit = habit,
                    scheduledToday = isScheduledOn(habit.daysMask, day),
                    inProgress = mine.firstOrNull { it.status == SessionStatus.SUGGESTED && it.endTime == null },
                    suggested = mine.lastOrNull { it.status == SessionStatus.SUGGESTED && it.endTime != null },
                    done = done,
                    streakDays = if (done.isNotEmpty()) stored + 1 else stored,
                    bestStreak = maxOf(row?.bestDays ?: 0, if (done.isNotEmpty()) stored + 1 else stored),
                    freezeUsed = row != null && row.freezeWeek == weekStart(day) && row.freezesUsed >= cfg.freezesPerWeek,
                )
            },
            dailyBonus = bonus?.points ?: 0,
            tasks = tasks
                .map { t ->
                    val doneOn = t.doneDay ?: day
                    TaskToday(
                        task = t,
                        daysLate = daysLate(t.dueDate, doneOn),
                        points = if (t.doneDay != null) t.points else taskPoints(cfg.basePoints, t.dueDate, day, cfg),
                    )
                }
                .sortedBy { it.isDone },
        )
    }.combine(db.skips().observeBetween(day, day)) { data, skips ->
        val byHabit = skips.associateBy { it.habitId }
        data.copy(habits = data.habits.map { it.copy(skip = byHabit[it.habit.id]) })
    }.combine(db.promises().observeDueBetween(day, day.plusDays(7))) { data, promises ->
        val byHabit = promises.filter { it.dueDay == day && it.status != PromiseStatus.BROKEN }.associateBy { it.habitId }
        data.copy(
            habits = data.habits.map { it.copy(promise = byHabit[it.habit.id]) },
            next = nextHabit(day, data.habits, promises, clock.zone),
        )
    }.combine(
        combine(db.sessions().observeTotalPoints(), db.dayBonus().observeTotalPoints(), db.tasks().observeTotalPoints()) { a, b, c -> a + b + c }
    ) { data, total -> data.copy(lifetimePoints = total) }
        .combine(db.coins().observeBalance()) { data, coins -> data.copy(coins = coins) }
        .combine(observeRewardsRaw(day)) { data, raw ->
            val doneToday = data.habits.any { it.isDone }
            val owned = raw.owned.mapNotNull { o ->
                raw.theme.creature(o.creatureId)?.let { OwnedView(o.id, it, o.hatchDay, raw.bonds[o.id] ?: 0, o.companion) }
            }
            val companion = owned.firstOrNull { it.companion }?.let {
                CompanionView(
                    it, companionStage(it.bond, cfg), companionState(doneToday, raw.lastDoneBefore, day, cfg),
                    welcomesBack(doneToday, raw.lastDoneBefore, day, cfg),
                )
            }
            val egg = raw.egg?.let { EggView(raw.hatched + 1, it.needed, it.total, it.growthMind, it.growthBody, it.growthSoul) }
            val starters = if (raw.starterPending) {
                starterChoices(raw.theme.starters, raw.owned.map { it.creatureId }.toSet()).mapNotNull { raw.theme.creature(it) }
            } else emptyList()
            val idle = if (doneToday) 0 else raw.lastDoneBefore?.let { java.time.temporal.ChronoUnit.DAYS.between(it, day).toInt() } ?: 0
            data.copy(rewards = RewardsView(raw.theme, egg, owned, companion, starters), idleDays = idle)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeRewardsRaw(day: LocalDate): Flow<RewardsRaw> =
        db.appState().observe(KEY_THEME).map { Themes.byId(it) }.distinctUntilChanged().flatMapLatest { theme ->
            combine(
                db.eggs().observeOpen(theme.id),
                db.eggs().observeCountHatched(theme.id),
                db.creatures().observeOwned(theme.id),
                db.creatures().observeBonds(),
                db.sessions().observeLastConfirmedDayBefore(day),
            ) { egg, hatched, owned, bonds, last -> RewardsRaw(theme, egg, hatched, owned, bonds.associate { it.ownedId to it.bond }, last) }
                .combine(db.appState().observe(starterPendingKey(theme.id))) { raw, pending -> raw.copy(starterPending = pending != null) }
        }

    /**
     * Habits saved before a name could be matched (or typed with no Mind / Body / Soul chip) have no dimension,
     * so they were missing from the meters. Give them the name's suggestion. Never changes a habit that already
     * has dimensions, and never removes one.
     */
    suspend fun fillMissingDimensions(): Int {
        var changed = 0
        for (h in db.habits().getActive()) {
            if (h.mbsMask != 0) continue
            val suggestion = suggestDimensions(h.name)
            if (suggestion.isEmpty()) continue
            db.habits().update(h.copy(mbsMask = maskOf(suggestion)))
            changed++
        }
        return changed
    }

    suspend fun getHabit(id: Long): Habit? = db.habits().get(id)

    // ---- Habits --------------------------------------------------------------------------------

    /** Inserts a new habit (id = 0) or updates an existing one. Returns the id. */
    suspend fun saveHabit(habit: Habit): Long {
        val clean = habit.copy(basePoints = cfg.basePoints, creatureLine = creatureLineFor(habit.mbsMask)) // points fixed for everyone
        closePendingDays()
        return db.withTransaction {
            val id = if (clean.id == 0L) {
                db.habits().insert(clean.copy(createdDate = today())).also { db.streaks().upsert(Streak(habitId = it)) }
            } else {
                db.habits().update(clean)
                clean.id
            }
            rescoreDay(today()) // the window or base points can change today's points
            id
        }.also { onChange() }
    }

    /** Soft delete: the habit disappears, but its sessions and points stay. */
    suspend fun deleteHabit(id: Long) {
        closePendingDays()
        db.withTransaction {
            val habit = db.habits().get(id) ?: return@withTransaction
            db.habits().update(habit.copy(active = false))
            rescoreDay(today())
        }
        onChange()
    }

    // ---- Tasks (one-off, with a due date) -------------------------------------------------------

    suspend fun getTask(id: Long): Task? = db.tasks().get(id)

    /** Inserts a new task (id = 0) or updates one. A done task is scored again for its new due date. */
    suspend fun saveTask(task: Task): Long {
        val clean = task.copy(basePoints = cfg.basePoints) // fixed for everyone
        return if (clean.id == 0L) {
            db.tasks().insert(clean.copy(createdDate = today()))
        } else {
            val points = clean.doneDay?.let { taskPoints(cfg.basePoints, clean.dueDate, it, cfg) } ?: 0
            db.tasks().update(clean.copy(points = points))
            clean.id
        }.also { onChange() }
    }

    /** Tick: the task is done today. */
    suspend fun completeTask(id: Long) {
        val day = today()
        val changed = db.withTransaction {
            val t = db.tasks().get(id) ?: return@withTransaction false
            if (t.doneDay != null || !t.active) return@withTransaction false
            db.tasks().update(t.copy(doneDay = day, doneAt = clock.millis(), points = taskPoints(cfg.basePoints, t.dueDate, day, cfg)))
            settleCoins()
            true
        }
        if (changed) onChange()
    }

    /** Reopen a completed task and reverse its reward in the same transaction. */
    suspend fun reopenTask(id: Long) {
        val changed = db.withTransaction {
            val t = db.tasks().get(id) ?: return@withTransaction false
            if (t.doneDay == null) return@withTransaction false
            db.tasks().update(t.copy(doneDay = null, doneAt = null, points = 0))
            takeBack(listOf(taskKey(id)))
            true
        }
        if (changed) onChange()
    }

    /** Soft delete: the task disappears, but points it already got stay. */
    suspend fun deleteTask(id: Long) {
        val t = db.tasks().get(id) ?: return
        db.tasks().update(t.copy(active = false))
        onChange()
    }

    // ---- Sessions (manual habits) --------------------------------------------------------------

    /** "Start": records the start time. The session counts only after "Done". */
    suspend fun startSession(habitId: Long) = changeDay(today()) {
        val now = clock.millis()
        val open = db.sessions().getForDay(today())
            .any { it.habitId == habitId && it.status == SessionStatus.SUGGESTED && it.endTime == null }
        if (!open) {
            db.sessions().insert(
                Session(
                    habitId = habitId, day = today(), startTime = now, endTime = null,
                    status = SessionStatus.SUGGESTED, source = SessionSource.MANUAL, evidenceFound = false,
                )
            )
        }
    }

    /** "Done" on a started session. This tap is the user's confirmation. */
    suspend fun finishSession(sessionId: Long) = changeDay(today()) {
        val s = db.sessions().get(sessionId) ?: return@changeDay
        val end = clock.millis()
        val zoneEvidence = db.habits().get(s.habitId)?.type == HabitType.ZONE && end - s.startTime >= cfg.zoneEvidenceMinutes * 60_000
        db.sessions().update(s.copy(endTime = end, status = SessionStatus.CONFIRMED, evidenceFound = s.evidenceFound || zoneEvidence))
    }

    /** Tick: the user says "I did it", now. They can change the time afterwards. */
    suspend fun tickHabit(habitId: Long, source: SessionSource = SessionSource.MANUAL) = changeDay(today()) {
        val now = clock.millis()
        db.sessions().insert(
            Session(
                habitId = habitId, day = today(), startTime = now, endTime = now,
                status = SessionStatus.CONFIRMED, source = source, evidenceFound = false,
            )
        )
    }

    /**
     * Adds a confirmed session at [time] on [day]: a missed session added in History, or a tick
     * in the 11 PM checklist. A past day replays the habit's streak from that day on.
     */
    suspend fun addSession(habitId: Long, day: LocalDate, time: LocalTime, source: SessionSource) {
        val habit = db.habits().get(habitId) ?: return
        if (day < habit.createdDate || day > today()) return
        changeDay(day, habitId) {
            val start = minOf(millisOf(day, time), clock.millis())
            db.sessions().insert(
                Session(
                    habitId = habitId, day = day, startTime = start, endTime = start,
                    status = SessionStatus.CONFIRMED, source = source, evidenceFound = false,
                )
            )
        }
    }

    /** A user confirmed the start time of a finished timer. Never duplicate a manual entry. */
    suspend fun confirmPastFocus(habitId: Long, day: LocalDate, time: LocalTime): Boolean =
        applyDayChange(day, habitId, emptyList()) {
            val habit = db.habits().get(habitId) ?: return@applyDayChange false
            if (!habit.active || day < habit.createdDate || day >= today() ||
                db.sessions().getConfirmed(habitId, day).isNotEmpty()) return@applyDayChange false
            val start = millisOf(day, time)
            db.sessions().insert(Session(
                habitId = habitId, day = day, startTime = start, endTime = start,
                status = SessionStatus.CONFIRMED, source = SessionSource.MANUAL, evidenceFound = false,
            ))
            true
        }

    suspend fun setJournalDone(habitId: Long, day: LocalDate, done: Boolean): JournalChange? {
        var change: JournalChange? = null
        val reversals = if (done) emptyList() else listOf(habitKey(habitId, day), bonusKey(day))
        applyDayChange(day, habitId, reversals) {
            val habit = db.habits().get(habitId) ?: return@applyDayChange false
            if (!habit.active || day < habit.createdDate || day > today()) return@applyDayChange false
            val before = db.sessions().getConfirmed(habitId, day)
            if (before.isNotEmpty() == done) return@applyDayChange false
            if (done) {
                val time = if (day == today()) now() else millisOf(day, usualTime(habit.windowStart, habit.windowEnd))
                val id = db.sessions().insert(Session(habitId=habitId, day=day, startTime=time, endTime=time,
                    status=SessionStatus.CONFIRMED, source=SessionSource.MANUAL, evidenceFound=false))
                change = JournalChange(habitId, day, emptyList(), emptyList(), id)
            } else {
                val bonds = db.creatures().forSessions(before.map { it.id })
                for (row in before) {
                    db.sessions().delete(row.id)
                    db.creatures().deleteBond(row.id)
                }
                change = JournalChange(habitId, day, before, bonds, null)
            }
            true
        }
        return change
    }

    suspend fun undoJournalChange(change: JournalChange): Boolean {
        val (habitId, day, before, bonds, addedId) = change
        val reversals = if (addedId == null) emptyList() else listOf(habitKey(habitId, day), bonusKey(day))
        return applyDayChange(day, habitId, reversals) {
            if (db.habits().get(habitId)?.active != true) return@applyDayChange false
            val current = db.sessions().getConfirmed(habitId, day)
            if (addedId != null) {
                if (current.none { it.id == addedId }) return@applyDayChange false
                db.sessions().delete(addedId)
                db.creatures().deleteBond(addedId)
            } else {
                if (current.isNotEmpty()) return@applyDayChange false
                before.forEach { db.sessions().insert(it) }
                bonds.forEach { db.creatures().insertBond(it) }
            }
            true
        }
    }

    /** Changes the start time of a session on its own day. The end time moves with it. */
    suspend fun editSessionStart(sessionId: Long, newStart: LocalTime) {
        val s = db.sessions().get(sessionId) ?: return
        changeDay(s.day, s.habitId) {
            val startMillis = minOf(millisOf(s.day, newStart), clock.millis()) // never in the future
            val duration = s.endTime?.let { it - s.startTime }
            db.sessions().update(s.copy(startTime = startMillis, endTime = duration?.let { startMillis + it }))
        }
    }

    /**
     * Removes a session (a mistaken tick, or a started session the user cancels). The coins and
     * the bond it gave go back, and so does that day's bonus if the removal ends it.
     */
    suspend fun removeSession(sessionId: Long) {
        val s = db.sessions().get(sessionId) ?: return
        changeDay(s.day, s.habitId, undo = listOf(habitKey(s.habitId, s.day), bonusKey(s.day))) {
            db.sessions().delete(sessionId)
            db.creatures().deleteBond(sessionId)
        }
    }

    // ---- Zones and zone habits (spec 5.3) ------------------------------------------------------

    fun observeZones(): Flow<List<Zone>> = db.zones().observeActive()

    suspend fun zones(): List<Zone> = db.zones().getActive()

    suspend fun zone(id: Long): Zone? = db.zones().get(id)

    /** Inserts or updates a zone. The radius is never below 150 m (spec 1.1). Returns the id. */
    suspend fun saveZone(zone: Zone): Long {
        val clean = zone.copy(name = zone.name.trim(), radiusM = zone.radiusM.coerceAtLeast(cfg.minZoneRadiusMeters))
        val id = if (clean.id == 0L) db.zones().insert(clean) else clean.id.also { db.zones().update(clean) }
        onChange()
        return id
    }

    /** Removes a zone; its habits become manual (they keep their history and points). */
    suspend fun deleteZone(id: Long) {
        val zone = db.zones().get(id) ?: return
        db.withTransaction {
            db.zones().update(zone.copy(active = false))
            for (h in db.habits().getActive().filter { it.zoneId == id }) {
                db.habits().update(h.copy(type = HabitType.MANUAL, zoneId = null))
            }
        }
        onChange()
    }

    /** Zones that active zone habits use: the ones to register with the Geofencing API. */
    suspend fun watchedZones(): List<Zone> {
        val ids = db.habits().getActive().filter { it.type == HabitType.ZONE }.mapNotNull { it.zoneId }.toSet()
        return db.zones().getActive().filter { it.id in ids }
    }

    /**
     * The user has stayed in [zoneId] for the dwell time (spec 5.3 step 3). Returns the zone habits
     * to ask about ("At the gym. Are you working out now?"): not done today, not already going on.
     */
    suspend fun onZoneDwell(zoneId: Long): List<Habit> {
        logSignal(SignalKind.GEOFENCE, "dwell zone=$zoneId")
        val today = today()
        val sessions = db.sessions().getForDay(today)
        return db.habits().getActive().filter { h ->
            h.type == HabitType.ZONE && h.zoneId == zoneId &&
                sessions.none { it.habitId == h.id && (it.status == SessionStatus.CONFIRMED || (it.status == SessionStatus.SUGGESTED && it.endTime == null)) }
        }
    }

    /**
     * "Yes, I'm working out": the session starts when the user arrived, i.e. the dwell time
     * before [dwellAt] (the user was already there; generous, spec 2.1).
     */
    suspend fun startZoneSession(habitId: Long, dwellAt: Long) = changeDay(today()) {
        val start = dwellAt - cfg.zoneDwellMinutes * 60_000
        val open = db.sessions().getForDay(today()).any { it.habitId == habitId && it.status == SessionStatus.SUGGESTED && it.endTime == null }
        if (!open) {
            db.sessions().insert(
                Session(
                    habitId = habitId, day = today(), startTime = start, endTime = null,
                    status = SessionStatus.SUGGESTED, source = SessionSource.LIVE, evidenceFound = false,
                )
            )
        }
    }

    /**
     * The user left [zoneId] (spec 5.3 step 6). Each zone session going on there ends now and waits
     * for confirmation. 30 min or more in the zone is evidence. Returns the session ids to confirm.
     */
    suspend fun onZoneExit(zoneId: Long, at: Long): List<Long> {
        logSignal(SignalKind.GEOFENCE, "exit zone=$zoneId")
        val habits = db.habits().getActive().filter { it.type == HabitType.ZONE && it.zoneId == zoneId }.map { it.id }.toSet()
        val open = db.sessions().getForDay(today()).filter { it.habitId in habits && it.status == SessionStatus.SUGGESTED && it.endTime == null }
        for (s in open) {
            val end = maxOf(at, s.startTime)
            db.sessions().update(s.copy(endTime = end, evidenceFound = end - s.startTime >= cfg.zoneEvidenceMinutes * 60_000))
        }
        if (open.isNotEmpty()) onChange()
        return open.map { it.id }
    }

    // ---- App habits: detected sessions (spec 5.1, 5.2) ------------------------------------------

    /** Packages of the active app habits: the apps whose audio the listener watches. */
    suspend fun watchedPackages(): Set<String> =
        db.habits().getActive().filter { it.type == HabitType.APP }.mapNotNull { it.sourcePackage }.toSet()

    /** The user tapped an app habit's tile: the source app is opened (spec 5.1 steps 1–4). */
    suspend fun recordLaunch(habitId: Long) {
        val habit = db.habits().get(habitId) ?: return
        logSignal(SignalKind.LAUNCH, "${habit.sourcePackage} habit=$habitId")
    }

    /**
     * The listener found a finished listening session. It becomes a SUGGESTED session: it gives no
     * points until the user confirms it (spec 2.1, 10). Returns the session id, or null when nothing
     * new is suggested (no app habit for that app, already done that day, or already suggested).
     */
    suspend fun suggestDetected(packageName: String, start: Long, end: Long, evidence: Boolean, source: SessionSource): Long? {
        logSignal(SignalKind.MEDIA, "session $packageName ${(end - start) / 60_000} min evidence=$evidence")
        val habit = db.habits().getActive().firstOrNull { it.type == HabitType.APP && it.sourcePackage == packageName } ?: return null
        val day = Instant.ofEpochMilli(start).atZone(clock.zone).toLocalDate()
        val sessions = db.sessions().getForDay(day).filter { it.habitId == habit.id }
        if (sessions.any { it.status == SessionStatus.CONFIRMED }) return null
        // Already suggested, or the user already said "Not done" to this time: do not ask again.
        if (sessions.any {
                (it.status == SessionStatus.SUGGESTED || it.status == SessionStatus.REJECTED) &&
                    it.endTime != null && it.startTime < end && it.endTime > start
            }
        ) return null
        val id = db.sessions().insert(
            Session(
                habitId = habit.id, day = day, startTime = start, endTime = end,
                status = SessionStatus.SUGGESTED, source = source, evidenceFound = evidence,
            )
        )
        onChange()
        return id
    }

    /** "Confirm": the user says the detected session is right. Only now does it give points. */
    suspend fun confirmSuggestion(sessionId: Long) {
        val s = db.sessions().get(sessionId) ?: return
        if (s.status != SessionStatus.SUGGESTED) return
        changeDay(s.day, s.habitId) { db.sessions().update(s.copy(status = SessionStatus.CONFIRMED)) }
    }

    /** "Not done": the detection was wrong. Kept as REJECTED for the debug log, never counted. */
    suspend fun rejectSuggestion(sessionId: Long) {
        val s = db.sessions().get(sessionId) ?: return
        if (s.status != SessionStatus.SUGGESTED) return
        db.sessions().update(s.copy(status = SessionStatus.REJECTED))
        onChange()
    }

    suspend fun session(id: Long): Session? = db.sessions().get(id)

    /** "Skip today" / "Can't today". Stops today's reminders for the habit. It is still a miss. */
    suspend fun skipToday(habitId: Long, promised: Boolean) {
        db.skips().put(HabitSkip(habitId, today(), promised, clock.millis()))
        onChange()
    }

    /**
     * Planned days this habit was missed in a row before today (unplanned days are passed over).
     * Decides whether a promise needs the oath.
     */
    suspend fun priorConsecutiveMisses(habitId: Long): Int {
        val habit = db.habits().get(habitId) ?: return 0
        var misses = 0
        var day = today().minusDays(1)
        while (day > habit.createdDate) {
            if (isScheduledOn(habit.daysMask, day)) {
                if (db.sessions().getConfirmed(habitId, day).isNotEmpty()) break
                misses++
            }
            day = day.minusDays(1)
        }
        return misses
    }

    /**
     * "Can't today, I promise": today is skipped (no more reminders today), and the habit is promised
     * for [dueAt]. An earlier promise that is still open (e.g. for today) is broken by this.
     */
    suspend fun makePromise(habitId: Long, dueAt: LocalDateTime, method: OathMethod, oathText: String?) {
        db.withTransaction {
            for (old in db.promises().getDueOn(today()) + listOfNotNull(db.promises().getOpen(habitId))) {
                if (old.habitId == habitId && old.status == PromiseStatus.OPEN) db.promises().update(old.copy(status = PromiseStatus.BROKEN))
            }
            db.promises().insert(
                Promise(
                    habitId = habitId, madeOn = today(), dueDay = dueAt.toLocalDate(),
                    dueAt = dueAt.atZone(clock.zone).toInstant().toEpochMilli(), oathMethod = method, oathText = oathText,
                )
            )
            db.skips().put(HabitSkip(habitId, today(), promised = true, createdAt = clock.millis()))
        }
        onChange()
    }

    suspend fun openPromise(habitId: Long): Promise? = db.promises().getOpen(habitId)

    suspend fun undoSkip(habitId: Long, day: LocalDate) {
        db.skips().delete(habitId, day)
        onChange()
    }

    suspend fun skipsOn(day: LocalDate): List<HabitSkip> = db.skips().getForDay(day)

    private fun millisOf(day: LocalDate, time: LocalTime) = day.atTime(time).atZone(clock.zone).toInstant().toEpochMilli()

    /**
     * Runs [block], then fixes the points. For today (an open day) that is a rescore. For a closed
     * day the habit's streak is replayed from [day], because every later day depends on it.
     * [undo] names the coin sources the user just undid: their coins go back (see [takeBack]).
     */
    private suspend fun changeDay(day: LocalDate, habitId: Long? = null, undo: List<String> = emptyList(), block: suspend () -> Unit) {
        applyDayChange(day, habitId, undo) { block(); true }
    }

    private suspend fun applyDayChange(day: LocalDate, habitId: Long?, undo: List<String>, block: suspend () -> Boolean): Boolean {
        closePendingDays()
        val changed = db.withTransaction {
            if (!block()) return@withTransaction false
            if (day >= today() || habitId == null) rescoreDay(today()) else replayHabit(habitId, day)
            takeBack(undo)
            settleCoins()
            true
        }
        if (changed) onChange()
        return changed
    }

    // ---- Scoring -------------------------------------------------------------------------------

    /**
     * Recalculates the points of every confirmed session on [day], and the daily bonus.
     * Valid for the first day that is not closed yet (normally today), because it uses the
     * streak state after the previous day.
     */
    private suspend fun rescoreDay(day: LocalDate) {
        for (habit in db.habits().getActive().filter { it.createdDate <= day }) {
            rescoreHabitDay(habit, day, (db.streaks().get(habit.id) ?: Streak(habit.id)).toState())
        }
        updateDayBonus(day)
    }

    /** Scores one habit's confirmed sessions on [day], given the streak after the day before. */
    private suspend fun rescoreHabitDay(habit: Habit, day: LocalDate, closedStreak: StreakState) {
        val confirmed = db.sessions().getConfirmed(habit.id, day)
        // A promise for this day is kept as soon as the habit is done, also when the session is added
        // later in History. Undone again: open while the day lasts, broken once it is over.
        val promise = db.promises().getDueOn(day).filter { it.habitId == habit.id }.maxByOrNull { it.id }
        if (promise != null) {
            val status = when {
                confirmed.isNotEmpty() -> PromiseStatus.KEPT
                promise.status != PromiseStatus.KEPT -> promise.status // open stays open, broken stays broken
                day < today() -> PromiseStatus.BROKEN
                else -> PromiseStatus.OPEN
            }
            if (status != promise.status) db.promises().update(promise.copy(status = status))
        }
        val scores = scoreHabitDay(
            habit = HabitRules(cfg.basePoints, habit.windowStart, habit.windowEnd),
            closedStreak = closedStreak,
            confirmed = confirmed.map { SessionInput(it.id, localTimeOf(it.startTime), it.evidenceFound) },
            cfg = cfg,
            extraBonus = if (promise != null && confirmed.isNotEmpty()) cfg.promiseKeptBonus else 0,
        )
        for ((id, score) in scores) db.sessions().setPoints(id, score.points, score.bonusPoints)
    }

    private suspend fun updateDayBonus(day: LocalDate) {
        val habits = db.habits().getActive().filter { it.createdDate <= day }
        val scheduledIds = habits.filter { isScheduledOn(it.daysMask, day) }.map { it.id }.toSet()
        val doneIds = habits.filter { db.sessions().getConfirmed(it.id, day).isNotEmpty() }.map { it.id }.toSet()
        val bonus = dailyBonus(scheduledIds, doneIds, cfg)
        if (bonus > 0) db.dayBonus().upsert(DayBonus(day, bonus)) else db.dayBonus().delete(day)
    }

    /**
     * After a change on a closed day: walks the habit's streak from its creation day. Days before
     * [fromDay] only update the streak (their points stay as they are); [fromDay] and later days
     * are scored again, then today. Daily bonuses from [fromDay] on are checked again.
     */
    private suspend fun replayHabit(habitId: Long, fromDay: LocalDate) {
        val habit = db.habits().get(habitId) ?: return
        val lastClosed = db.appState().get(KEY_LAST_CLOSED)?.let(LocalDate::parse) ?: today().minusDays(1)
        var state = StreakState()
        var day = habit.createdDate
        while (day <= lastClosed) {
            if (day >= fromDay) rescoreHabitDay(habit, day, state)
            val outcome = dayOutcome(
                done = db.sessions().getConfirmed(habit.id, day).isNotEmpty(),
                scheduled = isScheduledOn(habit.daysMask, day),
                isCreationDay = habit.createdDate == day,
            )
            state = closeDay(state, day, outcome, cfg)
            day = day.plusDays(1)
        }
        db.streaks().upsert(state.toEntity(habit.id))
        rescoreHabitDay(habit, today(), state)
        var d = fromDay
        while (d <= today()) {
            updateDayBonus(d)
            d = d.plusDays(1)
        }
    }

    // ---- History and Summary -------------------------------------------------------------------

    /** Everything recorded between [from] and [to], for the History and Summary screens. */
    fun observeRange(from: LocalDate, to: LocalDate): Flow<RangeData> = combine(
        db.habits().observeAll(),
        db.sessions().observeConfirmedBetween(from, to),
        db.dayBonus().observeBetween(from, to),
        db.tasks().observeDoneOrDueBetween(from, to),
        db.skips().observeBetween(from, to),
    ) { habits, sessions, bonuses, tasks, skips ->
        RangeData(from, to, habits, sessions, bonuses, tasks, skips)
    }.combine(db.tasks().observeOpen()) { data, open -> data.copy(openTasks = open) }
        .combine(db.streaks().observeAll()) { data, streaks -> data.copy(streaks = streaks) }
        .combine(db.promises().observeDueBetween(from, to)) { data, promises -> data.copy(promises = promises) }

    suspend fun lastClosedDay(): LocalDate? = db.appState().get(KEY_LAST_CLOSED)?.let(LocalDate::parse)

    // ---- Day close (spec 6.3) ------------------------------------------------------------------

    /**
     * Closes every day before today that is not closed yet. Safe to call at any time and
     * from anywhere: the worker at 00:05, app start, and before each change. This is how the
     * day-close task "runs again if it did not run at 00:05" (spec 12.1).
     *
     * Returns the number of days closed.
     */
    suspend fun closePendingDays(): Int {
        var closed = 0
        while (true) {
            // One transaction per day, so two callers at the same time cannot close a day twice.
            val didClose = db.withTransaction {
                val today = today()
                val last = db.appState().get(KEY_LAST_CLOSED)?.let(LocalDate::parse)
                if (last == null) {
                    // First run after install: there is nothing before today to close, and coins start now.
                    db.appState().put(AppState(KEY_LAST_CLOSED, today.minusDays(1).toString()))
                    db.appState().put(AppState(KEY_COINS_STARTED, today.toString()))
                    return@withTransaction false
                }
                val day = last.plusDays(1)
                if (day >= today) return@withTransaction false
                closeOneDay(day)
                db.appState().put(AppState(KEY_LAST_CLOSED, day.toString()))
                true
            }
            if (!didClose) break
            closed++
        }
        // The streak changed, so today's sessions (if any) get the new multiplier.
        if (closed > 0) db.withTransaction { rescoreDay(today()) }
        applyRuleChanges()
        backfillDimensions()
        renameOldCreatures()
        offerStarterGift()
        db.withTransaction { settleCoins() }
        db.signals().deleteOlderThan(clock.millis() - Duration.ofDays(SIGNAL_LOG_DAYS).toMillis())
        return closed
    }

    private suspend fun closeOneDay(day: LocalDate) {
        logSignal(SignalKind.TASK, "day_close $day")
        rescoreDay(day) // backstop: makes sure the points and the daily bonus are final
        for (p in db.promises().getDueOn(day).filter { it.status == PromiseStatus.OPEN }) {
            db.promises().update(p.copy(status = PromiseStatus.BROKEN))
        }
        for (habit in db.habits().getActive()) {
            if (habit.createdDate > day) continue
            val outcome = dayOutcome(
                done = db.sessions().getConfirmed(habit.id, day).isNotEmpty(),
                scheduled = isScheduledOn(habit.daysMask, day),
                isCreationDay = habit.createdDate == day,
            )
            val before = db.streaks().get(habit.id) ?: Streak(habit.id)
            val after = closeDay(before.toState(), day, outcome, cfg)
            db.streaks().upsert(after.toEntity(habit.id))
            if (outcome == DayOutcome.MISSED) {
                Log.i(LOG_TAG, "Miss: ${habit.name} on $day, streak ${before.currentDays} -> ${after.currentDays}")
            }
        }
    }

    // ---- Coins (Step 5a) -------------------------------------------------------------------------

    /**
     * Pays coins for points, 1 coin per point (rule 5a). Every source of points (a habit on one
     * day, a day bonus, a done task) is paid up to the most points it has ever had. Points that
     * fall after a History edit take no coins back; points that rise pay only the difference.
     * Run inside a transaction after every change of points.
     */
    private suspend fun settleCoins() {
        // An app updated from a version without coins has old points: they give no coins (developer
        // decision) and are recorded as paid, once. A fresh install has nothing old: it just starts.
        val record = db.appState().get(KEY_COINS_STARTED) == null && db.appState().get(KEY_LAST_CLOSED) != null
        // The egg exists before any coin is paid, so its mark comes before the coins that feed it.
        val theme = currentTheme()
        val egg = db.eggs().getOpen(theme.id) ?: newEgg(theme, 0)
        // An egg from before marks existed: mark it now, so later undos can find their growth.
        if (db.appState().get(eggMarkKey(egg.id)) == null) db.appState().put(AppState(eggMarkKey(egg.id), db.coins().lastId().toString()))
        val habits = db.habits().getActive().associateBy { it.id }
        for (row in db.sessions().pointsByHabitDay()) {
            val habit = habits[row.habitId] ?: db.habits().get(row.habitId)
            credit(habitKey(row.habitId, row.day), row.points, CoinReason.HABIT, habit?.mbsMask ?: 0, habit?.name, record)
        }
        for (b in db.dayBonus().getAll()) credit(bonusKey(b.day), b.points, CoinReason.DAY_BONUS, 0, "Perfect day", record)
        for (t in db.tasks().getDone()) credit(taskKey(t.id), t.points, CoinReason.TASK, t.mbsMask, t.name, record)
        if (db.appState().get(KEY_COINS_STARTED) == null) db.appState().put(AppState(KEY_COINS_STARTED, today().toString()))
        bondSessions(theme)
    }

    private fun habitKey(habitId: Long, day: LocalDate) = "habit:$habitId:$day"
    private fun bonusKey(day: LocalDate) = "bonus:$day"
    private fun taskKey(taskId: Long) = "task:$taskId"
    private fun eggMarkKey(eggId: Long) = "$KEY_EGG_MARK_PREFIX$eggId"

    /** The points a coin source has now: a habit-day's confirmed sessions, a day bonus, a done task. */
    private suspend fun currentPoints(key: String): Int {
        val parts = key.split(":")
        return when (parts[0]) {
            "habit" -> db.sessions().getConfirmed(parts[1].toLong(), LocalDate.parse(parts[2])).sumOf { it.points }
            "bonus" -> db.dayBonus().get(LocalDate.parse(parts[1]))?.points ?: 0
            "task" -> db.tasks().get(parts[1].toLong())?.takeIf { it.doneDay != null }?.points ?: 0
            else -> 0
        }
    }

    /**
     * The user undid a tick (a task reopened, a session removed): the coins that the item gave
     * go back, with the egg growth they made (developer decision, Nov 10, 2026). Only for these
     * [keys]: points that fall for any other reason (a time edit, a streak replay) keep their coins.
     * The balance never goes below 0, and the credit drops only by what was taken, so ticking
     * again pays back exactly that. Run inside a transaction, after the rescore.
     */
    private suspend fun takeBack(keys: List<String>) {
        for (key in keys) {
            val paid = db.coins().credited(key) ?: continue
            val drop = paid - currentPoints(key)
            if (drop <= 0) continue
            // Never more than this source really paid: points from before coins existed are
            // recorded as paid with no coins (see settleCoins).
            val coins = minOf(drop, db.coins().netAfter(key, 0), db.coins().balance())
            if (coins <= 0) continue
            val mask = db.coins().maskOf(key) ?: 0
            shrinkEgg(key, coins, mask) // before the correction row, which would lower the net
            db.coins().insert(CoinLedger(time = clock.millis(), amount = -coins, reason = CoinReason.CORRECTION, sourceKey = key, mbsMask = mask, note = "Undone"))
            db.coins().putCredit(CoinCredit(key, paid - coins))
        }
    }

    /**
     * Takes back up to [amount] growth that [key] gave the open egg: only coins paid after the egg
     * started (its mark) went into it. Growth that went into an egg that has hatched stays, and so
     * does the creature.
     */
    private suspend fun shrinkEgg(key: String, amount: Int, mask: Int) {
        val theme = currentTheme()
        val open = db.eggs().getOpen(theme.id) ?: return
        val openMark = db.appState().get(eggMarkKey(open.id))?.toLongOrNull() ?: return
        val inOpen = minOf(amount, db.coins().netAfter(key, openMark))
        if (inOpen > 0) db.eggs().update(open.minus(splitGrowth(inOpen, mask)))
        val left = amount - inOpen.coerceAtLeast(0)
        if (left <= 0) return
        // The rest went into the egg before. Same day only (developer decision, Nov 10, 2026): if that
        // egg hatched today and now falls short, the creature goes back into the egg. From the next
        // day on a hatched creature always stays.
        val last = db.eggs().lastHatched(theme.id)?.takeIf { it.hatchedDay == today() } ?: return
        val lastMark = db.appState().get(eggMarkKey(last.id))?.toLongOrNull() ?: return
        val inLast = minOf(left, db.coins().netBetween(key, lastMark, openMark))
        if (inLast <= 0) return
        val shrunk = last.minus(splitGrowth(inLast, mask))
        val pendingStarter = db.appState().get(starterPendingKey(theme.id)) == last.id.toString()
        if (shrunk.total >= shrunk.needed || (shrunk.creatureId == null && !pendingStarter)) {
            db.eggs().update(shrunk) // still full, or a full-collection egg (its coins stay): it stays hatched
            return
        }
        unhatch(theme, shrunk, db.eggs().getOpen(theme.id) ?: open)
    }

    private fun Egg.minus(split: Map<Dimension, Int>) = copy(
        growthMind = (growthMind - (split[Dimension.MIND] ?: 0)).coerceAtLeast(0),
        growthBody = (growthBody - (split[Dimension.BODY] ?: 0)).coerceAtLeast(0),
        growthSoul = (growthSoul - (split[Dimension.SOUL] ?: 0)).coerceAtLeast(0),
    )

    /**
     * Puts today's hatch back: the creature (or the starter choice) goes, [egg] is open again, and
     * the growth of the egg that started after it moves back into it. Bond rows stay (they belong to
     * past sessions). If later coins fill it again, it hatches again.
     */
    private suspend fun unhatch(theme: Theme, egg: Egg, next: Egg) {
        egg.creatureId?.let { id ->
            val owned = db.creatures().getOwned(theme.id).lastOrNull { it.creatureId == id && it.hatchDay == today() }
            if (owned != null) {
                db.creatures().delete(owned.id)
                if (owned.companion) db.creatures().getOwned(theme.id).firstOrNull()?.let { db.creatures().setCompanion(theme.id, it.id) }
                if (db.appState().get(starterChosenKey(theme.id)) == id) db.appState().delete(starterChosenKey(theme.id))
            }
        }
        if (db.appState().get(starterPendingKey(theme.id)) == egg.id.toString()) db.appState().delete(starterPendingKey(theme.id))
        val reopened = egg.copy(
            hatchedDay = null, creatureId = null,
            growthMind = egg.growthMind + next.growthMind, growthBody = egg.growthBody + next.growthBody, growthSoul = egg.growthSoul + next.growthSoul,
        )
        if (next.id != egg.id) {
            db.eggs().delete(next.id)
            db.appState().delete(eggMarkKey(next.id))
        }
        db.eggs().update(reopened)
        logSignal(SignalKind.TASK, "unhatch ${egg.id}")
        hatchWhileFull(theme, reopened)
    }

    private suspend fun credit(key: String, points: Int, reason: CoinReason, mbsMask: Int, note: String?, recordOnly: Boolean) {
        val paid = db.coins().credited(key) ?: 0
        val gain = points - paid
        if (gain <= 0) return
        if (!recordOnly) {
            db.coins().insert(CoinLedger(time = clock.millis(), amount = gain, reason = reason, sourceKey = key, mbsMask = mbsMask, note = note))
            grow(gain, mbsMask) // 5b: every coin earned is 1 growth for the egg
        }
        db.coins().putCredit(CoinCredit(key, points))
    }

    /**
     * Spends coins (a personal reward, a stored freeze). The only way the balance goes down (R6).
     * Returns false, and changes nothing, when the balance is too low. Growth never changes.
     */
    suspend fun spendCoins(amount: Int, reason: CoinReason, note: String?): Boolean {
        require(amount > 0)
        val ok = db.withTransaction {
            if (db.coins().balance() < amount) return@withTransaction false
            db.coins().insert(CoinLedger(time = clock.millis(), amount = -amount, reason = reason, note = note))
            true
        }
        if (ok) onChange()
        return ok
    }

    // ---- Personal rewards (Step 5c) ----------------------------------------------------------------

    fun observeRewards(): Flow<List<PersonalReward>> = db.rewards().observeActive()

    fun observeRedemptions(): Flow<List<RewardRedemption>> = db.rewards().observeRedemptions()

    /**
     * Inserts a reward (id 0) or updates one. Returns false, and saves nothing, when the name is
     * blank or the cost is outside 10–5000.
     */
    suspend fun saveReward(reward: PersonalReward): Boolean {
        val name = reward.name.trim().take(REWARD_NAME_MAX)
        if (name.isBlank() || !rewardCostValid(reward.cost, cfg)) return false
        val clean = reward.copy(name = name)
        if (clean.id == 0L) db.rewards().insert(clean) else db.rewards().update(clean)
        onChange()
        return true
    }

    /** Hides a reward. Its redeemed history stays. */
    suspend fun deleteReward(id: Long) {
        val r = db.rewards().get(id) ?: return
        db.rewards().update(r.copy(active = false))
        onChange()
    }

    /**
     * "Redeem", after the user confirmed: takes the cost and records the redemption with today's
     * date. Returns false, and changes nothing, when the balance is too low. Spending is the only
     * way the balance goes down (R6), and it never lowers the egg's growth.
     */
    suspend fun redeemReward(id: Long): Boolean {
        val r = db.rewards().get(id)?.takeIf { it.active } ?: return false
        val ok = db.withTransaction {
            if (db.coins().balance() < r.cost) return@withTransaction false
            val now = clock.millis()
            db.coins().insert(CoinLedger(time = now, amount = -r.cost, reason = CoinReason.REWARD, note = r.name))
            db.rewards().insertRedemption(RewardRedemption(rewardId = r.id, name = r.name, cost = r.cost, time = now, day = today()))
            true
        }
        if (ok) onChange()
        return ok
    }

    // ---- Sparring (Step 5h) ------------------------------------------------------------------------

    /** Spar tickets left today: one per confirmed session today, minus spars started today (never below 0). */
    fun observeSparTickets(day: LocalDate = today()): Flow<Int> =
        combine(db.sessions().observeConfirmedCountOn(day), db.spars().observeCountOn(day)) { sessions, used -> (sessions - used).coerceAtLeast(0) }

    suspend fun sparTicketsLeft(): Int = (db.sessions().confirmedCountOn(today()) - db.spars().countOn(today())).coerceAtLeast(0)

    /**
     * Starts a spar with one of the user's creatures (of the current theme). It uses a ticket now,
     * so leaving early does not give it back. Returns the spar id, or null when no ticket is left.
     */
    suspend fun startSpar(ownedId: Long, opponentId: String, opponentPower: Int): Long? {
        val id = db.withTransaction {
            val owned = db.creatures().get(ownedId)?.takeIf { it.themeId == currentTheme().id } ?: return@withTransaction null
            if (sparTicketsLeft() <= 0) return@withTransaction null
            db.spars().insert(Spar(day = today(), time = clock.millis(), ownedId = owned.id, opponentId = opponentId, opponentPower = opponentPower))
        }
        if (id != null) onChange()
        return id
    }

    /**
     * Records how a spar ended, once. A win pays [ScoringConfig.sparWinCoins] (they grow the egg,
     * like every coin earned) and [ScoringConfig.sparWinBond] bond for the creature that sparred.
     * A loss or a draw changes nothing (R1). Returns false when the spar was already finished.
     */
    suspend fun finishSpar(sparId: Long, result: SparResult): Boolean {
        val ok = db.withTransaction {
            val s = db.spars().get(sparId) ?: return@withTransaction false
            if (s.result != null) return@withTransaction false
            db.spars().update(s.copy(result = result))
            if (result == SparResult.WON) {
                db.coins().insert(CoinLedger(time = clock.millis(), amount = cfg.sparWinCoins, reason = CoinReason.SPAR, sourceKey = "spar:$sparId", note = "Spar won"))
                grow(cfg.sparWinCoins, 0)
                // Bond rows are keyed by session id; a spar's bond uses negative ids so they never collide.
                repeat(cfg.sparWinBond) { i -> db.creatures().insertBond(BondEvent(sessionId = -(sparId * 10 + i), ownedId = s.ownedId)) }
            }
            true
        }
        if (ok) onChange()
        return ok
    }

    // ---- Egg, creatures and companion (Step 5b) --------------------------------------------------

    suspend fun currentTheme(): Theme = Themes.byId(db.appState().get(KEY_THEME))

    /** The user picks which of their creatures is the companion on Today. */
    suspend fun setCompanion(ownedId: Long) {
        val o = db.creatures().get(ownedId) ?: return
        db.creatures().setCompanion(o.themeId, o.id)
    }

    /** Adds growth from coins just earned, shared by the source's dimensions, and hatches when full. */
    private suspend fun grow(amount: Int, mbsMask: Int) {
        val theme = currentTheme()
        var egg = db.eggs().getOpen(theme.id) ?: newEgg(theme, 0)
        val split = splitGrowth(amount, mbsMask)
        egg = egg.copy(
            growthMind = egg.growthMind + (split[Dimension.MIND] ?: 0),
            growthBody = egg.growthBody + (split[Dimension.BODY] ?: 0),
            growthSoul = egg.growthSoul + (split[Dimension.SOUL] ?: 0),
        )
        db.eggs().update(egg)
        hatchWhileFull(theme, egg)
    }

    /** Hatches [start] while it is full; a new egg starts at once, and growth above the target carries over. */
    private suspend fun hatchWhileFull(theme: Theme, start: Egg) {
        var egg = start
        while (egg.total >= egg.needed) {
            val surplus = egg.total - egg.needed
            hatch(theme, egg)
            egg = newEgg(theme, surplus)
        }
    }

    private suspend fun newEgg(theme: Theme, carry: Int): Egg {
        val (needed, start) = eggTarget(db.eggs().countHatched(theme.id), cfg)
        val egg = Egg(themeId = theme.id, needed = needed, headStart = start + carry, startedDay = today())
        val id = db.eggs().insert(egg)
        // Coins in ledger rows after this id feed this egg; an undo uses it to find their growth.
        db.appState().put(AppState(eggMarkKey(id), db.coins().lastId().toString()))
        return egg.copy(id = id)
    }

    /**
     * The egg is full. The first egg of a theme hatches into a starter the user chooses (while one is
     * free and none was chosen yet). Later eggs: a creature the user does not have, or coins when all are owned.
     */
    private suspend fun hatch(theme: Theme, egg: Egg) {
        val owned = db.creatures().getOwned(theme.id)
        val firstEgg = db.eggs().countHatched(theme.id) == 0
        if (firstEgg && db.appState().get(starterChosenKey(theme.id)) == null &&
            starterChoices(theme.starters, owned.map { it.creatureId }.toSet()).isNotEmpty()
        ) {
            db.eggs().update(egg.copy(hatchedDay = today()))
            db.appState().put(AppState(starterPendingKey(theme.id), egg.id.toString()))
            logSignal(SignalKind.TASK, "hatch: starter choice")
            return
        }
        val counts = Dimension.entries.associateWith { d -> owned.count { theme.creature(it.creatureId)?.dimension == d } }
        val growth = mapOf(Dimension.MIND to egg.growthMind, Dimension.BODY to egg.growthBody, Dimension.SOUL to egg.growthSoul)
        val def = pickHatchling(hatchDimension(growth, counts), owned.map { it.creatureId }.toSet(), theme.creatures)
        if (def == null) {
            db.coins().insert(CoinLedger(time = clock.millis(), amount = cfg.fullCollectionCoins, reason = CoinReason.FULL_COLLECTION, note = "Collection complete"))
        } else {
            db.creatures().insert(OwnedCreature(themeId = theme.id, creatureId = def.id, hatchDay = today(), companion = owned.isEmpty()))
        }
        db.eggs().update(egg.copy(hatchedDay = today(), creatureId = def?.id))
        logSignal(SignalKind.TASK, "hatch ${def?.id ?: "collection complete"}")
    }

    /**
     * The user picks a starter (from [RewardsView.starterChoices]). It joins as the companion.
     * Returns false when no choice is open or [creatureId] is not one of the choices.
     */
    suspend fun chooseStarter(creatureId: String): Boolean {
        val ok = db.withTransaction {
            val theme = currentTheme()
            val pending = db.appState().get(starterPendingKey(theme.id))?.toLongOrNull() ?: return@withTransaction false
            val owned = db.creatures().getOwned(theme.id)
            if (creatureId !in starterChoices(theme.starters, owned.map { it.creatureId }.toSet())) return@withTransaction false
            val id = db.creatures().insert(OwnedCreature(themeId = theme.id, creatureId = creatureId, hatchDay = today()))
            db.creatures().setCompanion(theme.id, id)
            if (pending > 0) db.eggs().get(pending)?.let { db.eggs().update(it.copy(creatureId = creatureId)) }
            db.appState().delete(starterPendingKey(theme.id))
            db.appState().put(AppState(starterChosenKey(theme.id), creatureId))
            logSignal(SignalKind.TASK, "starter $creatureId")
            true
        }
        if (ok) onChange()
        return ok
    }

    /**
     * Starters came after some users had hatched their first egg: they get the choice once, as a
     * gift (pending id 0), and keep what they have. Runs once per theme.
     */
    private suspend fun offerStarterGift() {
        val theme = currentTheme()
        val offeredKey = KEY_STARTER_GIFT_PREFIX + theme.id
        if (db.appState().get(offeredKey) != null) return
        db.withTransaction {
            val owned = db.creatures().getOwned(theme.id)
            if (owned.isEmpty()) return@withTransaction // a new user: the first egg brings the choice
            if (db.appState().get(starterChosenKey(theme.id)) == null && db.appState().get(starterPendingKey(theme.id)) == null &&
                starterChoices(theme.starters, owned.map { it.creatureId }.toSet()).isNotEmpty()
            ) {
                db.appState().put(AppState(starterPendingKey(theme.id), "0"))
            }
            db.appState().put(AppState(offeredKey, "1"))
        }
    }

    private fun starterPendingKey(themeId: String) = "$KEY_STARTER_PENDING_PREFIX$themeId"
    private fun starterChosenKey(themeId: String) = "$KEY_STARTER_CHOSEN_PREFIX$themeId"

    /**
     * Each confirmed session is 1 bond for the companion of that moment. A session is counted once;
     * sessions from before there was a companion count for nobody (owned id 0).
     */
    private suspend fun bondSessions(theme: Theme) {
        val companionId = db.creatures().getOwned(theme.id).firstOrNull { it.companion }?.id ?: 0L
        val bonded = db.creatures().bondedSessionIds().toSet()
        for (id in db.sessions().getConfirmedIds()) if (id !in bonded) db.creatures().insertBond(BondEvent(id, companionId))
    }

    /**
     * When the streak rules change (v0.4: a miss after the freeze resets to 0), the stored
     * streaks were made with the old rules. This walks every habit once with the new rules.
     * Points of past days stay as they are; only today is scored again.
     */
    private suspend fun applyRuleChanges() {
        val done = db.appState().get(KEY_RULES_VERSION)?.toIntOrNull() ?: 1
        if (done >= RULES_VERSION) return
        db.withTransaction {
            for (habit in db.habits().getActive()) replayHabit(habit.id, today())
            db.appState().put(AppState(KEY_RULES_VERSION, RULES_VERSION.toString()))
        }
        Log.i(LOG_TAG, "Streaks recalculated with rules v$RULES_VERSION")
    }

    /** Habits and tasks made before Mind / Body / Soul existed get a suggestion from their name, once. */
    private suspend fun backfillDimensions() {
        if (db.appState().get(KEY_MBS_BACKFILL) != null) return
        db.withTransaction {
            for (h in db.habits().getActive().filter { it.mbsMask == 0 }) {
                val mask = maskOf(suggestDimensions(h.name))
                if (mask != 0) db.habits().update(h.copy(mbsMask = mask, creatureLine = creatureLineFor(mask)))
            }
            for (t in db.tasks().getOpen().filter { it.mbsMask == 0 }) {
                val mask = maskOf(suggestDimensions(t.name))
                if (mask != 0) db.tasks().update(t.copy(mbsMask = mask))
            }
            db.appState().put(AppState(KEY_MBS_BACKFILL, "1"))
        }
    }

    /**
     * The first draft of theme 1 had other creatures. A phone that hatched one keeps it, under the
     * creature it became ([Themes.RENAMED_IDS]), with its hatch day and bond. Runs once.
     */
    private suspend fun renameOldCreatures() {
        if (db.appState().get(KEY_CREATURE_NAMES) != null) return
        db.withTransaction {
            for ((from, to) in Themes.RENAMED_IDS) {
                db.creatures().renameCreature(from, to)
                db.eggs().renameCreature(from, to)
            }
            db.appState().put(AppState(KEY_CREATURE_NAMES, "2"))
        }
    }

    suspend fun recordTaskRun(task: String) {
        db.appState().put(AppState("task_last_run.$task", Instant.now(clock).toString()))
    }

    suspend fun logSignal(kind: SignalKind, payload: String) {
        db.signals().insert(SignalLog(time = clock.millis(), kind = kind, payload = payload))
    }

    private companion object {
        const val KEY_LAST_CLOSED = "last_closed_day"
        const val KEY_RULES_VERSION = "streak_rules_version"
        const val KEY_MBS_BACKFILL = "mbs_backfill"
        /** Set the first time coins are settled; points from before that day give no coins. */
        const val KEY_COINS_STARTED = "coins_started"
        /** The chosen theme id (5g); absent = the first theme. */
        const val KEY_THEME = "theme"
        /** + egg id: the last coin_ledger id when that egg started. */
        const val KEY_EGG_MARK_PREFIX = "egg_mark:"
        /** Set once the first-draft creature ids are renamed (see renameOldCreatures). */
        const val KEY_CREATURE_NAMES = "creature_names"
        /** + theme id: the first egg's id while the user picks a starter ("0" = the one-time gift). */
        const val KEY_STARTER_PENDING_PREFIX = "starter_pending:"
        /** + theme id: the starter the user chose. */
        const val KEY_STARTER_CHOSEN_PREFIX = "starter_chosen:"
        /** + theme id: set once the one-time starter gift was checked. */
        const val KEY_STARTER_GIFT_PREFIX = "starter_gift:"
        /** Raise this when the streak rules change, so stored streaks are walked again. */
        const val RULES_VERSION = 2
        const val SIGNAL_LOG_DAYS = 14L
    }
}

private fun Streak.toState() = StreakState(
    currentDays = currentDays, bestDays = bestDays, lastDoneDate = lastDoneDate,
    freezeWeek = freezeWeek, freezesUsed = freezesUsed, comebackPending = comebackPending,
)

private fun StreakState.toEntity(habitId: Long) = Streak(
    habitId = habitId, currentDays = currentDays, bestDays = bestDays, lastDoneDate = lastDoneDate,
    freezeWeek = freezeWeek, freezesUsed = freezesUsed, comebackPending = comebackPending,
)

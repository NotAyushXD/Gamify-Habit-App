package com.ayushpant.habitquest

import androidx.lifecycle.createSavedStateHandle
import android.os.Bundle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ayushpant.habitquest.detect.CatchUp
import com.ayushpant.habitquest.data.HabitType
import com.ayushpant.habitquest.ui.campaignReady
import com.ayushpant.habitquest.ui.ProgressBackupSection
import com.ayushpant.habitquest.ui.JournalScreen
import com.ayushpant.habitquest.ui.WorldScreen
import com.ayushpant.habitquest.ui.EditorScreen
import com.ayushpant.habitquest.ui.Welcome
import com.ayushpant.habitquest.ui.WelcomeScreen
import com.ayushpant.habitquest.ui.Coach
import com.ayushpant.habitquest.ui.CoachStep
import com.ayushpant.habitquest.ui.FirstHabitScreen
import com.ayushpant.habitquest.ui.startingHabit
import com.ayushpant.habitquest.ui.GuideAction
import com.ayushpant.habitquest.ui.GuideScreen
import com.ayushpant.habitquest.ui.ZonesScreen
import com.ayushpant.habitquest.ui.CollectionScreen
import com.ayushpant.habitquest.ui.RewardsScreen
import com.ayushpant.habitquest.ui.SparScreen
import kotlinx.coroutines.launch
import com.ayushpant.habitquest.ui.PaperTab
import com.ayushpant.habitquest.ui.PaperNavigation
import com.ayushpant.habitquest.ui.HabitQuestTheme
import com.ayushpant.habitquest.ui.HistoryScreen
import com.ayushpant.habitquest.ui.HistoryViewModel
import com.ayushpant.habitquest.ui.ItemKind
import com.ayushpant.habitquest.ui.SettingsScreen
import com.ayushpant.habitquest.ui.SummaryScreen
import com.ayushpant.habitquest.ui.SummaryViewModel
import com.ayushpant.habitquest.ui.TodayScreen
import com.ayushpant.habitquest.ui.TodayViewModel

/** The app's single window. Screens are switched inside it by the NavHost below. */
class MainActivity : ComponentActivity() {
    /** Each time the app comes to the front, look for sessions the live signal missed (spec 5.2). */
    override fun onResume() {
        super.onResume()
        val app = application as HabitQuestApp
        app.appScope.launch { runCatching { CatchUp.run(app) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HabitQuestApp
        val repo = app.repository

        setContent {
            HabitQuestTheme {
                val lightSurface = MaterialTheme.colorScheme.background.luminance() > .5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightSurface
                        isAppearanceLightNavigationBars = lightSurface
                    }
                }
                if (!campaignReady(app.database, app::rescheduleReminders)) return@HabitQuestTheme
                val nav = rememberNavController()
                val entry by nav.currentBackStackEntryAsState()
                val route = entry?.destination?.route

                val firstScreen = remember { if (Welcome.seen(this@MainActivity)) "today" else "start" }
                var gameTab by rememberSaveable { mutableStateOf("world") }
                var previousGameTab by rememberSaveable { mutableStateOf<String?>(null) }
                var journalVisit by rememberSaveable { mutableIntStateOf(0) }
                val startScope = androidx.compose.runtime.rememberCoroutineScope()
                var coach by remember { mutableStateOf(Coach.get(this@MainActivity)) }
                fun setCoach(step: CoachStep?) { coach = step; Coach.set(this@MainActivity, step) }
                fun finishStart(coached: Boolean = false) {
                    if (coached) setCoach(CoachStep.CHECK_IN)
                    Welcome.markSeen(this@MainActivity)
                    nav.navigate("today") {
                        popUpTo("start") { inclusive = true }
                        launchSingleTop = true
                    }
                }
                fun openTab(tab: String) {
                    if (tab == "journal") {
                        journalVisit++
                    }
                    val destination = if (tab == "companion") "world" else tab
                    if (destination == "world" && (route != destination || tab != gameTab)) {
                        previousGameTab = if (route == destination && previousGameTab != tab) gameTab else null
                        gameTab = tab
                    }
                    if (route == destination) return
                    if (!nav.popBackStack(destination, inclusive = false)) nav.navigate(destination) { launchSingleTop = true }
                }

                Scaffold(
                    bottomBar = {
                        // Hidden in the editor, shown on the main screens.
                        if (PaperTab.entries.any { it.route == route }) {
                            PaperNavigation(if (route == "world") gameTab else route.orEmpty()) { openTab(it) }
                        }
                    },
                ) { inner ->
                    NavHost(
                        navController = nav,
                        // On first open, offer one editable habit. The full tour stays in Settings.
                        startDestination = firstScreen,
                        modifier = Modifier.padding(inner).consumeWindowInsets(inner),
                        enterTransition = { fadeIn(tween(160)) + slideInHorizontally(tween(200)) { it / 12 } },
                        exitTransition = { fadeOut(tween(130)) },
                        popEnterTransition = { fadeIn(tween(160)) + slideInHorizontally(tween(200)) { -it / 12 } },
                        popExitTransition = { fadeOut(tween(130)) + slideOutHorizontally(tween(160)) { it / 12 } },
                    ) {
                        composable("start") {
                            FirstHabitScreen(
                                onStart = { names ->
                                    startScope.launch {
                                        names.forEach { repo.saveHabit(startingHabit(it, repo.today())) }
                                        finishStart(coached = true)
                                    }
                                },
                                onCustom = { nav.navigate("firstHabit/custom") { launchSingleTop = true } },
                                onSkip = { finishStart() },
                            )
                        }
                        composable("firstHabit/{preset}") { entry ->
                            EditorScreen(repo, ItemKind.HABIT, 0L, onDone = { nav.popBackStack() },
                                firstHabit = entry.arguments?.getString("preset"), onSaved = { finishStart(coached = true) })
                        }
                        composable("today") {
                            val vm: TodayViewModel = viewModel(factory = viewModelFactory { initializer { TodayViewModel(repo, createSavedStateHandle()) } })
                            TodayScreen(
                                vm = vm,
                                onFirstHabit = { nav.navigate("start") { launchSingleTop = true } },
                                coach = coach,
                                onCoach = ::setCoach,
                                onCoachWorld = { setCoach(null); openTab("world") },
                                onEndEasyWeek = { app.appScope.launch { app.pauses.end(java.time.LocalDate.now()) } },
                                onAdd = { kind -> nav.navigate(if (kind == ItemKind.TASK) "task/0" else "habit/0") },
                                onEditHabit = { id -> nav.navigate("habit/$id") },
                                onEditTask = { id -> nav.navigate("task/$id") },
                                onWorld = { openTab("world") },
                                onCollection = { openTab("companion") },
                                onSettings = { nav.navigate("settings") },
                                campaign = app.database.campaign(),
                                onRewards = { nav.navigate("rewards") },
                            )
                        }
                        composable("world") {
                            WorldScreen(app.database, repo, section = gameTab, onNavigate = { destination ->
                                if (PaperTab.entries.any { it.route == destination }) openTab(destination)
                                else nav.navigate(destination) { launchSingleTop = true }
                            }, onExit = {
                                val previous = previousGameTab
                                if (previous != null) { previousGameTab = null; gameTab = previous }
                                else if (!nav.popBackStack()) openTab("today")
                            })
                        }
                        composable("journal") {
                            JournalScreen(repo, app.journalLog, onEditHabit = { nav.navigate("habit/$it") },
                                onAddHabit = { nav.navigate("habit/0") }, visit = journalVisit)
                        }
                        composable("insights") {
                            val summary: SummaryViewModel = viewModel(factory = viewModelFactory { initializer { SummaryViewModel(repo) } })
                            SummaryScreen(summary, embedded = true, introduction = {
                                com.ayushpant.habitquest.ui.InsightsIntro(repo) { nav.navigate("history") }
                            })
                        }
                        composable("history") {
                            val vm: HistoryViewModel = viewModel(factory = viewModelFactory { initializer { HistoryViewModel(repo) } })
                            HistoryScreen(vm)
                        }
                        composable("welcome") {
                            WelcomeScreen { addHabit ->
                                Welcome.markSeen(this@MainActivity)
                                nav.navigate("today") { popUpTo("welcome") { inclusive = true } }
                                if (addHabit) nav.navigate("habit/0")
                            }
                        }
                        composable("zones") { ZonesScreen(repo, onBack = { nav.popBackStack() }) }
                        composable("collection") { CollectionScreen(repo, onBack = { nav.popBackStack() }, onSpar = { nav.navigate("spar") }) }
                        composable("spar") { SparScreen(repo, onBack = { nav.popBackStack() }) }
                        composable("rewards") { RewardsScreen(repo, onBack = { nav.popBackStack() }, onCollection = { nav.navigate("collection") }) }
                        composable("guide") {
                            GuideScreen(onBack = { nav.popBackStack() }) { action ->
                                when (action) {
                                    GuideAction.ADD_HABIT -> nav.navigate("habit/0")
                                    GuideAction.ADD_TASK -> nav.navigate("task/0")
                                    GuideAction.PLACES -> nav.navigate("zones")
                                    GuideAction.SETTINGS -> nav.popBackStack()
                                    GuideAction.SUMMARY -> { openTab("insights") }
                                    GuideAction.HISTORY -> nav.navigate("history")
                                }
                            }
                        }
                        composable("settings") {
                            SettingsScreen(
                                onBack = { nav.popBackStack() },
                                reminders = app.reminders,
                                pauses = app.pauses,
                                backup = { ProgressBackupSection(app.database, app::rescheduleReminders) },
                                onLinkHabit = { id, type -> nav.navigate("habit/$id?type=${type.name}") },
                                onZones = { nav.navigate("zones") },
                                onPermissionsChanged = { app.rescheduleReminders() },
                                onShowWelcome = { nav.navigate("welcome") },
                                onGuide = { nav.navigate("guide") },
                            )
                        }
                        // id 0 = new item; the editor then shows the Habit | Task switch.
                        for ((r, kind) in listOf("habit" to ItemKind.HABIT, "task" to ItemKind.TASK)) {
                            composable(
                                "$r/{id}?type={type}",
                                arguments = listOf(
                                    navArgument("id") { type = NavType.LongType },
                                    // From the Settings guides: open with "App" or "At a place" already chosen.
                                    navArgument("type") { type = NavType.StringType; defaultValue = "" },
                                ),
                            ) { e ->
                                EditorScreen(
                                    repo = repo,
                                    initialKind = kind,
                                    id = e.arguments?.getLong("id") ?: 0L,
                                    onDone = { nav.popBackStack() },
                                    startType = e.arguments?.getString("type")?.let { t -> HabitType.entries.firstOrNull { it.name == t } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

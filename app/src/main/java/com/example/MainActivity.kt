/**
 * Activité unique principale de FocusTomato :
 * gère edge-to-edge, affichage sur écran de verrouillage (setShowWhenLocked),
 * navigation type-safe (Barre inférieure ou NavigationRail selon la largeur),
 * et exécution des App Shortcuts.
 */
package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.example.ui.components.CupertinoBottomTabBar
import com.example.ui.components.CupertinoSideBar
import com.example.ui.components.CupertinoTabItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.TimerPhase
import com.example.shortcuts.ShortcutsManager
import com.example.ui.MainScreen
import com.example.ui.MainTimerViewModel
import com.example.ui.SettingsScreen
import com.example.ui.SettingsViewModel
import com.example.ui.StatsScreen
import com.example.ui.StatsViewModel
import com.example.ui.TasksScreen
import com.example.ui.TasksViewModel
import com.example.ui.theme.FocusTomatoTheme
import kotlinx.serialization.Serializable

@Serializable
object TimerRoute

@Serializable
object TasksRoute

@Serializable
object StatsRoute

@Serializable
object SettingsRoute

private data class NavTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as FocusTomatoApp).container }

    private val mainTimerViewModel: MainTimerViewModel by viewModels {
        MainTimerViewModel.Factory(applicationContext, appContainer)
    }
    private val tasksViewModel: TasksViewModel by viewModels {
        TasksViewModel.Factory(appContainer)
    }
    private val statsViewModel: StatsViewModel by viewModels {
        StatsViewModel.Factory(applicationContext, appContainer)
    }
    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModel.Factory(appContainer)
    }

    private var pendingNavigateToStats = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenVisibility()
        handleShortcutIntent(intent)

        setContent {
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
            FocusTomatoTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset
            ) {
                FocusTomatoRoot(
                    mainTimerViewModel = mainTimerViewModel,
                    tasksViewModel = tasksViewModel,
                    statsViewModel = statsViewModel,
                    settingsViewModel = settingsViewModel,
                    openStatsInitially = pendingNavigateToStats.also { pendingNavigateToStats = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun configureLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }

    private fun handleShortcutIntent(intent: Intent?) {
        when (intent?.action) {
            ShortcutsManager.ACTION_SHORTCUT_START_25 -> {
                mainTimerViewModel.startQuickPreset(TimerPhase.WORK, 25)
            }
            ShortcutsManager.ACTION_SHORTCUT_BREAK_5 -> {
                mainTimerViewModel.startQuickPreset(TimerPhase.SHORT_BREAK, 5)
            }
            ShortcutsManager.ACTION_SHORTCUT_OPEN_STATS -> {
                pendingNavigateToStats = true
            }
        }
    }
}

@Composable
private fun FocusTomatoRoot(
    mainTimerViewModel: MainTimerViewModel,
    tasksViewModel: TasksViewModel,
    statsViewModel: StatsViewModel,
    settingsViewModel: SettingsViewModel,
    openStatsInitially: Boolean
) {
    val navController = rememberNavController()
    val isImmersiveMode by mainTimerViewModel.isImmersiveMode.collectAsStateWithLifecycle()

    val tabs = listOf(
        NavTab(TimerRoute, R.string.nav_timer, Icons.Filled.Timer, Icons.Outlined.Timer, "nav_timer"),
        NavTab(TasksRoute, R.string.nav_tasks, Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle, "nav_tasks"),
        NavTab(StatsRoute, R.string.nav_stats, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_stats"),
        NavTab(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showChrome = !isImmersiveMode

    val cupertinoTabs = tabs.map { tab ->
        val selected = currentDestination?.hasRoute(tab.route::class) == true
        CupertinoTabItem(
            label = stringResource(tab.labelRes),
            selectedIcon = tab.selectedIcon,
            unselectedIcon = tab.unselectedIcon,
            selected = selected,
            testTag = tab.testTag,
            onClick = { navigateToTab(navController, tab.route) }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showChrome && !useRail) {
                    CupertinoBottomTabBar(items = cupertinoTabs)
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    CupertinoSideBar(items = cupertinoTabs)
                }

                NavHost(
                    navController = navController,
                    startDestination = if (openStatsInitially) StatsRoute else TimerRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<TimerRoute> {
                        val timerState by mainTimerViewModel.timerState.collectAsStateWithLifecycle()
                        val currentSettings by mainTimerViewModel.settings.collectAsStateWithLifecycle()
                        val todayFocusMinutes by mainTimerViewModel.todayFocusMinutes.collectAsStateWithLifecycle()
                        val activeTasks by mainTimerViewModel.activeTasks.collectAsStateWithLifecycle()
                        val suggestedTags by mainTimerViewModel.suggestedTags.collectAsStateWithLifecycle()
                        val prompt by mainTimerViewModel.postSessionPrompt.collectAsStateWithLifecycle()

                        MainScreen(
                            timerState = timerState,
                            settings = currentSettings,
                            todayFocusMinutes = todayFocusMinutes,
                            isImmersiveMode = isImmersiveMode,
                            activeTasks = activeTasks,
                            suggestedTags = suggestedTags,
                            postSessionPrompt = prompt,
                            onToggleStartPause = mainTimerViewModel::toggleStartPause,
                            onSkipPhase = mainTimerViewModel::skipPhase,
                            onResetPhase = mainTimerViewModel::resetPhase,
                            onExtendFiveMinutes = mainTimerViewModel::extendFiveMinutes,
                            onFinishFreeTimer = mainTimerViewModel::finishFreeTimer,
                            onSetFreeTimerMode = mainTimerViewModel::setFreeTimerMode,
                            onApplyPreset = mainTimerViewModel::applyFocusPreset,
                            onSelectAmbientSound = mainTimerViewModel::setAmbientSound,
                            onAmbientVolumeChange = mainTimerViewModel::setAmbientVolume,
                            onSelectTask = mainTimerViewModel::selectTask,
                            onToggleImmersive = mainTimerViewModel::toggleImmersiveMode,
                            onExitImmersive = mainTimerViewModel::exitImmersiveMode,
                            onSavePostSession = mainTimerViewModel::savePostSession,
                            onDismissPostSession = mainTimerViewModel::dismissPostSession
                        )
                    }

                    composable<TasksRoute> {
                        val grouped by tasksViewModel.groupedTasks.collectAsStateWithLifecycle()
                        val searchQuery by tasksViewModel.searchQuery.collectAsStateWithLifecycle()
                        val selectedCategory by tasksViewModel.selectedCategory.collectAsStateWithLifecycle()
                        val availableTags by tasksViewModel.availableTags.collectAsStateWithLifecycle()

                        TasksScreen(
                            groupedTasks = grouped,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            availableTags = availableTags,
                            pinLimitAlert = tasksViewModel.pinLimitAlert,
                            onSearchQueryChange = tasksViewModel::setSearchQuery,
                            onSelectCategory = tasksViewModel::selectCategory,
                            onSaveTask = tasksViewModel::saveTask,
                            onTogglePin = tasksViewModel::togglePin,
                            onToggleCompleted = tasksViewModel::toggleTaskCompleted,
                            onToggleSubTask = tasksViewModel::toggleSubTask,
                            onDeleteTask = tasksViewModel::deleteTask,
                            onStartFocusOnTask = { task ->
                                mainTimerViewModel.startFocusOnTask(task)
                                navigateToTab(navController, TimerRoute)
                            }
                        )
                    }

                    composable<StatsRoute> {
                        val period by statsViewModel.period.collectAsStateWithLifecycle()
                        val month by statsViewModel.displayedMonth.collectAsStateWithLifecycle()
                        val selectedDate by statsViewModel.selectedDate.collectAsStateWithLifecycle()
                        val dailyGoalMinutes by statsViewModel.dailyGoalMinutes.collectAsStateWithLifecycle()
                        val summary by statsViewModel.summary.collectAsStateWithLifecycle()

                        StatsScreen(
                            period = period,
                            displayedMonth = month,
                            selectedDate = selectedDate,
                            dailyGoalMinutes = dailyGoalMinutes,
                            summary = summary,
                            exportResult = statsViewModel.exportResult,
                            importResult = statsViewModel.importResult,
                            onSelectPeriod = statsViewModel::selectPeriod,
                            onPreviousMonth = statsViewModel::previousMonth,
                            onNextMonth = statsViewModel::nextMonth,
                            onSelectDate = statsViewModel::selectCalendarDate,
                            onExportCsv = { uri -> statsViewModel.exportToUri(uri, asMarkdown = false) },
                            onExportMarkdown = { uri -> statsViewModel.exportToUri(uri, asMarkdown = true) },
                            onExportBackupJson = statsViewModel::exportBackupJson,
                            onImportBackupJson = statsViewModel::importBackupJson
                        )
                    }

                    composable<SettingsRoute> {
                        val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
                        SettingsScreen(
                            settings = settings,
                            onWorkMinutesChange = settingsViewModel::setWorkMinutes,
                            onShortBreakMinutesChange = settingsViewModel::setShortBreakMinutes,
                            onLongBreakMinutesChange = settingsViewModel::setLongBreakMinutes,
                            onCyclesChange = settingsViewModel::setCyclesBeforeLongBreak,
                            onDailyGoalChange = settingsViewModel::setDailyGoalMinutes,
                            onLongBreakEnabledChange = settingsViewModel::setLongBreakEnabled,
                            onAutoStartBreakChange = settingsViewModel::setAutoStartBreak,
                            onAutoStartWorkChange = settingsViewModel::setAutoStartWork,
                            onKeepScreenOnChange = settingsViewModel::setKeepScreenOn,
                            onSoundEnabledChange = settingsViewModel::setSoundEnabled,
                            onVibrationEnabledChange = settingsViewModel::setVibrationEnabled,
                            onAmbientSoundChange = settingsViewModel::setAmbientSound,
                            onAmbientVolumeChange = settingsViewModel::setAmbientVolume,
                            onApplyPreset = settingsViewModel::applyPreset,
                            onThemeModeChange = settingsViewModel::setThemeMode,
                            onAccentPresetChange = settingsViewModel::setAccentPreset
                        )
                    }
                }
            }
        }
    }
}

private fun navigateToTab(navController: NavHostController, route: Any) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

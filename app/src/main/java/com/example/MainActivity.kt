package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.AlarmRingingActivity
import com.example.alarm.AlarmRingingStateHolder
import com.example.alarm.TimeToolsController
import com.example.data.AlarmEntity
import com.example.data.FriendEntity
import com.example.ui.WakePactViewModel
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AlarmEditorSheet
import com.example.ui.screens.AlarmsScreen
import com.example.ui.screens.BuddiesScreen
import com.example.ui.screens.ClockScreen
import com.example.ui.screens.FriendEditorSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StopwatchScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.screens.tools.ActiveTool
import com.example.ui.screens.tools.ToolsScreen
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.WakePactTheme
import com.example.util.TimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

enum class WakePactTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    ALARMS("alarms", "Alarms", Icons.Rounded.Alarm, Icons.Outlined.Alarm),
    CLOCK("clock", "Clock", Icons.Rounded.Schedule, Icons.Outlined.Schedule),
    STOPWATCH("stopwatch", "Stopwatch", Icons.Rounded.Timer, Icons.Outlined.Timer),
    TIMER("timer", "Timer", Icons.Rounded.HourglassTop, Icons.Outlined.HourglassEmpty),
    TOOLS("tools", "Tools", Icons.Rounded.GridView, Icons.Outlined.GridView),
    BUDDIES("buddies", "Buddies", Icons.Rounded.Group, Icons.Outlined.Group),
    ACTIVITY("activity", "Activity", Icons.Rounded.History, Icons.Outlined.History),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings);

    val isUtilityScreen: Boolean
        get() = this == BUDDIES || this == ACTIVITY || this == SETTINGS

    companion object {
        val bottomBarTabs: List<WakePactTab> = listOf(ALARMS, CLOCK, STOPWATCH, TIMER, TOOLS)
    }
}

class MainActivity : ComponentActivity() {

    private val viewModel: WakePactViewModel by viewModels()
    private val requestedTab = MutableStateFlow<WakePactTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeTabIntent(intent)
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingTab by requestedTab.collectAsStateWithLifecycle()
            WakePactTheme(themeMode = uiState.preferences.themeMode) {
                WakePactRoot(
                    viewModel = viewModel,
                    pendingTab = pendingTab,
                    onPendingTabConsumed = { requestedTab.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeTabIntent(intent)
    }

    private fun consumeTabIntent(intent: Intent?) {
        if (intent?.getStringExtra(TimeToolsController.EXTRA_OPEN_TAB) == TimeToolsController.TAB_TIMER) {
            requestedTab.value = WakePactTab.TIMER
            intent.removeExtra(TimeToolsController.EXTRA_OPEN_TAB)
        }
    }
}

@Composable
private fun WakePactRoot(
    viewModel: WakePactViewModel,
    pendingTab: WakePactTab?,
    onPendingTabConsumed: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val previewingToneId by viewModel.previewingToneId.collectAsStateWithLifecycle()
    val worldClockZones by viewModel.worldClockZones.collectAsStateWithLifecycle()
    val stopwatchState by viewModel.stopwatchState.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val calcHistory by viewModel.calcHistory.collectAsStateWithLifecycle()
    val calendarData by viewModel.calendarData.collectAsStateWithLifecycle()
    val exchangeState by viewModel.exchangeState.collectAsStateWithLifecycle()
    val ringingState by AlarmRingingStateHolder.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val semantic = LocalSemanticColors.current

    var currentTab by remember { mutableStateOf(WakePactTab.ALARMS) }
    var lastPrimaryTab by remember { mutableStateOf(WakePactTab.ALARMS) }
    var activeTool by remember { mutableStateOf<ActiveTool?>(null) }
    var showAlarmEditor by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<AlarmEntity?>(null) }
    var showFriendEditor by remember { mutableStateOf(false) }
    var editingFriend by remember { mutableStateOf<FriendEntity?>(null) }

    LaunchedEffect(pendingTab) {
        if (pendingTab != null) {
            if (!pendingTab.isUtilityScreen) {
                lastPrimaryTab = pendingTab
            }
            currentTab = pendingTab
            onPendingTabConsumed()
        }
    }

    val navigateTo: (WakePactTab) -> Unit = { tab ->
        if (tab == WakePactTab.TOOLS && currentTab == WakePactTab.TOOLS) {
            activeTool = null
        }
        if (!tab.isUtilityScreen) {
            lastPrimaryTab = tab
        }
        currentTab = tab
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshReadiness()
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshReadiness()
    }

    // Refresh live permission checks whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshReadiness()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back from utility/secondary tabs returns cleanly
    if (currentTab != WakePactTab.ALARMS) {
        BackHandler {
            currentTab = if (currentTab.isUtilityScreen) lastPrimaryTab else WakePactTab.ALARMS
        }
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val requestSmsPermission: () -> Unit = {
        smsPermLauncher.launch(Manifest.permission.SEND_SMS)
    }

    val triggerTestAlarmWithPrompt: (AlarmEntity?) -> Unit = { sourceAlarm ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.readiness.notificationsGranted) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.startTestAlarm(delaySeconds = 5L, graceSeconds = 20L, sourceAlarm = sourceAlarm)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CompactTopUtilityBar(
                    currentTab = currentTab,
                    showUtilityIcons = !useRail,
                    onBack = { currentTab = lastPrimaryTab },
                    onOpenBuddies = { navigateTo(WakePactTab.BUDDIES) },
                    onOpenActivity = { navigateTo(WakePactTab.ACTIVITY) },
                    onOpenSettings = { navigateTo(WakePactTab.SETTINGS) },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        WakePactTab.bottomBarTabs.forEach { tab ->
                            val selected = currentTab == tab
                            val showActiveDot = (tab == WakePactTab.STOPWATCH && stopwatchState.isRunning) ||
                                (tab == WakePactTab.TIMER && (timerState.isRunning || timerState.isFinishedRinging))
                            val dotColor = if (tab == WakePactTab.TIMER && timerState.isFinishedRinging) {
                                MaterialTheme.colorScheme.error
                            } else {
                                semantic.awake
                            }

                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showActiveDot) {
                                                Badge(
                                                    containerColor = dotColor,
                                                    modifier = Modifier.size(8.dp),
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (currentTab) {
                    WakePactTab.ALARMS -> {
                        FloatingActionButton(
                            onClick = {
                                editingAlarm = null
                                showAlarmEditor = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_alarm"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "New alarm")
                        }
                    }
                    WakePactTab.BUDDIES -> {
                        FloatingActionButton(
                            onClick = {
                                editingFriend = null
                                showFriendEditor = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_buddy"),
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = "Add trusted buddy")
                        }
                    }
                    else -> Unit
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        Spacer(modifier = Modifier.padding(top = 8.dp))
                        WakePactTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val showActiveDot = (tab == WakePactTab.STOPWATCH && stopwatchState.isRunning) ||
                                (tab == WakePactTab.TIMER && (timerState.isRunning || timerState.isFinishedRinging))
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showActiveDot) {
                                                Badge(
                                                    containerColor = if (tab == WakePactTab.TIMER && timerState.isFinishedRinging) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        semantic.awake
                                                    },
                                                    modifier = Modifier.size(8.dp),
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                    ) {
                        val activeRing = ringingState
                        val showTimerBanner = timerState.isFinishedRinging && currentTab != WakePactTab.TIMER
                        val hasTopBanner = activeRing != null || showTimerBanner

                        // Active alarm ringing banner if user navigated back to main app
                        if (activeRing != null) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = innerPadding.calculateTopPadding() + 8.dp,
                                    )
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(context, AlarmRingingActivity::class.java).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                                }
                                            )
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = "${activeRing.alarmLabel} ringing · ${TimeUtils.formatSecondsCountdown(activeRing.remainingSeconds)} left — Tap to open",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }

                        // Finished timer banner visible on any other tab
                        if (showTimerBanner) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (activeRing != null) 8.dp else innerPadding.calculateTopPadding() + 8.dp,
                                    )
                                    .clickable { navigateTo(WakePactTab.TIMER) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HourglassTop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = "Timer finished!",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = viewModel::dismissTimerAlert,
                                        modifier = Modifier.testTag("timer_banner_dismiss_button"),
                                    ) {
                                        Text(
                                            text = "Dismiss",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        val screenPadding = PaddingValues(
                            top = if (hasTopBanner) 0.dp else innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding(),
                        )

                        when (currentTab) {
                            WakePactTab.ALARMS -> {
                                AlarmsScreen(
                                    uiState = uiState,
                                    onCreateAlarm = {
                                        editingAlarm = null
                                        showAlarmEditor = true
                                    },
                                    onEditAlarm = { alarm ->
                                        editingAlarm = alarm
                                        showAlarmEditor = true
                                    },
                                    onToggleAlarm = viewModel::toggleAlarm,
                                    onDeleteAlarm = viewModel::deleteAlarm,
                                    onStartTestAlarm = triggerTestAlarmWithPrompt,
                                    onCancelTestAlarm = viewModel::cancelTestAlarm,
                                    onOpenBuddies = { navigateTo(WakePactTab.BUDDIES) },
                                    onOpenSettings = { navigateTo(WakePactTab.SETTINGS) },
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.CLOCK -> {
                                ClockScreen(
                                    worldClockZones = worldClockZones,
                                    use24HourFormat = uiState.preferences.use24HourFormat,
                                    onAddZone = viewModel::addWorldClockZone,
                                    onRemoveZone = viewModel::removeWorldClockZone,
                                    onResetZones = viewModel::resetWorldClockDefaults,
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.STOPWATCH -> {
                                StopwatchScreen(
                                    state = stopwatchState,
                                    onStartOrResume = viewModel::startOrResumeStopwatch,
                                    onPause = viewModel::pauseStopwatch,
                                    onLap = viewModel::recordLap,
                                    onReset = viewModel::resetStopwatch,
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.TIMER -> {
                                TimerScreen(
                                    state = timerState,
                                    use24HourFormat = uiState.preferences.use24HourFormat,
                                    onSelectDuration = viewModel::setTimerDuration,
                                    onSelectTone = viewModel::setTimerTone,
                                    onStartOrResume = viewModel::startOrResumeTimer,
                                    onPause = viewModel::pauseTimer,
                                    onReset = viewModel::resetTimer,
                                    onAddOneMinute = viewModel::addOneMinuteToTimer,
                                    onDismissAlert = viewModel::dismissTimerAlert,
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.TOOLS -> {
                                ToolsScreen(
                                    activeTool = activeTool,
                                    onSelectTool = { activeTool = it },
                                    calendarData = calendarData,
                                    onAddCalendarNote = viewModel::addCalendarNote,
                                    onDeleteCalendarNote = viewModel::deleteCalendarNote,
                                    onImportCalendarJson = viewModel::importCalendarJson,
                                    onExportCalendarJson = viewModel::exportCalendarJson,
                                    calcHistory = calcHistory,
                                    onSaveCalculation = viewModel::saveCalculation,
                                    onClearCalcHistory = viewModel::clearCalcHistory,
                                    exchangeState = exchangeState,
                                    onRefreshExchangeRates = viewModel::refreshExchangeRates,
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.BUDDIES -> {
                                BuddiesScreen(
                                    uiState = uiState,
                                    onAddFriend = {
                                        editingFriend = null
                                        showFriendEditor = true
                                    },
                                    onEditFriend = { friend ->
                                        editingFriend = friend
                                        showFriendEditor = true
                                    },
                                    onSetPrimary = viewModel::setPrimaryFriend,
                                    onDeleteFriend = viewModel::deleteFriend,
                                    onSendTestSms = viewModel::sendTestSmsToFriend,
                                    onOpenSettings = { navigateTo(WakePactTab.SETTINGS) },
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.ACTIVITY -> {
                                ActivityScreen(
                                    uiState = uiState,
                                    onClearLogs = viewModel::clearLogs,
                                    contentPadding = screenPadding,
                                )
                            }
                            WakePactTab.SETTINGS -> {
                                SettingsScreen(
                                    uiState = uiState,
                                    serverHealth = serverHealth,
                                    onRequestNotifications = requestNotifications,
                                    onRequestSmsPermission = requestSmsPermission,
                                    onUpdateSmsApiBaseUrl = viewModel::updateSmsApiBaseUrl,
                                    onCheckServerHealth = viewModel::checkServerHealth,
                                    onUpdateDefaultMessage = viewModel::updateDefaultMessage,
                                    onUpdateAllClearMessage = viewModel::updateAllClearMessage,
                                    onUpdateDefaultGrace = viewModel::updateDefaultGraceMinutes,
                                    onUpdateDefaultChallenge = viewModel::updateDefaultChallenge,
                                    onUpdateUse24Hour = viewModel::updateUse24HourFormat,
                                    onUpdateThemeMode = viewModel::updateThemeMode,
                                    contentPadding = screenPadding,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAlarmEditor) {
        AlarmEditorSheet(
            existingAlarm = editingAlarm,
            friends = uiState.friends,
            preferences = uiState.preferences,
            previewingToneId = previewingToneId,
            onPreviewTone = viewModel::previewTone,
            onStopTonePreview = viewModel::stopTonePreview,
            onImportCustomTone = viewModel::importCustomTone,
            onDismiss = {
                viewModel.stopTonePreview()
                showAlarmEditor = false
            },
            onSave = { saved ->
                viewModel.stopTonePreview()
                showAlarmEditor = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.readiness.notificationsGranted) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                viewModel.saveAlarm(saved)
            },
            onQuickAddFriend = {
                viewModel.stopTonePreview()
                showAlarmEditor = false
                editingFriend = null
                showFriendEditor = true
            },
        )
    }

    if (showFriendEditor) {
        FriendEditorSheet(
            existingFriend = editingFriend,
            onDismiss = { showFriendEditor = false },
            onSave = { saved ->
                showFriendEditor = false
                viewModel.saveFriend(saved)
            },
        )
    }
}

@Composable
private fun CompactTopUtilityBar(
    currentTab: WakePactTab,
    showUtilityIcons: Boolean,
    onBack: () -> Unit,
    onOpenBuddies: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showUtilityIcons && currentTab.isUtilityScreen) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(12.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (currentTab == WakePactTab.ALARMS) {
                        AppInfo.APP_NAME
                    } else {
                        "${AppInfo.APP_NAME} · ${currentTab.label}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Created by ${AppInfo.APP_CREATOR}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("header_creator_credit"),
                )
            }

            if (showUtilityIcons) {
                IconButton(
                    onClick = onOpenBuddies,
                    modifier = Modifier.testTag("top_nav_buddies"),
                ) {
                    Icon(
                        imageVector = if (currentTab == WakePactTab.BUDDIES) Icons.Rounded.Group else Icons.Outlined.Group,
                        contentDescription = "Trusted buddies",
                        tint = if (currentTab == WakePactTab.BUDDIES) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                IconButton(
                    onClick = onOpenActivity,
                    modifier = Modifier.testTag("top_nav_activity"),
                ) {
                    Icon(
                        imageVector = if (currentTab == WakePactTab.ACTIVITY) Icons.Rounded.History else Icons.Outlined.History,
                        contentDescription = "Activity log",
                        tint = if (currentTab == WakePactTab.ACTIVITY) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("top_nav_settings"),
                ) {
                    Icon(
                        imageVector = if (currentTab == WakePactTab.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = if (currentTab == WakePactTab.SETTINGS) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

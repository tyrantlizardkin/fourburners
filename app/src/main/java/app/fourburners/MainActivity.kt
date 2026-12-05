package app.fourburners

import app.fourburners.ui.motion.*
import app.fourburners.ui.gestures.HoldEndButton
import app.fourburners.ui.gestures.LocalGestureEnabled
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.core.view.WindowCompat
import app.fourburners.model.Kind
import app.fourburners.ui.theme.Background
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.LifecycleEventObserver
import app.fourburners.ui.theme.LocalReduceMotion
import app.fourburners.ui.theme.Motion
import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.WindowManager
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fourburners.alarm.RingingService
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Status
import app.fourburners.format.Times
import app.fourburners.ui.*
import app.fourburners.ui.screens.*
import app.fourburners.ui.theme.FourBurnersTheme
import app.fourburners.ui.theme.MotionProvider
import kotlinx.coroutines.CancellationException
import app.fourburners.ui.live.VolumeKey
import app.fourburners.ui.live.VolumeKeyCapture
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: AppViewModel
    private var receiverRegistered = false
    private var permissionRevision by mutableIntStateOf(0)
    private val volumeKeys = VolumeKeyCapture()
    private var liveOverlayOpen = false
    private val timeChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            permissionRevision++
            fourBurners.controller.refresh(forceSync = true)
            viewModel.tick()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_FourBurners)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val app = fourBurners
        viewModel = ViewModelProvider(this, viewModelFactory {
            initializer { AppViewModel(app.controller, app.settings, app.savedMeals) }
        })[AppViewModel::class.java]
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val tickingState = viewModel.state.collectAsStateWithLifecycle()
            val state by remember { derivedStateOf { tickingState.value.copy(nowMs = 0L) } }
            val clock = remember { derivedStateOf { tickingState.value.nowMs } }
            val settings by app.settings.data.collectAsStateWithLifecycle()
            val savedMeals by viewModel.savedMeals.collectAsStateWithLifecycle()
            var showAdjust by remember { mutableStateOf(false) }
            var confirmEnd by remember { mutableStateOf(false) }
            var gesturesEnabled by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
            var peekRecipeId by remember { mutableStateOf<String?>(null) }
            var lastPeekRecipeId by remember { mutableStateOf<String?>(null) }
            SideEffect { if (peekRecipeId != null) lastPeekRecipeId = peekRecipeId }
            BackHandler(enabled = peekRecipeId != null) { peekRecipeId = null }
            var rejectionRevision by remember { mutableIntStateOf(0) }
            val haptic = rememberHaptics()
            LaunchedEffect(viewModel, haptic) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    viewModel.hapticEvents.collect { event ->
                        haptic(event)
                        if (event == HapticEvent.REJECT) rejectionRevision++
                    }
                }
            }
            DisposableEffect(lifecycle) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) gesturesEnabled = true
                    if (event == Lifecycle.Event.ON_PAUSE) { gesturesEnabled = false; peekRecipeId = null }
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }
            val endSession = {
                confirmEnd = false; showAdjust = false; peekRecipeId = null
                viewModel.onSessionFinished()
                RingingService.reconcile(this@MainActivity)
            }
            var showGallery by remember { mutableStateOf(false) }
            var backProgress by remember { mutableFloatStateOf(0f) }
            SideEffect { liveOverlayOpen = showAdjust || confirmEnd || peekRecipeId != null }
            LaunchedEffect(state.screen, settings.volumeButtons) {
                if (state.screen == Screen.Live) viewModel.onLiveVisible()
            }
            val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                permissionRevision++
            }
            val toggleClock = { app.settings.update { it.copy(showClockTimes = !it.showClockTimes) } }
            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (isActive) { viewModel.tick(); delay(1000L) }
                }
            }
            LaunchedEffect(state.session) {
                RingingService.reconcile(this@MainActivity)
            }
            LaunchedEffect(state.session?.startedAtMs, settings.notificationPrompted) {
                if (state.session != null && !settings.notificationPrompted) {
                    app.settings.update { it.copy(notificationPrompted = true) }
                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            DisposableEffect(state.screen) {
                if (state.screen == Screen.Live) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            // Re-read after permission results and lifecycle ticks, including changes in system settings.
            val notificationsAllowed = remember(permissionRevision, state.session, state.screen) {
                getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
                    getSystemService(NotificationManager::class.java).getNotificationChannel("timers")?.importance != NotificationManager.IMPORTANCE_NONE
            }
            val exactAllowed = app.alarms.exactAllowed()
            val warning = when {
                !notificationsAllowed -> "Notifications are off. Timers will only alert while this screen is open."
                !exactAllowed -> "Exact alarms are off. Timers will only ring while this screen is open."
                else -> null
            }
            val allow = {
                val intent = if (!notificationsAllowed) Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
                else if (Build.VERSION.SDK_INT >= 31) Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                else Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                startActivity(intent)
            }
            MotionProvider(settings.reduceMotion) { FourBurnersTheme {
                CompositionLocalProvider(LocalGestureEnabled provides gesturesEnabled) {
                val liveStep = state.session?.let { session ->
                    session.plan.steps.firstOrNull { it.kind == Kind.ACTIVE && !it.interrupt && session.steps[it.id]?.status == Status.RUNNING }
                        ?: session.plan.steps.firstOrNull { it.kind == Kind.ACTIVE && session.steps[it.id]?.status == Status.RUNNING }
                }
                val statusColor = if (state.screen == Screen.Live && liveStep != null)
                    recipeColor(requireNotNull(state.session), liveStep.recipe) else Background
                val statusFill by animateColorAsState(statusColor,
                    if (LocalReduceMotion.current) Motion.reduced() else Motion.fadeIn(), label = "Live status bar")
                val statusHeight = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = statusColor != Background
                }
                Scaffold { innerPadding ->
                    if (state.showSaveMealPrompt) state.session?.let { completed ->
                        SaveMealDialog(completed.startedAtMs, mealName(completed.plan), state.mealError,
                            onSave = { name, note -> viewModel.saveCompletedMeal(name, note) },
                            onDiscard = { viewModel.discardCompleted() }, onDismiss = { viewModel.dismissSaveMeal() })
                    }
                    if (state.confirmReplacement) {
                        AlertDialog(onDismissRequest = { viewModel.cancelImport() },
                            title = { Text("Replace current cook?") },
                            text = {
                                val cook = state.session
                                val elapsed = cook?.let { Times.offset(SessionEngine.elapsedSec(it, clock.value)) } ?: "0:00"
                                val planned = cook?.let { Times.offset(((CookingTimes.plannedSec(it.plan) + 30) / 60) * 60) } ?: "0:00"
                                Text("A cook is in progress ($elapsed of $planned). Replace it?")
                            },
                            confirmButton = { MotionTextButton(onClick = { viewModel.replaceCooking() }) { Text("Replace") } },
                            dismissButton = { MotionTextButton(onClick = { viewModel.cancelImport() }) { Text("Keep") } })
                    }
                    if (state.showStalePrompt) {
                        AlertDialog(onDismissRequest = { viewModel.keepStaleSession() },
                            title = { Text("Resume this cook?") },
                            text = { Text("This cook is more than 12 hours old or starts in the future.") },
                            confirmButton = { MotionTextButton(onClick = { viewModel.keepStaleSession() }) { Text("Keep") } },
                            dismissButton = { MotionTextButton(onClick = { viewModel.onSessionFinished() }) { Text("Discard") } })
                    }
                    if (confirmEnd) {
                        AlertDialog(onDismissRequest = { confirmEnd = false }, title = { Text("End session?") },
                            text = { Text("Ends the cook and cancels all timers.") },
                            confirmButton = { MotionTextButton(onClick = {
                                haptic(HapticEvent.END)
                                endSession()
                            }) { Text("End session") } },
                            dismissButton = { MotionTextButton(onClick = { confirmEnd = false }) { Text("Keep cooking") } })
                    }
                    if (showAdjust) {
                        AdjustSheet(settings.showClockTimes, toggleClock,
                            settings.volumeButtons, { app.settings.update { it.copy(volumeButtons = !it.volumeButtons) } },
                            settings.reduceMotion, { app.settings.update { it.copy(reduceMotion = !it.reduceMotion) } },
                            onEnd = endSession, onAccessibleEnd = { confirmEnd = true }, onDismiss = { showAdjust = false },
                            onSavedMeals = { viewModel.openSavedMeals() })
                    }
                    state.timerSheet?.let { sheet ->
                        val stepId = sheet.stepId
                        state.session?.let { session ->
                            val step = session.plan.steps.firstOrNull { it.id == stepId }
                            if (step != null) {
                                val endMs = SessionEngine.endMs(session, step)
                                key(permissionRevision) { TimerSheet(
                                    stepTitle = step.title, timerLabel = step.timerLabel,
                                    endMs = endMs, showClockTimes = settings.showClockTimes, clock = clock,
                                    recipeName = session.plan.recipes.firstOrNull { it.id == step.recipe }?.name,
                                    onOpenRecipe = { viewModel.openTimerRecipe() },
                                    onExtend = { sec -> viewModel.adjustTimer(sec) },
                                    onDismiss = { viewModel.dismissTimerSheet() }) }
                            }
                        }
                    }
                    LaunchedEffect(state.screen) {
                        peekRecipeId = null
                        if (state.screen != Screen.Live) { showAdjust = false; confirmEnd = false }
                    }
                    PredictiveBackHandler(enabled = state.screen is Screen.Recipe || state.screen is Screen.SavedMeal || state.screen == Screen.SavedMeals ||
                        state.screen in listOf(Screen.Import, Screen.Schedule, Screen.Kitchen, Screen.Debug)) { events ->
                        try {
                            events.collect { backProgress = it.progress }
                        } catch (_: CancellationException) {
                            backProgress = 0f
                            return@PredictiveBackHandler
                        }
                        backProgress = 0f
                        if (state.screen is Screen.Recipe) viewModel.closeRecipe()
                        else if (state.screen is Screen.SavedMeal) viewModel.openSavedMeals()
                        else if (state.screen == Screen.SavedMeals) viewModel.returnToCook()
                        else if (state.screen == Screen.Import) viewModel.cancelImport() else {
                            viewModel.tick()
                            viewModel.navigate(if (state.session?.steps?.values?.all { it.status == Status.DONE } == true) Screen.Done else Screen.Live)
                        }
                    }
                    // Recreate clock labels after a system time/zone change, even when the session is unchanged.
                    CompositionLocalProvider(LocalRejectionRevision provides rejectionRevision) {
                    key(permissionRevision) { Box(Modifier.fillMaxSize().drawBehind { drawRect(statusFill, size = Size(size.width, statusHeight)) }.padding(innerPadding)) {
                        DebugGalleryHost(showGallery, onClose = { showGallery = false }) {
                        MotionNavigation(state.screen, backProgress) { screen -> when (screen) {
                            is Screen.Recipe -> {
                                val preview = screen.from == Screen.Import
                                val savedRoute = screen.from as? Screen.SavedMeal
                                val archived = savedRoute?.let { route -> savedMeals.firstOrNull { it.id == route.id } }
                                val cook = if (preview || savedRoute != null) null else state.session
                                (if (preview) state.plan else archived?.session?.plan ?: cook?.plan)?.let { plan ->
                                    val id = screen.recipeId
                                    RecipeScreen(plan = plan, recipeId = id, session = cook, clock = clock,
                                        chosenServings = when {
                                            preview -> state.previewScales[id]
                                            savedRoute != null -> state.referenceScales[id]
                                            else -> settings.scales[id]
                                        },
                                        gramsMode = settings.gramsMode, trackProgress = settings.trackProgress,
                                        showClockTimes = settings.showClockTimes,
                                        backLabel = when {
                                            preview -> "‹ Plan"
                                            savedRoute != null -> "‹ Saved meal"
                                            cook?.steps?.values?.all { it.status == Status.DONE } == true -> "‹ Back"
                                            screen.from == Screen.Schedule -> "‹ Full schedule"
                                            else -> "‹ Live"
                                        },
                                        onBack = { viewModel.closeRecipe() },
                                        onStepServings = { viewModel.stepServings(id, it) },
                                        onResetServings = { viewModel.resetServings(id) },
                                        onGramsMode = { grams -> app.settings.update { it.copy(gramsMode = grams) } },
                                        onTrackProgress = { track -> app.settings.update { it.copy(trackProgress = track) } })
                                }
                            }
                            Screen.SavedMeals -> SavedMealsScreen(savedMeals, state.mealError,
                                onBack = { viewModel.returnToCook() }, onOpen = { viewModel.openSavedMeal(it) })
                            is Screen.SavedMeal -> savedMeals.firstOrNull { it.id == screen.id }?.let { meal ->
                                SavedMealScreen(meal, state.mealError, onBack = { viewModel.openSavedMeals() },
                                    onOpenRecipe = { viewModel.openRecipe(it) },
                                    onCookAgain = { viewModel.cookSavedMeal(meal.id) },
                                    onDelete = { viewModel.deleteSavedMeal(meal.id) })
                            }
                            Screen.Kitchen -> state.session?.let {
                                KitchenScreen(it, clock, settings.showClockTimes, onBack = { viewModel.navigate(Screen.Live) })
                            }
                            Screen.Empty -> Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) { EmptyScreen(onPastePlan = { pastePlan() }, onLoadSample = { viewModel.loadSample(this@MainActivity) },
                                    onSavedMeals = { viewModel.openSavedMeals() },
                                    onGallery = if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) ({ showGallery = true }) else null) }
                                if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                                    MotionTextButton(onClick = {
                                        viewModel.loadSample(this@MainActivity); viewModel.startCooking(); viewModel.showDebug()
                                    }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Debug sample") }
                                }
                            }
                            Screen.Import -> ImportScreen(plan = state.plan, errors = state.errors,
                                onStartCooking = { viewModel.startCooking() }, onCancel = { viewModel.cancelImport() },
                                onPasteCorrected = { pastePlan() }, nowMs = clock.value, receivedText = state.receivedText,
                                showClockTimes = settings.showClockTimes, onToggleClockTimes = toggleClock,
                                onOpenRecipe = { viewModel.openRecipe(it) },
                                onSaveMeal = { viewModel.saveImportedMeal() }, mealError = state.mealError)
                            Screen.Live -> state.session?.let { session ->
                                LiveScreen(session, 0L, onDone = { viewModel.done(it) },
                                    onStartEarly = { viewModel.startEarly() }, onExtend = { id, sec -> viewModel.extend(id, sec) },
                                    onAcknowledge = { viewModel.acknowledge(it) }, onUndo = { viewModel.undo() },
                                    onViewSchedule = { viewModel.navigate(Screen.Schedule) },
                                    showClockTimes = settings.showClockTimes, onToggleClockTimes = toggleClock,
                                    onAdjust = { showAdjust = true }, permissionWarning = warning, onAllow = allow, clock = clock,
                                    onKitchen = { viewModel.navigate(Screen.Kitchen) }, onOpenRecipe = { viewModel.openRecipe(it) },
                                    volumeHintUntilMs = state.volumeHintUntilMs,
                                    onTimerRowTap = { viewModel.openTimerSheet(it) },
                                    onPeekRecipe = { peekRecipeId = it })
                            }
                            Screen.Schedule -> state.session?.let {
                                ScheduleScreen(it, 0L, onBack = { viewModel.navigate(Screen.Live) }, showClockTimes = settings.showClockTimes,
                                    onOpenRecipe = { id -> viewModel.openRecipe(id) }, clock = clock)
                            }
                            Screen.Done -> state.session?.let { completed -> key(permissionRevision) {
                                DoneScreen(completed, onClose = { viewModel.requestCloseCompleted() },
                                    showClockTimes = settings.showClockTimes, onOpenRecipe = { viewModel.openRecipe(it) },
                                    onSavedMeals = { viewModel.openSavedMeals() })
                            } }
                            Screen.Debug -> state.session?.let {
                                DebugScreen(it, clock.value, onDone = { id -> viewModel.done(id) }, onBack = { viewModel.navigate(Screen.Live) })
                            }
                        }
                    } }
                        val reduced = LocalReduceMotion.current
                        val peekDistance = with(LocalDensity.current) { 32.dp.roundToPx() }
                        AnimatedVisibility(visible = peekRecipeId != null && state.screen == Screen.Live,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.5f),
                            enter = Motion.enter(reduced, peekDistance), exit = Motion.exit(reduced, peekDistance)) {
                            val recipeId = lastPeekRecipeId
                            val cook = state.session
                            if (recipeId != null && cook != null) Surface(shape = MaterialTheme.shapes.extraLarge) {
                                RecipeScreen(cook.plan, recipeId, cook, clock, settings.scales[recipeId],
                                    settings.gramsMode, settings.trackProgress, settings.showClockTimes,
                                    backLabel = "Open recipe card", onBack = { peekRecipeId = null; viewModel.openRecipe(recipeId) },
                                    onStepServings = { viewModel.stepServings(recipeId, it) },
                                    onResetServings = { viewModel.resetServings(recipeId) },
                                    onGramsMode = { grams -> app.settings.update { it.copy(gramsMode = grams) } },
                                    onTrackProgress = { track -> app.settings.update { it.copy(trackProgress = track) } })
                            }
                        }
                    } } }
                }
            } } }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun AdjustSheet(showClockTimes: Boolean, toggleClock: () -> Unit,
        showVolumeButtons: Boolean, toggleVolumeButtons: () -> Unit,
        reduceMotion: Boolean, toggleReduceMotion: () -> Unit,
        onEnd: () -> Unit, onAccessibleEnd: () -> Unit, onDismiss: () -> Unit, onSavedMeals: () -> Unit) {
        MotionBottomSheet(onDismissRequest = onDismiss) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Adjust", style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Show clock times", modifier = Modifier.padding(top = 16.dp))
                    MotionSwitch(checked = showClockTimes, onCheckedChange = { toggleClock() })
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Use volume buttons", modifier = Modifier.padding(top = 16.dp))
                    MotionSwitch(checked = showVolumeButtons, onCheckedChange = { toggleVolumeButtons() })
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Reduce motion", modifier = Modifier.padding(top = 16.dp))
                    MotionSwitch(checked = reduceMotion, onCheckedChange = { toggleReduceMotion() })
                }
                HoldEndButton(onEnd = onEnd, onAccessibleEnd = onAccessibleEnd)
                Text("Ends the cook and cancels all timers.")
                MotionTextButton(onClick = onSavedMeals, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Saved meals") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        permissionRevision++
        fourBurners.visible = true
        fourBurners.controller.refresh(forceSync = true)
        viewModel.tick()
        RingingService.reconcile(this)
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(this, timeChanges, IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }
    override fun onStop() {
        volumeKeys.clear()
        fourBurners.visible = false
        fourBurners.notifications.update(fourBurners.controller.session.value, System.currentTimeMillis())
        if (receiverRegistered) { unregisterReceiver(timeChanges); receiverRegistered = false }
        super.onStop()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        handleVolumeKey(event, isDown = true) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        handleVolumeKey(event, isDown = false) || super.onKeyUp(keyCode, event)

    private fun handleVolumeKey(event: KeyEvent, isDown: Boolean): Boolean {
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeKey.DOWN
            KeyEvent.KEYCODE_VOLUME_UP -> VolumeKey.UP
            else -> return false
        }
        val enabled = ::viewModel.isInitialized && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            !liveOverlayOpen && viewModel.volumeInputEnabled
        return volumeKeys.handle(key, isDown, event.repeatCount, enabled) { viewModel.volumePress(it) }
    }

    private fun pastePlan() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (text.isNullOrBlank()) Toast.makeText(this, "Copy a cook plan, then tap Paste plan.", Toast.LENGTH_LONG).show()
        else viewModel.importText(text)
    }
    private fun handleIntent(intent: Intent?) {
        when {
            intent?.action == Intent.ACTION_SEND && intent.type == "text/plain" -> {
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let { viewModel.importText(it) }
                intent.removeExtra(Intent.EXTRA_TEXT)
            }
            intent?.action == Intent.ACTION_VIEW -> {
                viewModel.importText(ImportLink.parse(intent.dataString.orEmpty()) ?: "The cookplan link could not be decoded.")
                intent.data = null
            }
            intent?.action == "app.fourburners.OPEN_LIVE" && viewModel.state.value.session != null -> viewModel.cancelImport()
        }
    }
}

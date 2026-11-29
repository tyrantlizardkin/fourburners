package app.fourburners

import android.content.Intent
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import app.fourburners.data.SessionStore
import app.fourburners.ui.AppViewModel
import app.fourburners.ui.Screen
import app.fourburners.ui.CookingTimes
import app.fourburners.engine.SessionEngine
import app.fourburners.ui.screens.formatTime
import app.fourburners.ui.screens.DoneScreen
import app.fourburners.ui.screens.EmptyScreen
import app.fourburners.ui.screens.ImportScreen
import app.fourburners.ui.screens.LiveScreen
import app.fourburners.ui.screens.ScheduleScreen
import app.fourburners.ui.theme.FourBurnersTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this, viewModelFactory {
            initializer { AppViewModel(SessionStore(applicationContext)) }
        })[AppViewModel::class.java]
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (isActive) {
                        viewModel.tick()
                        delay(1000L)
                    }
                }
            }
            FourBurnersTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    if (state.confirmReplacement) {
                        state.session?.let { session ->
                            AlertDialog(
                                onDismissRequest = { viewModel.cancelImport() },
                                title = { Text("Replace current cook?") },
                                text = {
                                    Text("A cook is in progress (${formatTime(SessionEngine.elapsedSec(session, state.nowMs))} of ${formatTime(CookingTimes.plannedSec(session.plan))}). Replace it?")
                                },
                                confirmButton = {
                                    TextButton(onClick = { viewModel.replaceCooking() }) { Text("Replace") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { viewModel.cancelImport() }) { Text("Keep") }
                                },
                            )
                        }
                    }
                    BackHandler(enabled = state.screen == Screen.Schedule || state.screen == Screen.Import) {
                        if (state.screen == Screen.Import) viewModel.cancelImport()
                        else viewModel.navigate(Screen.Live)
                    }
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (state.screen) {
                            Screen.Empty -> EmptyScreen(
                                onPastePlan = { pastePlan() },
                                onLoadSample = { viewModel.loadSample(this@MainActivity) },
                            )
                            Screen.Import -> ImportScreen(
                                plan = state.plan,
                                errors = state.errors,
                                onStartCooking = { viewModel.startCooking() },
                                onCancel = { viewModel.cancelImport() },
                                onPasteCorrected = { pastePlan() },
                            )
                            Screen.Live -> state.session?.let { session ->
                                LiveScreen(
                                    session = session,
                                    nowMs = state.nowMs,
                                    onDone = { viewModel.done(it) },
                                    onStartEarly = { viewModel.startEarly() },
                                    onExtend = { id, sec -> viewModel.extend(id, sec) },
                                    onAcknowledge = { viewModel.acknowledge(it) },
                                    onUndo = { viewModel.undo() },
                                    onViewSchedule = { viewModel.navigate(Screen.Schedule) },
                                )
                            }
                            Screen.Schedule -> state.session?.let { session ->
                                ScheduleScreen(
                                    session = session,
                                    nowMs = state.nowMs,
                                    onBack = { viewModel.navigate(Screen.Live) },
                                )
                            }
                            Screen.Done -> {
                                val doneSession = state.session
                                if (doneSession != null) {
                                    DoneScreen(
                                        session = doneSession,
                                        onClose = {
                                            viewModel.onSessionFinished()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun pastePlan() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (text.isNullOrBlank()) {
            Toast.makeText(this, "Copy a cook plan, then tap Paste plan.", Toast.LENGTH_LONG).show()
        } else {
            viewModel.importText(text)
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            text?.let { viewModel.importText(it) }
            intent.removeExtra(Intent.EXTRA_TEXT)
        }
    }
}

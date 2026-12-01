package app.fourburners.ui

import androidx.lifecycle.ViewModel
import app.fourburners.data.SessionRepository
import app.fourburners.data.SessionController
import app.fourburners.data.Settings
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Plan
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.parse.ParseResult
import app.fourburners.parse.PlanError
import app.fourburners.parse.PlanParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface Screen {
    object Empty : Screen
    object Import : Screen
    object Live : Screen
    object Schedule : Screen
    object Done : Screen
    object Debug : Screen
}

data class UiState(
    val screen: Screen = Screen.Empty,
    val plan: Plan? = null,
    val errors: List<PlanError> = emptyList(),
    val session: Session? = null,
    val nowMs: Long = 0L,
    val confirmReplacement: Boolean = false,
    val receivedText: String = "",
    val showStalePrompt: Boolean = false,
)

class AppViewModel(
    val controller: SessionController,
    val settings: Settings? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    constructor(store: SessionRepository, clock: () -> Long = System::currentTimeMillis) :
        this(SessionController(store, clock = clock), null, clock)
    private val _state = MutableStateFlow(UiState(nowMs = clock()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        controller.session.value?.let { acceptSession(it, _state.value.nowMs) }
        _state.update { it.copy(showStalePrompt = controller.stale) }
    }

    /** Also called immediately on resume, catching up events that happened while stopped. */
    fun tick() {
        val nowMs = clock()
        controller.refresh()
        val session = controller.session.value
        if (session == null) _state.update { it.copy(nowMs = nowMs) }
        else acceptSession(session, nowMs)
    }

    fun onSessionFinished() {
        controller.end()
        settings?.clearScales()
        _state.value = UiState(nowMs = clock())
    }

    fun importText(text: String) {
        when (val result = PlanParser.parse(text)) {
            is ParseResult.Ok -> _state.update {
                it.copy(plan = result.plan, errors = emptyList(), screen = Screen.Import, confirmReplacement = false, receivedText = text)
            }
            is ParseResult.Failed -> _state.update {
                it.copy(plan = null, errors = result.errors, screen = Screen.Import, confirmReplacement = false, receivedText = text)
            }
        }
    }

    fun cancelImport() {
        tick()
        _state.update {
            it.copy(plan = null, errors = emptyList(), screen = screenFor(it.session), confirmReplacement = false)
        }
    }

    fun loadSample(context: android.content.Context) {
        importText(context.assets.open("sample-plan.json").bufferedReader().use { it.readText() })
    }

    fun startCooking() {
        if (_state.value.plan == null) return
        tick()
        val session = _state.value.session
        if (session != null && !finished(session)) {
            _state.update { it.copy(confirmReplacement = true) }
            return
        }
        startImportedPlan()
    }

    fun replaceCooking() {
        if (_state.value.confirmReplacement) startImportedPlan()
    }

    private fun startImportedPlan() {
        val plan = _state.value.plan ?: return
        val nowMs = clock()
        settings?.clearScales()
        controller.start(plan)
        acceptSession(requireNotNull(controller.session.value), nowMs, resetRoute = true)
        _state.update { it.copy(plan = null, errors = emptyList(), confirmReplacement = false) }
    }

    fun done(stepId: String) = act { session, now -> SessionEngine.done(session, stepId, now) }
    fun startEarly() = act(SessionEngine::startEarly)
    fun extend(stepId: String, sec: Int) = act { session, now -> SessionEngine.extend(session, stepId, sec, now) }
    fun acknowledge(stepId: String) = act { session, now -> SessionEngine.acknowledge(session, stepId, now) }
    fun undo() = act(SessionEngine::undo)

    private fun act(action: (Session, Long) -> Session) {
        if (controller.session.value == null) return
        val nowMs = clock()
        controller.act(action)
        acceptSession(requireNotNull(controller.session.value), nowMs)
    }

    private fun acceptSession(session: Session, nowMs: Long, resetRoute: Boolean = false) {
        val advanced = SessionEngine.advance(session, nowMs)
        _state.update { previous ->
            val screen = when {
                resetRoute -> screenFor(advanced)
                previous.screen == Screen.Import -> Screen.Import
                previous.screen == Screen.Debug -> Screen.Debug
                finished(advanced) -> Screen.Done
                previous.screen == Screen.Schedule -> Screen.Schedule
                else -> Screen.Live
            }
            previous.copy(session = advanced, nowMs = nowMs, screen = screen)
        }
    }

    private fun finished(session: Session) = session.steps.values.all { it.status == Status.DONE }
    private fun screenFor(session: Session?): Screen = when {
        session == null -> Screen.Empty
        finished(session) -> Screen.Done
        else -> Screen.Live
    }

    fun navigate(screen: Screen) {
        _state.update { it.copy(screen = screen) }
    }

    fun keepStaleSession() { _state.update { it.copy(showStalePrompt = false) } }

    fun showDebug() {
        if (_state.value.session != null) navigate(Screen.Debug)
    }
}

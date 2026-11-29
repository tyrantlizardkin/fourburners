package app.fourburners.ui

import androidx.lifecycle.ViewModel
import app.fourburners.data.SessionRepository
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
}

data class UiState(
    val screen: Screen = Screen.Empty,
    val plan: Plan? = null,
    val errors: List<PlanError> = emptyList(),
    val session: Session? = null,
    val nowMs: Long = 0L,
    val confirmReplacement: Boolean = false,
)

class AppViewModel(
    private val store: SessionRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _state = MutableStateFlow(UiState(nowMs = clock()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        store.load()?.let { acceptSession(it, _state.value.nowMs) }
    }

    /** Also called immediately on resume, catching up events that happened while stopped. */
    fun tick() {
        val nowMs = clock()
        val session = _state.value.session
        if (session == null) _state.update { it.copy(nowMs = nowMs) }
        else acceptSession(session, nowMs)
    }

    fun onSessionFinished() {
        store.clear()
        _state.value = UiState(nowMs = clock())
    }

    fun importText(text: String) {
        when (val result = PlanParser.parse(text)) {
            is ParseResult.Ok -> _state.update {
                it.copy(plan = result.plan, errors = emptyList(), screen = Screen.Import, confirmReplacement = false)
            }
            is ParseResult.Failed -> _state.update {
                it.copy(plan = null, errors = result.errors, screen = Screen.Import, confirmReplacement = false)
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
        acceptSession(SessionEngine.start(plan, nowMs), nowMs, resetRoute = true)
        _state.update { it.copy(plan = null, errors = emptyList(), confirmReplacement = false) }
    }

    fun done(stepId: String) = act { session, now -> SessionEngine.done(session, stepId, now) }
    fun startEarly() = act(SessionEngine::startEarly)
    fun extend(stepId: String, sec: Int) = act { session, now -> SessionEngine.extend(session, stepId, sec, now) }
    fun acknowledge(stepId: String) = act { session, now -> SessionEngine.acknowledge(session, stepId, now) }
    fun undo() = act(SessionEngine::undo)

    private fun act(action: (Session, Long) -> Session) {
        val session = _state.value.session ?: return
        val nowMs = clock()
        acceptSession(action(session, nowMs), nowMs)
    }

    private fun acceptSession(session: Session, nowMs: Long, resetRoute: Boolean = false) {
        val advanced = SessionEngine.advance(session, nowMs)
        if (advanced != _state.value.session) store.save(advanced)
        _state.update { previous ->
            val screen = when {
                resetRoute -> screenFor(advanced)
                previous.screen == Screen.Import -> Screen.Import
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
}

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
import app.fourburners.recipe.Amounts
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
    object Kitchen : Screen
    /** One recipe's card over [from]; a card opened from Import shows the previewed plan. */
    data class Recipe(val recipeId: String, val from: Screen) : Screen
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
    /** Servings chosen on cards of a plan that has not started; they become the cook's at Start. */
    val previewScales: Map<String, Double> = emptyMap(),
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
                it.copy(plan = result.plan, errors = emptyList(), screen = Screen.Import, confirmReplacement = false, receivedText = text, previewScales = emptyMap())
            }
            is ParseResult.Failed -> _state.update {
                it.copy(plan = null, errors = result.errors, screen = Screen.Import, confirmReplacement = false, receivedText = text, previewScales = emptyMap())
            }
        }
    }

    fun cancelImport() {
        tick()
        _state.update {
            it.copy(plan = null, errors = emptyList(), screen = screenFor(it.session), confirmReplacement = false, previewScales = emptyMap())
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
        val scales = _state.value.previewScales
        settings?.update { it.copy(scales = scales) }
        controller.start(plan)
        acceptSession(requireNotNull(controller.session.value), nowMs, resetRoute = true)
        _state.update { it.copy(plan = null, errors = emptyList(), confirmReplacement = false, previewScales = emptyMap()) }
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
                previous.screen is Screen.Recipe -> previous.screen
                finished(advanced) -> Screen.Done
                previous.screen == Screen.Schedule -> Screen.Schedule
                previous.screen == Screen.Kitchen -> Screen.Kitchen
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

    fun openRecipe(recipeId: String) = _state.update { state ->
        val from = (state.screen as? Screen.Recipe)?.from ?: state.screen
        val plan = if (from == Screen.Import) state.plan else state.session?.plan
        if (plan?.recipes?.any { it.id == recipeId } == true) state.copy(screen = Screen.Recipe(recipeId, from)) else state
    }

    fun closeRecipe() {
        val card = _state.value.screen as? Screen.Recipe ?: return
        if (card.from == Screen.Import && _state.value.plan != null) {
            _state.update { it.copy(screen = Screen.Import) }
            return
        }
        tick()
        _state.update { state ->
            val home = screenFor(state.session)
            state.copy(screen = if (home == Screen.Live && card.from == Screen.Schedule) Screen.Schedule else home)
        }
    }

    fun stepServings(recipeId: String, delta: Int) =
        changeServings(recipeId) { current, base -> Amounts.stepServings(current, base, delta) }

    fun resetServings(recipeId: String) = changeServings(recipeId) { _, base -> base ?: 1.0 }

    /** A value back at the base is removed, so an unscaled card stores nothing. */
    private fun changeServings(recipeId: String, change: (Double, Double?) -> Double) {
        val preview = (_state.value.screen as? Screen.Recipe)?.from == Screen.Import
        val plan = if (preview) _state.value.plan else _state.value.session?.plan
        val base = (plan?.recipes?.firstOrNull { it.id == recipeId } ?: return).servings
        val unscaled = base ?: 1.0
        val edit = { scales: Map<String, Double> ->
            val next = change(scales[recipeId] ?: unscaled, base)
            if (next == unscaled) scales - recipeId else scales + (recipeId to next)
        }
        if (preview) _state.update { it.copy(previewScales = edit(it.previewScales)) }
        else settings?.update { it.copy(scales = edit(it.scales)) }
    }

    fun keepStaleSession() { _state.update { it.copy(showStalePrompt = false) } }

    fun showDebug() {
        if (_state.value.session != null) navigate(Screen.Debug)
    }
}

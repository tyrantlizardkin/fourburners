package app.fourburners.ui

import androidx.lifecycle.ViewModel
import app.fourburners.data.SessionRepository
import app.fourburners.data.SessionController
import app.fourburners.data.Settings
import app.fourburners.data.SavedMealsRepository
import app.fourburners.engine.SessionEngine
import app.fourburners.engine.Alerts
import app.fourburners.model.Kind
import app.fourburners.ui.live.VolumeAction
import app.fourburners.ui.live.VolumeKey
import app.fourburners.ui.live.onVolume
import app.fourburners.model.Plan
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.SavedMeal
import app.fourburners.model.StepState
import app.fourburners.parse.PlanValidator
import java.util.UUID
import app.fourburners.parse.ParseResult
import app.fourburners.parse.PlanError
import app.fourburners.parse.PlanParser
import app.fourburners.recipe.Amounts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    object SavedMeals : Screen
    data class SavedMeal(val id: String) : Screen
    /** One recipe's card over [from]; a card opened from Import shows the previewed plan. */
    data class Recipe(val recipeId: String, val from: Screen) : Screen
}

data class TimerSheetState(val stepId: String, val sessionStartedAtMs: Long, val lastInteractionAtMs: Long)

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
    val showSaveMealPrompt: Boolean = false,
    val mealError: String? = null,
    val importReturn: Screen? = null,
    val referenceScales: Map<String, Double> = emptyMap(),
    val volumeHintUntilMs: Long? = null,
    val timerSheet: TimerSheetState? = null,
)

class AppViewModel(
    val controller: SessionController,
    val settings: Settings? = null,
    private val archive: SavedMealsRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    constructor(store: SessionRepository, clock: () -> Long = System::currentTimeMillis) :
        this(SessionController(store, clock = clock), null, null, clock)
    private val _state = MutableStateFlow(UiState(nowMs = clock()))
    val state: StateFlow<UiState> = _state.asStateFlow()
    val savedMeals: StateFlow<List<SavedMeal>> = archive?.meals ?: MutableStateFlow(emptyList())
    private val _hapticEvents = MutableSharedFlow<HapticEvent>(extraBufferCapacity = 64)
    val hapticEvents = _hapticEvents.asSharedFlow()

    val volumeInputEnabled: Boolean get() = _state.value.let {
        it.screen == Screen.Live && it.session != null && it.timerSheet == null &&
            !it.showStalePrompt && !it.confirmReplacement && (settings?.data?.value?.volumeButtons != false)
    }

    fun volumePress(key: VolumeKey) {
        tick()
        if (!volumeInputEnabled) return
        val session = _state.value.session ?: return
        val now = clock()
        // A notification Silence or process restart must preserve the same follow-up priority.
        val followUp = session.plan.steps.filter { it.kind == Kind.PASSIVE }
            .sortedByDescending { session.steps.getValue(it.id).acknowledgedAtMs ?: Long.MIN_VALUE }
            .firstNotNullOfOrNull { timer ->
                if (session.steps.getValue(timer.id).acknowledgedAtMs == null) null
                else Alerts.followUp(session.plan, timer.id)?.id?.takeIf { session.steps[it]?.status == Status.RUNNING }
            }
        val rings = (Alerts.ringing(session, now) + Alerts.holdWarnings(session, now))
            .distinctBy { it.stepId }.sortedBy { it.endedAtMs }
        when (val action = onVolume(key, SessionEngine.view(session, now), rings, followUp)) {
            is VolumeAction.Silence -> acknowledge(action.stepId)
            is VolumeAction.Done -> done(action.stepId)
            is VolumeAction.Extend -> extend(action.stepId, 60)
            VolumeAction.StartEarly -> startEarly()
            VolumeAction.None -> Unit
        }
    }

    fun onLiveVisible() {
        if (_state.value.screen != Screen.Live || settings?.data?.value?.volumeButtons == false ||
            settings?.data?.value?.volumeHintShown == true) return
        settings?.update { it.copy(volumeHintShown = true) }
        if (_state.value.volumeHintUntilMs == null) _state.update { it.copy(volumeHintUntilMs = clock() + 6_000L) }
    }

    fun openTimerSheet(stepId: String) {
        tick()
        val state = _state.value
        val session = state.session ?: return
        if (state.screen != Screen.Live || session.plan.steps.none { it.id == stepId && it.kind == Kind.PASSIVE } ||
            session.steps[stepId]?.status != Status.RUNNING) return
        _state.update { it.copy(timerSheet = TimerSheetState(stepId, session.startedAtMs, clock())) }
    }

    fun dismissTimerSheet() { _state.update { it.copy(timerSheet = null) } }

    fun adjustTimer(sec: Int) {
        tick()
        val sheet = _state.value.timerSheet ?: return
        _state.update { it.copy(timerSheet = sheet.copy(lastInteractionAtMs = clock())) }
        extend(sheet.stepId, sec)
    }

    fun openTimerRecipe() {
        tick()
        val sheet = _state.value.timerSheet ?: return
        val recipe = _state.value.session?.plan?.steps?.firstOrNull { it.id == sheet.stepId }?.recipe ?: return
        dismissTimerSheet()
        openRecipe(recipe)
    }

    fun requestCloseCompleted() {
        tick()
        if (_state.value.screen == Screen.Done && _state.value.session?.let(::finished) == true) {
            _state.update { it.copy(showSaveMealPrompt = true, mealError = null) }
        }
    }

    fun dismissSaveMeal() { _state.update { it.copy(showSaveMealPrompt = false, mealError = null) } }

    fun discardCompleted() {
        if (_state.value.showSaveMealPrompt && _state.value.session?.let(::finished) == true) onSessionFinished()
    }

    fun saveCompletedMeal(name: String, note: String) {
        val current = _state.value
        val session = current.session?.takeIf(::finished) ?: return
        if (!current.showSaveMealPrompt) return
        try {
            val repository = checkNotNull(archive)
            val snapshot = session.copy(undo = null)
            // If clearing the current session failed after saving, retry the same entry.
            val existing = repository.meals.value.firstOrNull { it.session == snapshot }
            repository.save(SavedMeal(existing?.id ?: UUID.randomUUID().toString(),
                name.trim().ifBlank { mealName(session.plan) }, note.trim(), existing?.savedAtMs ?: clock(),
                snapshot, settings?.data?.value?.scales.orEmpty()))
            onSessionFinished()
        } catch (_: Exception) {
            _state.update { it.copy(mealError = "Couldn't save and close this meal. Your cook is still here. Try again.") }
        }
    }

    fun openSavedMeals() {
        _state.update { it.copy(screen = Screen.SavedMeals, mealError = archive?.readError) }
    }

    fun saveImportedMeal() {
        val current = _state.value
        val plan = current.plan ?: return
        if (current.screen != Screen.Import || current.errors.isNotEmpty() ||
            PlanValidator.validate(plan).isNotEmpty()) return
        try {
            val repository = checkNotNull(archive)
            val snapshot = Session(plan, 0L, plan.steps.associate { it.id to StepState() }, 0)
            val existing = repository.meals.value.firstOrNull {
                it.isPlan && it.session == snapshot && it.scales == current.previewScales
            }
            val meal = SavedMeal(existing?.id ?: UUID.randomUUID().toString(), mealName(plan), "",
                existing?.savedAtMs ?: clock(), snapshot, current.previewScales, isPlan = true)
            repository.save(meal)
            _state.update { it.copy(screen = Screen.SavedMeal(meal.id), plan = null,
                errors = emptyList(), previewScales = emptyMap(), referenceScales = meal.scales,
                receivedText = "", importReturn = null, confirmReplacement = false, mealError = null) }
        } catch (_: Exception) {
            _state.update { it.copy(mealError = "Couldn't save this meal. Your plan is still here. Try again.") }
        }
    }

    fun openSavedMeal(id: String) {
        val meal = savedMeals.value.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(screen = Screen.SavedMeal(id), referenceScales = meal.scales, mealError = null) }
    }

    fun returnToCook() {
        tick()
        _state.update { it.copy(screen = screenFor(it.session), mealError = null) }
    }

    fun cookSavedMeal(id: String) {
        val meal = savedMeals.value.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(screen = Screen.Import, plan = meal.session.plan, errors = emptyList(),
            receivedText = "", previewScales = meal.scales, confirmReplacement = false,
            showSaveMealPrompt = false, mealError = null, importReturn = Screen.SavedMeal(id)) }
    }

    fun deleteSavedMeal(id: String) {
        try {
            checkNotNull(archive).delete(id)
            openSavedMeals()
        } catch (_: Exception) {
            _state.update { it.copy(mealError = "Couldn't delete this meal. Try again.") }
        }
    }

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
        _state.update { state ->
            val sheet = state.timerSheet?.takeIf {
                state.screen == Screen.Live && state.session?.startedAtMs == it.sessionStartedAtMs &&
                    state.session.steps[it.stepId]?.status == Status.RUNNING &&
                    nowMs - it.lastInteractionAtMs in 0L..3_999L
            }
            state.copy(timerSheet = sheet, volumeHintUntilMs = state.volumeHintUntilMs?.takeIf { nowMs < it })
        }
    }

    fun onSessionFinished() {
        controller.end()
        settings?.clearScales()
        _state.value = UiState(nowMs = clock())
    }

    fun importText(text: String) {
        dismissTimerSheet()
        when (val result = PlanParser.parse(text)) {
            is ParseResult.Ok -> _state.update {
                it.copy(plan = result.plan, errors = emptyList(), screen = Screen.Import, confirmReplacement = false, receivedText = text, previewScales = emptyMap(), importReturn = null, showSaveMealPrompt = false, mealError = null)
            }
            is ParseResult.Failed -> _state.update {
                it.copy(plan = null, errors = result.errors, screen = Screen.Import, confirmReplacement = false, receivedText = text, previewScales = emptyMap(), importReturn = null, showSaveMealPrompt = false, mealError = null)
            }
        }
    }

    fun cancelImport() {
        tick()
        _state.update {
            it.copy(plan = null, errors = emptyList(), screen = it.importReturn ?: screenFor(it.session), confirmReplacement = false, previewScales = emptyMap(), importReturn = null)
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
        dismissTimerSheet()
        settings?.update { it.copy(scales = scales) }
        controller.start(plan)
        acceptSession(requireNotNull(controller.session.value), nowMs, resetRoute = true)
        _state.update { it.copy(plan = null, errors = emptyList(), confirmReplacement = false, previewScales = emptyMap(), importReturn = null) }
    }

    fun done(stepId: String) = userAction(HapticEvent.CONFIRM,
        accepted = { before, after -> before.steps[stepId]?.status == Status.RUNNING &&
            after.steps[stepId]?.status == Status.DONE }) { session, now -> SessionEngine.done(session, stepId, now) }
    fun startEarly() = act(SessionEngine::startEarly)
    fun extend(stepId: String, sec: Int) = userAction(HapticEvent.TICK,
        accepted = { before, after -> before.steps[stepId]?.extraSec != after.steps[stepId]?.extraSec }) {
            session, now -> SessionEngine.extend(session, stepId, sec, now)
        }
    fun acknowledge(stepId: String) = act { session, now -> SessionEngine.acknowledge(session, stepId, now) }
    fun undo() = userAction(HapticEvent.CONFIRM,
        accepted = { before, after -> before.undo != null && after.undo == null && before.steps != after.steps },
        action = SessionEngine::undo)

    private fun userAction(event: HapticEvent, accepted: (Session, Session) -> Boolean,
        action: (Session, Long) -> Session) {
        val before = controller.session.value ?: return
        act(action)
        val after = controller.session.value ?: return
        if (accepted(before, after)) _hapticEvents.tryEmit(event)
    }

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
                previous.screen == Screen.SavedMeals || previous.screen is Screen.SavedMeal -> previous.screen
                finished(advanced) -> Screen.Done
                previous.screen == Screen.Schedule -> Screen.Schedule
                previous.screen == Screen.Kitchen -> Screen.Kitchen
                else -> Screen.Live
            }
            previous.copy(session = advanced, nowMs = nowMs, screen = screen,
                timerSheet = previous.timerSheet?.takeIf { screen == Screen.Live &&
                    advanced.startedAtMs == it.sessionStartedAtMs && advanced.steps[it.stepId]?.status == Status.RUNNING })
        }
    }

    private fun finished(session: Session) = session.steps.values.all { it.status == Status.DONE }
    private fun screenFor(session: Session?): Screen = when {
        session == null -> Screen.Empty
        finished(session) -> Screen.Done
        else -> Screen.Live
    }

    fun navigate(screen: Screen) {
        _state.update { it.copy(screen = screen, timerSheet = null) }
    }

    fun openRecipe(recipeId: String) = _state.update { state ->
        val from = (state.screen as? Screen.Recipe)?.from ?: state.screen
        val plan = when (from) {
            Screen.Import -> state.plan
            is Screen.SavedMeal -> savedMeals.value.firstOrNull { it.id == from.id }?.session?.plan
            else -> state.session?.plan
        }
        if (plan?.recipes?.any { it.id == recipeId } == true) state.copy(screen = Screen.Recipe(recipeId, from), timerSheet = null) else state
    }

    fun closeRecipe() {
        val card = _state.value.screen as? Screen.Recipe ?: return
        if (card.from is Screen.SavedMeal) {
            _state.update { it.copy(screen = card.from) }
            return
        }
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

    fun stepServings(recipeId: String, delta: Int) {
        val changed = changeServings(recipeId) { current, base -> Amounts.stepServings(current, base, delta) } ?: return
        _hapticEvents.tryEmit(if (changed) HapticEvent.TICK else HapticEvent.REJECT)
    }

    fun resetServings(recipeId: String) = changeServings(recipeId) { _, base -> base ?: 1.0 }

    /** A value back at the base is removed, so an unscaled card stores nothing. */
    private fun changeServings(recipeId: String, change: (Double, Double?) -> Double): Boolean? {
        val preview = (_state.value.screen as? Screen.Recipe)?.from == Screen.Import
        val saved = (_state.value.screen as? Screen.Recipe)?.from as? Screen.SavedMeal
        val plan = when {
            preview -> _state.value.plan
            saved != null -> savedMeals.value.firstOrNull { it.id == saved.id }?.session?.plan
            else -> _state.value.session?.plan
        }
        val base = (plan?.recipes?.firstOrNull { it.id == recipeId } ?: return null).servings
        val unscaled = base ?: 1.0
        val oldScales = when {
            saved != null -> _state.value.referenceScales
            preview -> _state.value.previewScales
            else -> settings?.data?.value?.scales ?: return null
        }
        val current = oldScales[recipeId] ?: unscaled
        val next = change(current, base)
        if (next == current) return false
        val edit = { scales: Map<String, Double> ->
            if (next == unscaled) scales - recipeId else scales + (recipeId to next)
        }
        if (saved != null) _state.update { it.copy(referenceScales = edit(it.referenceScales)) }
        else if (preview) _state.update { it.copy(previewScales = edit(it.previewScales)) }
        else settings?.update { it.copy(scales = edit(it.scales)) }
        return true
    }

    fun keepStaleSession() { _state.update { it.copy(showStalePrompt = false) } }

    fun showDebug() {
        if (_state.value.session != null) navigate(Screen.Debug)
    }
}

fun mealName(plan: Plan): String = plan.title?.takeIf { it.isNotBlank() }
    ?: plan.recipes.joinToString(" + ") { it.name }

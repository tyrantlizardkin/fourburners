package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import app.fourburners.ui.durationLabel
import app.fourburners.ui.totalLabel
import app.fourburners.ui.gestures.*
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fourburners.engine.*
import app.fourburners.format.Times
import app.fourburners.model.*
import app.fourburners.ui.CookingTimes
import app.fourburners.ui.live.liveRenderState
import app.fourburners.ui.theme.*

@Composable
fun LiveScreen(
    session: Session, nowMs: Long, onDone: (String) -> Unit, onStartEarly: () -> Unit,
    onExtend: (String, Int) -> Unit, onAcknowledge: (String) -> Unit,
    onUndo: () -> Unit, onViewSchedule: () -> Unit,
    showClockTimes: Boolean = false, onToggleClockTimes: () -> Unit = {},
    onAdjust: () -> Unit = {}, permissionWarning: String? = null, onAllow: () -> Unit = {},
    clock: State<Long>? = null,
    onKitchen: () -> Unit = {}, onOpenRecipe: (String) -> Unit = {},
    volumeHintUntilMs: Long? = null,
    onTimerRowTap: (String) -> Unit = {},
    onPeekRecipe: (String?) -> Unit = {},
) {
    val currentClock = clock ?: rememberUpdatedState(nowMs)
    val scrollState = rememberScrollState()
    val reduced = LocalReduceMotion.current
    var displayedSession by remember(session.startedAtMs) { mutableStateOf(session) }
    var endingTimers by remember { mutableStateOf(emptySet<String>()) }
    val frozenTime = remember { mutableStateOf<Long?>(null) }
    val displayClock = remember(currentClock) { derivedStateOf { frozenTime.value ?: currentClock.value } }
    LaunchedEffect(session, reduced) {
        val ended = if (reduced) emptySet() else MotionPolicy.endedTimerIds(displayedSession, session)
        if (ended.isNotEmpty()) {
            endingTimers = ended
            frozenTime.value = ended.mapNotNull { session.steps[it]?.endedAtMs }.minOrNull()?.minus(1L)
            delay(MotionPolicy.TimerPulseMs)
        }
        displayedSession = session
        frozenTime.value = null
        endingTimers = emptySet()
    }
    val nowStep = session.plan.steps.firstOrNull { it.kind == Kind.ACTIVE && session.steps[it.id]?.status == Status.RUNNING && !it.interrupt }
        ?: session.plan.steps.firstOrNull { it.kind == Kind.ACTIVE && session.steps[it.id]?.status == Status.RUNNING }
    val blockFill by animateColorAsState(nowStep?.let { recipeColor(session, it.recipe) } ?: Background,
        if (reduced) Motion.reduced() else Motion.fadeIn(), label = "recipe fill")
    val timerOrigin = remember { mutableFloatStateOf(0f) }
    val knownTimers = remember(session.startedAtMs) { mutableSetOf<String>() }
    val runningTimers = session.plan.steps.filter { it.kind == Kind.PASSIVE && session.steps[it.id]?.status == Status.RUNNING }.map { it.id }.toSet()
    val statusKey = session.steps.mapValues { it.value.status }
    val arrivals = remember(statusKey) { runningTimers - knownTimers }
    SideEffect { knownTimers.clear(); knownTimers.addAll(runningTimers) }
    AnimatedContent(displayedSession, contentKey = { cook -> cook.steps.mapValues { it.value.status } }, transitionSpec = {
        (fadeIn(if (reduced) Motion.reduced() else Motion.fadeIn()) togetherWith fadeOut(if (reduced) Motion.reduced() else Motion.fadeOut())).using(null)
    }, label = "cook transition") { rawSession ->
    CompositionLocalProvider(LocalMotionVisibility provides this, LocalTimerOriginY provides timerOrigin) {
    val currentClock = displayClock
    val render by remember(rawSession, currentClock) { derivedStateOf { liveRenderState(rawSession, currentClock.value) } }
    val session = render.session
    val view = render.view
    val ringSteps = render.rings
    val ringFollowUps = ringSteps.mapNotNull { it.followUpId }.toSet()

    LookaheadScope { CompositionLocalProvider(LocalMotionLookahead provides this) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(scrollState),
    ) {
        permissionWarning?.let {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f), color = Amber, style = MaterialTheme.typography.bodySmall)
                MotionTextButton(onClick = onAllow, modifier = Modifier.heightIn(min = 56.dp)) { Text("Allow") }
            }
        }
        if (volumeHintUntilMs != null) VolumeHint(volumeHintUntilMs, currentClock)
        RingRows(session, ringSteps, currentClock, onDone, onAcknowledge)
        view.interruptIds.filterNot { it in ringFollowUps }.forEach { id ->
            val step = session.plan.steps.first { it.id == id }
            InterruptRow(step.title, recipeColor(session, step.recipe), onDone = { onDone(id) })
        }
        view.nowStepId?.let { id -> NowBlock(session, id, currentClock, showClockTimes, onToggleClockTimes, onDone, onExtend, onOpenRecipe, onPeekRecipe, blockFill) }
        FreeState(session, view, currentClock, showClockTimes, onStartEarly)
        TimersAndThen(session, view, currentClock, showClockTimes, onTimerRowTap, arrivals, endingTimers)
        UndoBar(session, currentClock, onUndo)
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Three equal buttons leave little room: tighter padding keeps "Full schedule" on one line.
            val padding = PaddingValues(horizontal = 8.dp)
            MotionOutlinedButton(onClick = onAdjust, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) { Text("Adjust") }
            if (session.plan.tools.isNotEmpty()) {
                MotionOutlinedButton(onClick = onKitchen, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) { Text("Kitchen") }
            }
            MotionOutlinedButton(onClick = onViewSchedule, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) {
                // Two centred lines rather than a clipped label on a narrow phone or at a large font scale.
                Text("Full schedule", maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    } } } }
}

@Composable private fun AutoTitle(title: String, id: String) {
    var size by remember(title) { mutableIntStateOf(50) }
    Text(title, modifier = Modifier.sharedMotion("step:$id"), color = Background, fontSize = size.sp, fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.displayLarge, softWrap = true,
        onTextLayout = { if ((it.lineCount > 3 || it.hasVisualOverflow) && size > 30) { size -= 2 } })
}
@Composable private fun Remaining(session: Session, id: String, clock: State<Long>) {
    val seconds = CookingTimes.remainingSec(session, id, clock.value)
    val (number, unit) = Times.remaining(seconds)
    var previousSeconds by remember(id) { mutableIntStateOf(seconds) }
    val increasing = seconds > previousSeconds
    SideEffect { previousSeconds = seconds }
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
        ExtensionBump(session.steps.getValue(id).extraSec) {
            val shade by animateFloatAsState(if (seconds < 0) 1f else 0f, Motion.fadeIn(), label = "overtime")
            RollingText(number, increasing = increasing, style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp),
                color = if (seconds < 0) Amber else Background,
                modifier = Modifier.background(Background.copy(alpha = shade), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp))
        }
        Text(unit, fontSize = 20.sp, color = Background, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
    }
}
@Composable private fun TimerCountdown(endMs: Long, clock: State<Long>) {
    val nowMs = clock.value
    RollingText(Times.countdown(((endMs - nowMs) / 1000L).toInt()), increasing = false, style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, fontWeight = FontWeight.Bold))
}
@Composable private fun InterruptRow(title: String, color: Color, pulse: Boolean = false, hold: String? = null,
    onSilence: (() -> Unit)? = null, onDone: (() -> Unit)? = null, timerId: String? = null) {
    val borderWidth = if (timerId != null) ringingWidth() else if (pulse) 3f else 1.5f
    Column(Modifier.fillMaxWidth().then(if (timerId != null) Modifier.sharedMotion("timer:$timerId") else Modifier).padding(horizontal = 16.dp, vertical = 5.dp).border(borderWidth.dp, color, RoundedCornerShape(14.dp)).background(color.copy(alpha = .15f), RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        hold?.let { Text(it, color = Amber) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            onSilence?.let { MotionOutlinedButton(onClick = it, modifier = Modifier.height(64.dp)) { Text("Silence") } }
            onDone?.let { MotionButton(onClick = it, modifier = Modifier.height(64.dp)) { Text("Done") } }
        }
    }
}
internal fun recipeColor(session: Session, recipeId: String?): Color =
    session.plan.recipes.indexOfFirst { it.id == recipeId }.takeIf { it >= 0 }?.let { RecipeColors[it % RecipeColors.size] } ?: Muted

@Composable private fun RingRows(session: Session, ringSteps: List<Ring>, clock: State<Long>, onDone: (String) -> Unit, onAcknowledge: (String) -> Unit) {
    val nowMs = clock.value
    ringSteps.forEach { ring ->
        val timer = session.plan.steps.first { it.id == ring.stepId }
        val next = ring.followUpId?.let { id -> session.plan.steps.first { it.id == id } }
        InterruptRow(
            timerId = ring.stepId,
            title = next?.title ?: "${timer.timerLabel ?: timer.title} done",
            color = recipeColor(session, timer.recipe),
            pulse = (nowMs / 1000L) % 2L == 0L,
            hold = if (ring.holdPassed && timer.maxHoldSec != null)
                "Waiting ${durationLabel(((nowMs - ring.endedAtMs) / 1000L).toInt())}. Planned hold was ${durationLabel(timer.maxHoldSec)}." else null,
            onSilence = { onAcknowledge(ring.stepId) },
            onDone = if (next?.interrupt == true && session.steps.getValue(next.id).status == Status.RUNNING)
                ({ onDone(next.id) }) else null,
        )
    }
}
@Composable private fun NowBlock(session: Session, id: String, clock: State<Long>, showClockTimes: Boolean, onToggleClockTimes: () -> Unit, onDone: (String) -> Unit, onExtend: (String, Int) -> Unit, onOpenRecipe: (String) -> Unit, onPeekRecipe: (String?) -> Unit, fill: Color) {
    val step = session.plan.steps.first { it.id == id }
    val color = recipeColor(session, step.recipe)
    val visibility = LocalMotionVisibility.current
    val reduced = LocalReduceMotion.current
    val distance = with(LocalDensity.current) { 32.dp.roundToPx() }
    val exitDistance = with(LocalDensity.current) { (-24).dp.roundToPx() }
    val arrival = if (visibility == null) Modifier else with(visibility) {
        Modifier.animateEnterExit(enter = Motion.enter(reduced, distance), exit = Motion.exit(reduced, exitDistance))
    }
    val timerOrigin = LocalTimerOriginY.current
    Column(Modifier.fillMaxWidth().onGloballyPositioned { timerOrigin?.value = it.positionInRoot().y + it.size.height }.background(fill, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)).padding(20.dp)) { Column(Modifier.then(arrival)) {
        Overline(session, step, clock, showClockTimes, onToggleClockTimes, onOpenRecipe, onPeekRecipe)
        Spacer(Modifier.height(8.dp))
        AutoTitle(step.title, step.id)
        step.detail?.let { Text(it, color = Background, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)) }
        val warning = SessionEngine.toolWarning(session, id)
        if (warning != null) Text(warning, color = Amber, modifier = Modifier.padding(top = 8.dp).background(Background, RoundedCornerShape(8.dp)).padding(8.dp))
        else if (step.tools.isNotEmpty()) Text(step.tools.joinToString(" · ") { use -> session.plan.tools.first { it.id == use.id }.name }, color = Background, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Remaining(session, id, clock)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // On narrow phones the wide Done target gets its own row.
            if (maxWidth < 334.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MotionButton(onClick = { onDone(id) }, modifier = Modifier.fillMaxWidth().height(76.dp), colors = ButtonDefaults.buttonColors(containerColor = Background, contentColor = Foreground)) { Text("Done", fontSize = 30.sp) }
                    HoldRepeatButton(label = "Add one minute", gestureKey = id, onClick = { onExtend(id, 60) }, modifier = Modifier.width(96.dp).height(76.dp), contentColor = Background) { Text("+1 min") }
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HoldRepeatButton(label = "Add one minute", gestureKey = id, onClick = { onExtend(id, 60) }, modifier = Modifier.width(96.dp).height(76.dp), contentColor = Background) { Text("+1 min") }
                MotionButton(onClick = { onDone(id) }, modifier = Modifier.weight(1f).height(76.dp), colors = ButtonDefaults.buttonColors(containerColor = Background, contentColor = Foreground)) { Text("Done", fontSize = 30.sp) }
            }
        }
    } }
}

@Composable private fun FreeState(session: Session, view: LiveState, clock: State<Long>, showClockTimes: Boolean, onStartEarly: () -> Unit) {
    if (view.nowStepId == null && !view.finished) Column(Modifier.fillMaxWidth().padding(16.dp).dashedOutline(Hairline).padding(20.dp)) {
        Text("Nothing needs you", style = MaterialTheme.typography.headlineLarge)
        view.free?.untilMs?.let { FreeCountdown(it, clock) }
        view.free?.nextStepId?.let { id ->
            val step = session.plan.steps.first { it.id == id }
            val at = view.free?.untilMs ?: session.startedAtMs
            Text("next: ${step.title} at ${if (showClockTimes) clockTime(at) else Times.offset(((at - session.startedAtMs) / 1000L).toInt())}", color = Muted)
        }
        MotionOutlinedButton(onClick = onStartEarly, modifier = Modifier.fillMaxWidth().height(76.dp)) { Text("Start next early") }
    }
}

@Composable private fun TimersAndThen(session: Session, view: LiveState, clock: State<Long>, showClockTimes: Boolean, onTimerRowTap: (String) -> Unit = {}, arrivals: Set<String> = emptySet(), ending: Set<String> = emptySet()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        view.timerIds.forEachIndexed { timerIndex, id ->
            val step = session.plan.steps.first { it.id == id }
            val state = session.steps.getValue(id)
            val end = Simulator.endMs(session, step)
            val color = recipeColor(session, step.recipe)
            key(id) { Box(Modifier.settlePlacement()) { EndingTimer(id in ending) { TimerArrival(id in arrivals) { Column(
                Modifier.sharedMotion("timer:$id")
                    .fillMaxWidth().settleSize()
                    .border(if (id in ending) 3.dp else 1.5.dp, color, RoundedCornerShape(14.dp))
                    .background(color.copy(alpha = .15f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .motionClickable(onClick = { onTimerRowTap(id) }, onClickLabel = "Open timer controls for ${step.timerLabel ?: step.title}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
                        Text("${recipe?.short ?: recipe?.name ?: "Cooking"} · ${step.timerLabel ?: "timer"}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        ClockLabel(showClockTimes, timerIndex + 1) { if (showClockTimes) Text("until ${clockTime(end)}", color = Muted) }
                    }
                    TimerCountdown(end, clock)
                }
                TimerProgress(requireNotNull(state.startedAtMs), end, clock, color)
            } } } } }
        }
        ThenSection(session, clock, showClockTimes, view.timerIds.size + 1)
    }
}

@Composable private fun ThenSection(session: Session, clock: State<Long>, showClockTimes: Boolean, clockIndex: Int) {
    val nowMs = clock.value
    val then = Then.items(session, nowMs).take(2)
    if (then.isNotEmpty()) {
        Text("THEN", color = Muted, style = MaterialTheme.typography.labelMedium)
        then.forEachIndexed { index, item ->
            val title = item.stepId?.let { id -> session.plan.steps.first { it.id == id }.title } ?: "Free for ${durationLabel(item.freeSec)}"
            val time = if (showClockTimes) clockTime(item.startMs)
                else Times.offset(((item.startMs - session.startedAtMs) / 1000L).toInt())
            Row(Modifier.settlePlacement()) {
                ClockLabel(showClockTimes, clockIndex + index) { SettlingText("$time \u00b7 ", showClockTimes,
                    MaterialTheme.typography.bodyLarge.copy(fontSize = if (index == 0) 20.sp else 16.sp), Muted) }
                Text(title, modifier = if (index == 0 && item.stepId != null) Modifier.sharedMotion("step:${item.stepId}") else Modifier,
                    fontSize = if (index == 0) 20.sp else 16.sp, color = if (index == 0) Foreground else Muted)
            }
        }
    }
}

@Composable private fun UndoBar(session: Session, clock: State<Long>, onUndo: () -> Unit) {
    val nowMs = clock.value
    if (SessionEngine.canUndo(session, nowMs)) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = session.plan.steps.firstOrNull { it.id == session.undo?.stepId }?.title.orEmpty()
        Text("Marked done: $title", Modifier.weight(1f), color = Muted)
        MotionTextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 56.dp)) { Text("Undo") }
    }
}

@Composable private fun Overline(session: Session, step: Step, clock: State<Long>, showClockTimes: Boolean, onToggleClockTimes: () -> Unit, onOpenRecipe: (String) -> Unit, onPeekRecipe: (String?) -> Unit) {
    val nowMs = clock.value
    val serveAt = SessionEngine.project(session, nowMs).maxOfOrNull { it.endMs } ?: nowMs
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
        // The recipe name opens its card; a shared chore has no card to open.
        Box(Modifier.weight(1f).heightIn(min = 56.dp).then(if (recipe == null) Modifier
            else Modifier.holdToPeek(recipe.id, onOpen = { onOpenRecipe(recipe.id) }, onPeek = { onPeekRecipe(if (it) recipe.id else null) })),
            contentAlignment = Alignment.CenterStart) {
            Text((recipe?.short ?: recipe?.name ?: "Cooking").uppercase(), modifier = if (recipe != null) Modifier.sharedMotion("recipe:${recipe.id}") else Modifier,
                color = Background, style = MaterialTheme.typography.labelMedium)
        }
        // §10: at least 10 dp between adjacent Live targets, so a press on the time toggle cannot open the card.
        Spacer(Modifier.width(10.dp))
        Box(Modifier.motionClickable(onClick = onToggleClockTimes).heightIn(min = 56.dp).widthIn(min = 56.dp).padding(start = 8.dp),
            contentAlignment = Alignment.Center) {
            ClockLabel(showClockTimes) { Text(if (showClockTimes) "${clockTime(nowMs)} \u00B7 serve ${clockTime(serveAt)}"
                else "${Times.offset(SessionEngine.elapsedSec(session, nowMs))} \u00B7 serve in ${totalLabel(((serveAt - nowMs) / 1000L).toInt().coerceAtLeast(0))}",
                color = Background, style = MaterialTheme.typography.labelMedium) }
        }
    }
}
@Composable private fun TimerProgress(start: Long, end: Long, clock: State<Long>, color: Color) {
    val progress = if (end <= start) 1f else ((clock.value - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    val position by animateFloatAsState(progress, if (LocalReduceMotion.current) Motion.reduced() else Motion.settle(), label = "timer progress")
    LinearProgressIndicator(progress = { position }, modifier = Modifier.fillMaxWidth().height(8.dp), color = color, trackColor = Background)
}

@Composable private fun VolumeHint(until: Long, clock: State<Long>) {
    if (clock.value >= until) return
    Surface(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(8.dp), color = Surface.copy(alpha = .95f)) {
        Column(Modifier.padding(12.dp)) {
            Text("Volume controls", style = MaterialTheme.typography.titleMedium)
            Text("Volume down marks a step done. Volume up adds a minute.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable private fun FreeCountdown(until: Long, clock: State<Long>) {
    RollingText(Times.countdown(((until - clock.value) / 1000L).toInt()), increasing = false,
        style = MaterialTheme.typography.displayLarge, color = Aqua)
}

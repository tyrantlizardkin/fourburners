package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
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
    showVolumeHint: Boolean = false,
    onTimerRowTap: (String) -> Unit = {},
) {
    val currentClock = clock ?: rememberUpdatedState(nowMs)
    val view = remember(session, currentClock) { derivedStateOf { SessionEngine.view(session, currentClock.value) } }
    val ringSteps = remember(session, currentClock) { derivedStateOf {
        (Alerts.ringing(session, currentClock.value) + Alerts.holdWarnings(session, currentClock.value)).distinctBy { it.stepId }
    } }
    val ringFollowUps = ringSteps.value.mapNotNull { it.followUpId }.toSet()

    // Volume hint: show for 6 seconds on first Live open
    LaunchedEffect(showVolumeHint) {
        if (showVolumeHint) delay(6000L)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp) {
                    when (event.key) {
                        Key.VolumeDown -> {
                            onVolumeDown(session, view.value, currentClock, onDone, onAcknowledge, onStartEarly)
                            true
                        }
                        Key.VolumeUp -> {
                            onVolumeUp(session, view.value, currentClock, onExtend, onStartEarly)
                            true
                        }
                        else -> false
                    }
                } else false
            },
    ) {
        permissionWarning?.let {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f), color = Amber, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onAllow, modifier = Modifier.heightIn(min = 56.dp)) { Text("Allow") }
            }
        }
        if (showVolumeHint) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(8.dp),
                color = Surface.copy(alpha = 0.95f),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Volume controls", style = MaterialTheme.typography.titleMedium)
                    Text("Volume down = step done. Volume up = +1 min.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
        RingRows(session, ringSteps.value, currentClock, onDone, onAcknowledge)
        view.value.interruptIds.filterNot { it in ringFollowUps }.forEach { id ->
            val step = session.plan.steps.first { it.id == id }
            InterruptRow(step.title, recipeColor(session, step.recipe), onDone = { onDone(id) })
        }
        view.value.nowStepId?.let { id -> NowBlock(session, id, currentClock, showClockTimes, onToggleClockTimes, onDone, onExtend, onOpenRecipe) }
        FreeState(session, view.value, currentClock, showClockTimes, onStartEarly)
        TimersAndThen(session, view.value, currentClock, showClockTimes, onTimerRowTap)
        UndoBar(session, currentClock, onUndo)
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Three equal buttons leave little room: tighter padding keeps "Full schedule" on one line.
            val padding = PaddingValues(horizontal = 8.dp)
            OutlinedButton(onClick = onAdjust, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) { Text("Adjust") }
            if (session.plan.tools.isNotEmpty()) {
                OutlinedButton(onClick = onKitchen, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) { Text("Kitchen") }
            }
            OutlinedButton(onClick = onViewSchedule, modifier = Modifier.weight(1f).height(56.dp), contentPadding = padding) {
                // Two centred lines rather than a clipped label on a narrow phone or at a large font scale.
                Text("Full schedule", maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable private fun AutoTitle(title: String) {
    var size by remember { mutableIntStateOf(50) }
    Text(title, color = Background, fontSize = size.sp, fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.displayLarge, softWrap = true,
        onTextLayout = { if ((it.lineCount > 3 || it.hasVisualOverflow) && size > 30) { size -= 2 } })
}
@Composable private fun Remaining(session: Session, id: String, clock: State<Long>) {
    val seconds = CookingTimes.remainingSec(session, id, clock.value)
    val (number, unit) = Times.remaining(seconds)
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
        Text(number, fontSize = 72.sp, color = if (seconds < 0) Amber else Background,
            modifier = if (seconds < 0) Modifier.background(Background, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp) else Modifier)
        Text(unit, fontSize = 20.sp, color = Background, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
    }
}
@Composable private fun TimerCountdown(endMs: Long, clock: State<Long>) {
    val nowMs = clock.value
    Text(Times.countdown(((endMs - nowMs) / 1000L).toInt()), fontSize = 38.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall)
}
@Composable private fun InterruptRow(title: String, color: Color, pulse: Boolean = false, hold: String? = null,
    onSilence: (() -> Unit)? = null, onDone: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).border(if (pulse) 3.dp else 1.5.dp, color, RoundedCornerShape(14.dp)).background(color.copy(alpha = .15f), RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        hold?.let { Text(it, color = Amber) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            onSilence?.let { OutlinedButton(onClick = it, modifier = Modifier.height(64.dp)) { Text("Silence") } }
            onDone?.let { Button(onClick = it, modifier = Modifier.height(64.dp)) { Text("Done") } }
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
            title = next?.title ?: "${timer.timerLabel ?: timer.title} done",
            color = recipeColor(session, timer.recipe),
            pulse = (nowMs / 1000L) % 2L == 0L,
            hold = if (ring.holdPassed && timer.maxHoldSec != null)
                "Waiting ${Times.duration(((nowMs - ring.endedAtMs) / 1000L).toInt())}. Planned hold was ${Times.duration(timer.maxHoldSec)}." else null,
            onSilence = { onAcknowledge(ring.stepId) },
            onDone = if (next?.interrupt == true && session.steps.getValue(next.id).status == Status.RUNNING)
                ({ onDone(next.id) }) else null,
        )
    }
}

@Composable private fun NowBlock(session: Session, id: String, clock: State<Long>, showClockTimes: Boolean, onToggleClockTimes: () -> Unit, onDone: (String) -> Unit, onExtend: (String, Int) -> Unit, onOpenRecipe: (String) -> Unit) {
    val step = session.plan.steps.first { it.id == id }
    val color = recipeColor(session, step.recipe)
    Column(Modifier.fillMaxWidth().background(color, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)).padding(20.dp)) {
        Overline(session, step, clock, showClockTimes, onToggleClockTimes, onOpenRecipe)
        Spacer(Modifier.height(8.dp))
        AutoTitle(step.title)
        step.detail?.let { Text(it, color = Background, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)) }
        val warning = SessionEngine.toolWarning(session, id)
        if (warning != null) Text(warning, color = Amber, modifier = Modifier.padding(top = 8.dp).background(Background, RoundedCornerShape(8.dp)).padding(8.dp))
        else if (step.tools.isNotEmpty()) Text(step.tools.joinToString(" · ") { use -> session.plan.tools.first { it.id == use.id }.name }, color = Background, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Remaining(session, id, clock)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // On narrow phones the wide Done target gets its own row.
            if (maxWidth < 334.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onDone(id) }, modifier = Modifier.fillMaxWidth().height(76.dp), colors = ButtonDefaults.buttonColors(containerColor = Background, contentColor = Foreground)) { Text("Done", fontSize = 30.sp) }
                    OutlinedButton(onClick = { onExtend(id, 60) }, modifier = Modifier.width(96.dp).height(76.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Background)) { Text("+1 min") }
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onExtend(id, 60) }, modifier = Modifier.width(96.dp).height(76.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Background)) { Text("+1 min") }
                Button(onClick = { onDone(id) }, modifier = Modifier.weight(1f).height(76.dp), colors = ButtonDefaults.buttonColors(containerColor = Background, contentColor = Foreground)) { Text("Done", fontSize = 30.sp) }
            }
        }
    }
}

@Composable private fun FreeState(session: Session, view: LiveState, clock: State<Long>, showClockTimes: Boolean, onStartEarly: () -> Unit) {
    val nowMs = clock.value
    if (view.nowStepId == null && !view.finished) Column(Modifier.fillMaxWidth().padding(16.dp).dashedOutline(Hairline).padding(20.dp)) {
        Text("Nothing needs you", style = MaterialTheme.typography.headlineLarge)
        view.free?.untilMs?.let { Text(Times.countdown(((it - nowMs) / 1000L).toInt()), fontSize = 72.sp, color = Aqua) }
        view.free?.nextStepId?.let { id ->
            val step = session.plan.steps.first { it.id == id }
            val at = view.free?.untilMs ?: nowMs
            Text("next: ${step.title} at ${if (showClockTimes) clockTime(at) else Times.offset(((at - session.startedAtMs) / 1000L).toInt())}", color = Muted)
        }
        OutlinedButton(onClick = onStartEarly, modifier = Modifier.fillMaxWidth().height(76.dp)) { Text("Start next early") }
    }
}

@Composable private fun TimersAndThen(session: Session, view: LiveState, clock: State<Long>, showClockTimes: Boolean, onTimerRowTap: (String) -> Unit = {}) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        view.timerIds.forEach { id ->
            val step = session.plan.steps.first { it.id == id }
            val state = session.steps.getValue(id)
            val end = Simulator.endMs(session, step)
            val color = recipeColor(session, step.recipe)
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, color, RoundedCornerShape(14.dp))
                    .background(color.copy(alpha = .15f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .clickable(onClick = { onTimerRowTap(id) }, onClickLabel = "Open timer controls for ${step.timerLabel ?: step.title}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
                        Text("${recipe?.short ?: recipe?.name ?: "Cooking"} · ${step.timerLabel ?: "timer"}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        if (showClockTimes) Text("until ${clockTime(end)}", color = Muted)
                    }
                    TimerCountdown(end, clock)
                }
                TimerProgress(requireNotNull(state.startedAtMs), end, clock, color)
            }
        }
        ThenSection(session, clock)
    }
}

@Composable private fun ThenSection(session: Session, clock: State<Long>) {
    val nowMs = clock.value
    val then = Then.items(session, nowMs).take(2)
    if (then.isNotEmpty()) {
        Text("THEN", color = Muted, style = MaterialTheme.typography.labelMedium)
        then.forEachIndexed { index, item ->
            val title = item.stepId?.let { id -> session.plan.steps.first { it.id == id }.title } ?: "Free for ${Times.duration(item.freeSec)}"
            Text(title, fontSize = if (index == 0) 20.sp else 16.sp, color = if (index == 0) Foreground else Muted)
        }
    }
}

@Composable private fun UndoBar(session: Session, clock: State<Long>, onUndo: () -> Unit) {
    val nowMs = clock.value
    if (SessionEngine.canUndo(session, nowMs)) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = session.plan.steps.firstOrNull { it.id == session.undo?.stepId }?.title.orEmpty()
        Text("Marked done: $title", Modifier.weight(1f), color = Muted)
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 56.dp)) { Text("Undo") }
    }
}

@Composable private fun Overline(session: Session, step: Step, clock: State<Long>, showClockTimes: Boolean, onToggleClockTimes: () -> Unit, onOpenRecipe: (String) -> Unit) {
    val nowMs = clock.value
    val serveAt = SessionEngine.project(session, nowMs).maxOfOrNull { it.endMs } ?: nowMs
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
        // The recipe name opens its card; a shared chore has no card to open.
        Box(Modifier.weight(1f).heightIn(min = 56.dp).then(if (recipe == null) Modifier
            else Modifier.clickable(onClickLabel = "Open recipe card") { onOpenRecipe(recipe.id) }),
            contentAlignment = Alignment.CenterStart) {
            Text((recipe?.short ?: recipe?.name ?: "Cooking").uppercase(), color = Background, style = MaterialTheme.typography.labelMedium)
        }
        // §10: at least 10 dp between adjacent Live targets, so a press on the time toggle cannot open the card.
        Spacer(Modifier.width(10.dp))
        Box(Modifier.clickable(onClick = onToggleClockTimes).heightIn(min = 56.dp).widthIn(min = 56.dp).padding(start = 8.dp),
            contentAlignment = Alignment.Center) {
            Text(if (showClockTimes) "${clockTime(nowMs)} \u00B7 serve ${clockTime(serveAt)}"
                else "${Times.offset(SessionEngine.elapsedSec(session, nowMs))} \u00B7 serve in ${Times.total(((serveAt - nowMs) / 1000L).toInt().coerceAtLeast(0))}",
                color = Background, style = MaterialTheme.typography.labelMedium)
        }
    }
}
@Composable private fun TimerProgress(start: Long, end: Long, clock: State<Long>, color: Color) {
    val progress = if (end <= start) 1f else ((clock.value - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp), color = color, trackColor = Background)
}

/** Volume down: Done on current step, or silence first ringing, or Start next early in Free state. */
private fun onVolumeDown(session: Session, view: LiveState, clock: State<Long>,
    onDone: (String) -> Unit, onAcknowledge: (String) -> Unit, onStartEarly: () -> Unit) {
    val nowMs = clock.value
    // If something is ringing, silence it first
    val ringSteps = Alerts.ringing(session, nowMs)
    if (ringSteps.isNotEmpty()) {
        onAcknowledge(ringSteps.first().stepId)
        return
    }
    // If there's a running step, mark it done
    view.nowStepId?.let { id ->
        val step = session.plan.steps.first { it.id == id }
        if (step.kind == Kind.ACTIVE) {
            onDone(id)
            return
        }
    }
    // Free state: nothing to do with volume down
}

/** Volume up: +1 min on current step, or Start next early in Free state. */
private fun onVolumeUp(session: Session, view: LiveState, clock: State<Long>,
    onExtend: (String, Int) -> Unit, onStartEarly: () -> Unit) {
    val nowMs = clock.value
    // If there's a running step, add 1 minute
    view.nowStepId?.let { id ->
        val step = session.plan.steps.first { it.id == id }
        if (step.kind == Kind.ACTIVE) {
            onExtend(id, 60)
            return
        }
    }
    // Free state: Start next early
    if (view.nowStepId == null && !view.finished) {
        onStartEarly()
    }
}

/** Timer sheet bottom sheet — −1 min, +1 min, +5 min with new end time display. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun TimerSheet(
    stepId: String,
    stepTitle: String,
    timerLabel: String?,
    startMs: Long,
    endMs: Long,
    showClockTimes: Boolean,
    onExtend: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val nowMs = remember { mutableLongStateOf(System.currentTimeMillis()) }
    var newEndMs by remember { mutableLongStateOf(endMs) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(200L)
            nowMs.longValue = System.currentTimeMillis()
        }
    }

    val remainingSec = ((newEndMs - nowMs.longValue) / 1000L).toInt()
    val currentEndTimeStr = if (showClockTimes) {
        Times.clock(newEndMs)
    } else {
        val remaining = ((newEndMs - nowMs.longValue) / 1000L).toInt().coerceAtLeast(0)
        Times.countdown(remaining)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${stepTitle.ifBlank { timerLabel ?: "Timer" }}", style = MaterialTheme.typography.headlineSmall)
            Text("Ends at $currentEndTimeStr", style = MaterialTheme.typography.bodyLarge, color = Muted)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { newEndMs -= 60_000L; onExtend(stepId, -60) },
                    modifier = Modifier.weight(1f).height(72.dp),
                ) { Text("-1 min", fontSize = 20.sp) }
                Button(
                    onClick = { newEndMs += 60_000L; onExtend(stepId, 60) },
                    modifier = Modifier.weight(1f).height(72.dp),
                ) { Text("+1 min", fontSize = 20.sp) }
                Button(
                    onClick = { newEndMs += 300_000L; onExtend(stepId, 300) },
                    modifier = Modifier.weight(1f).height(72.dp),
                ) { Text("+5 min", fontSize = 20.sp) }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

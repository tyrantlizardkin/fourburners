package app.fourburners.ui.gestures

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.fourburners.ui.HapticEvent
import app.fourburners.ui.LocalRejectionRevision
import app.fourburners.ui.rememberHaptics
import app.fourburners.ui.motion.pressMotion
import app.fourburners.ui.theme.*
import kotlinx.coroutines.*

val LocalGestureEnabled = staticCompositionLocalOf { true }

/** Owns touch input; apply to a surface without another clickable modifier. */
fun Modifier.holdToRepeat(label: String, enabled: Boolean = true, gestureKey: Any? = label,
    canRepeat: () -> Boolean = { true }, onRepeat: () -> Unit): Modifier = composed {
    val effectiveEnabled = enabled && LocalGestureEnabled.current
    val action by rememberUpdatedState(onRepeat)
    val repeatAllowed by rememberUpdatedState(canRepeat)
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    var repeated by remember { mutableStateOf(false) }
    pressMotion(source).indication(source, ripple()).semantics {
        role = Role.Button
        if (!effectiveEnabled) disabled()
        else {
            onClick(label) { action(); true }
            customActions = listOf(CustomAccessibilityAction(label) { action(); true })
        }
    }.focusable(effectiveEnabled, source).onKeyEvent {
        if (effectiveEnabled && it.type == KeyEventType.KeyUp && it.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)) {
            action(); true
        } else false
    }.pointerInput(effectiveEnabled, gestureKey) {
        if (effectiveEnabled) detectTapGestures(
            onTap = { if (!repeated) action() },
            onPress = { position ->
                repeated = false
                val press = PressInteraction.Press(position)
                source.emit(press)
                var released = false
                try {
                    coroutineScope {
                        val repeat = launch {
                            delay(HoldTiming.RECOGNIZE_MS)
                            repeated = true
                            haptic(HapticEvent.HOLD)
                            var ticks = 0
                            while (isActive) {
                                val allowed = repeatAllowed()
                                action()
                                if (!allowed) break
                                ticks++
                                delay(HoldTiming.repeatDelay(ticks))
                            }
                        }
                        released = tryAwaitRelease()
                        repeat.cancelAndJoin()
                    }
                } finally {
                    withContext(NonCancellable) {
                        source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    }
                }
            },
        )
    }
}

@Composable
fun HoldRepeatButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    gestureKey: Any? = label,
    canRepeat: () -> Boolean = { true },
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    content: @Composable RowScope.() -> Unit) {
    val shape = MaterialTheme.shapes.small
    Surface(modifier.clip(shape).holdToRepeat(label, gestureKey = gestureKey, canRepeat = canRepeat, onRepeat = onClick), shape = shape,
        color = Color.Transparent, contentColor = contentColor, border = BorderStroke(1.dp, contentColor)) {
        Row(Modifier.heightIn(min = 44.dp).padding(contentPadding), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun RejectionFeedback(content: @Composable () -> Unit) {
    val revision = LocalRejectionRevision.current
    val reduced = LocalReduceMotion.current
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var previous by remember { mutableIntStateOf(revision) }
    LaunchedEffect(revision, reduced) {
        offset.snapTo(0f)
        alpha.snapTo(1f)
        if (revision != previous) {
            previous = revision
            if (reduced) { alpha.snapTo(.5f); alpha.animateTo(1f, Motion.reduced()) }
            else offset.animateTo(0f, Motion.reject())
        }
    }
    Box(Modifier.graphicsLayer { translationX = offset.value.dp.toPx(); this.alpha = alpha.value }) { content() }
}

/** Touch requires a completed hold; assistive/keyboard actions retain explicit confirmation. */
@Composable
fun HoldEndButton(onEnd: () -> Unit, onAccessibleEnd: () -> Unit, modifier: Modifier = Modifier) {
    val enabled = LocalGestureEnabled.current
    val end by rememberUpdatedState(onEnd)
    val accessibleEnd by rememberUpdatedState(onAccessibleEnd)
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    val fillAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    val reduced by rememberUpdatedState(LocalReduceMotion.current)
    val scope = rememberCoroutineScope()
    var holding by remember { mutableStateOf(false) }
    var hintRevision by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(hintRevision) {
        if (hintRevision > 0) { hint = true; delay(2000); hint = false }
    }
    LaunchedEffect(reduced) {
        if (reduced && !holding) {
            fill.stop()
            fillAlpha.snapTo(0f)
            fill.snapTo(0f)
        }
    }
    Column {
        val shape = MaterialTheme.shapes.medium
        Box(modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .drawBehind { drawRect(Rose.copy(alpha = .35f * fillAlpha.value), size = Size(size.width * fill.value, size.height)) }
            .pressMotion(source).indication(source, ripple(color = Rose))
            .semantics {
                role = Role.Button
                if (!enabled) disabled()
                onClick("End session") { if (enabled) accessibleEnd(); enabled }
                customActions = listOf(CustomAccessibilityAction("End session with confirmation") { if (enabled) accessibleEnd(); enabled })
                progressBarRangeInfo = ProgressBarRangeInfo(fill.value, 0f..1f)
            }.focusable(enabled, interactionSource = source).onKeyEvent {
                if (enabled && it.type == KeyEventType.KeyUp && it.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)) {
                    accessibleEnd(); true
                } else false
            }.pointerInput(enabled) {
                if (enabled) detectTapGestures(onPress = { position ->
                    val press = PressInteraction.Press(position)
                    source.emit(press)
                    holding = true
                    fill.snapTo(0f)
                    fillAlpha.snapTo(1f)
                    var released = false
                    var completed = false
                    var recognized = false
                    try {
                        coroutineScope {
                            val started = SystemClock.uptimeMillis()
                            val filling = launch {
                                while (isActive) {
                                    val elapsed = SystemClock.uptimeMillis() - started
                                    fill.snapTo(HoldTiming.endProgress(elapsed))
                                    if (!recognized && HoldTiming.recognized(elapsed)) {
                                        recognized = true; haptic(HapticEvent.HOLD)
                                    }
                                    if (HoldTiming.endComplete(elapsed)) {
                                        completed = true; haptic(HapticEvent.END); end(); break
                                    }
                                    delay(16)
                                }
                            }
                            released = tryAwaitRelease()
                            filling.cancelAndJoin()
                            if (HoldTiming.completeOnRelease(released, completed, SystemClock.uptimeMillis() - started)) {
                                completed = true
                                fill.snapTo(1f)
                                haptic(HapticEvent.END)
                                end()
                            }
                        }
                        if (released && !recognized && !completed) hintRevision++
                    } finally {
                        holding = false
                        withContext(NonCancellable) {
                            source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                        }
                        if (!completed) scope.launch {
                            if (reduced) {
                                fillAlpha.animateTo(0f, Motion.reduced())
                                fill.snapTo(0f)
                            } else fill.animateTo(0f, Motion.settle())
                        }
                    }
                })
            }, contentAlignment = Alignment.Center) {
            Text("End session", color = Rose)
        }
        if (hint) Text("Hold to end", color = Rose, style = MaterialTheme.typography.bodySmall)
    }
}

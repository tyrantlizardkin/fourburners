package app.fourburners.ui.gestures

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import app.fourburners.ui.HapticEvent
import app.fourburners.ui.rememberHaptics
import app.fourburners.ui.motion.pressMotion
import kotlinx.coroutines.*

/** Peek stays in the same window so the original target receives the finger's release. */
fun Modifier.holdToPeek(recipeId: String, onOpen: () -> Unit, onPeek: (Boolean) -> Unit): Modifier = composed {
    val enabled = LocalGestureEnabled.current
    val open by rememberUpdatedState(onOpen)
    val peek by rememberUpdatedState(onPeek)
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    var recognized by remember { mutableStateOf(false) }
    pressMotion(source).indication(source, ripple()).semantics {
        role = Role.Button
        if (!enabled) disabled()
        onClick("Open recipe card") { if (enabled) open(); enabled }
        customActions = listOf(CustomAccessibilityAction("Open recipe card") { if (enabled) open(); enabled })
    }.focusable(enabled, interactionSource = source).onKeyEvent {
        if (enabled && it.type == KeyEventType.KeyUp && it.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)) {
            open(); true
        } else false
    }.pointerInput(recipeId, enabled) {
        if (enabled) detectTapGestures(onTap = { if (!recognized) open() }, onPress = { position ->
            recognized = false
            val press = PressInteraction.Press(position)
            source.emit(press)
            var released = false
            try {
                coroutineScope {
                    val recognition = launch {
                        delay(HoldTiming.RECOGNIZE_MS)
                        recognized = true
                        haptic(HapticEvent.HOLD)
                        peek(true)
                    }
                    released = tryAwaitRelease()
                    recognition.cancelAndJoin()
                }
            } finally {
                peek(false)
                withContext(NonCancellable) {
                    source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                }
            }
        })
    }
}

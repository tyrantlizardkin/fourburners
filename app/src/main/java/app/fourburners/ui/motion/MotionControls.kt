package app.fourburners.ui.motion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import app.fourburners.ui.HapticEvent
import app.fourburners.ui.rememberHaptics
import app.fourburners.ui.theme.Motion
import app.fourburners.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch

@Composable
fun MotionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.medium, colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(onClick, modifier.pressMotion(source), enabled, shape, colors,
        elevation = null, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
fun MotionOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.medium, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(onClick, modifier.pressMotion(source), enabled, shape, colors,
        elevation = null, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
fun MotionTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    TextButton(onClick, modifier.pressMotion(source), shape = MaterialTheme.shapes.small, enabled = enabled, interactionSource = source, content = content)
}

@Composable
fun MotionSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val haptic = rememberHaptics()
    Switch(checked, { next ->
        if (next != checked) {
            onCheckedChange(next)
            haptic(if (next) HapticEvent.TOGGLE_ON else HapticEvent.TOGGLE_OFF)
        }
    }, modifier.pressMotion(source), interactionSource = source)
}

/** App-level reduction also covers Material's stock sheet slide. Dialog retains modal focus/back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotionBottomSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!LocalReduceMotion.current) ModalBottomSheet(onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.extraLarge, tonalElevation = 0.dp, content = content)
    else {
        val alpha = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val dismiss by rememberUpdatedState(onDismissRequest)
        var closing by remember { mutableStateOf(false) }
        val close = {
            if (!closing) {
                closing = true
                scope.launch { alpha.animateTo(0f, Motion.reduced()); dismiss() }
            }
        }
        LaunchedEffect(Unit) { alpha.animateTo(1f, Motion.reduced()) }
        Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }, contentAlignment = Alignment.BottomCenter) {
                Surface(modifier = Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha.value }
                    .pointerInput(Unit) { detectTapGestures {} },
                    shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
                        .verticalScroll(rememberScrollState()), content = content)
                }
            }
        }
    }
}

fun Modifier.motionClickable(enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null,
    accent: Color? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressMotion(source).clickable(source, ripple(color = accent ?: LocalContentColor.current), enabled, onClickLabel, role, onClick)
}

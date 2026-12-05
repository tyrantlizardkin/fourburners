@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.fourburners.ui.motion

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.unit.*
import app.fourburners.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

val LocalSharedMotion = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalMotionVisibility = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalRouteVisibility = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalMotionLookahead = staticCompositionLocalOf<LookaheadScope?> { null }
val LocalTimerOriginY = staticCompositionLocalOf<MutableFloatState?> { null }

@Composable
fun ringingWidth(): Float {
    if (LocalSystemMotionDisabled.current) {
        var wide by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { while (true) { delay(500); wide = !wide } }
        return if (wide) 3f else 1.5f
    }
    val transition = rememberInfiniteTransition(label = "ringing")
    return transition.animateFloat(1.5f, 3f, Motion.ring(), label = "ring border").value
}

fun Modifier.settlePlacement(): Modifier = composed {
    val scope = LocalMotionLookahead.current
    if (scope == null || LocalReduceMotion.current) this
    else animateBounds(scope, boundsTransform = { _, _ -> Motion.settle() })
}

fun Modifier.freeOutline(phase: Float, color: Color = Hairline): Modifier = drawBehind {
    drawRoundRect(color, cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(
        width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()), phase.dp.toPx())))
}

@Composable
fun Modifier.sharedMotion(key: String): Modifier {
    val shared = LocalSharedMotion.current
    val visibility = if (key.startsWith("recipe:")) LocalRouteVisibility.current ?: LocalMotionVisibility.current else LocalMotionVisibility.current
    if (LocalReduceMotion.current || shared == null || visibility == null) return this
    return with(shared) {
        this@sharedMotion.sharedBounds(rememberSharedContentState(key), visibility,
            boundsTransform = { _, _ -> if (key.startsWith("timer:")) Motion.timerTravel() else Motion.settle() },
            enter = fadeIn(Motion.fadeIn()), exit = fadeOut(Motion.fadeOut()))
    }
}

fun Modifier.pressMotion(source: InteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReduceMotion.current
    val scale by animateFloatAsState(if (pressed && !reduced) .97f else 1f,
        if (reduced) Motion.reduced() else Motion.press(), label = "press")
    val alpha by animateFloatAsState(if (pressed && reduced) .8f else 1f, Motion.reduced(), label = "press fade")
    graphicsLayer { scaleX = if (reduced) 1f else scale; scaleY = scaleX; this.alpha = alpha }
}

@Composable
fun RollingText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified, increasing: Boolean = true) {
    val reduced = LocalReduceMotion.current
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        text.forEachIndexed { index, char ->
            key(index) {
                AnimatedContent(targetState = char, transitionSpec = {
                    val transform = if (reduced) fadeIn(Motion.reduced()) togetherWith fadeOut(Motion.reduced())
                    else (slideInVertically(Motion.digits()) { if (increasing) it else -it } + fadeIn(Motion.digits())) togetherWith
                        (slideOutVertically(Motion.digits()) { if (increasing) -it else it } + fadeOut(Motion.digits()))
                    transform.using(null)
                }, label = "digit $index") { Text(it.toString(), style = style, color = color) }
            }
        }
    }
}

@Composable
fun ClockLabel(clockMode: Boolean, index: Int = 0, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    var previous by remember { mutableStateOf(clockMode) }
    val rotation = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(clockMode, reduced) {
        alpha.snapTo(1f)
        if (reduced) rotation.snapTo(0f)
        if (previous != clockMode) {
            if (reduced) { alpha.snapTo(0f); alpha.animateTo(1f, Motion.reduced()) }
            else { rotation.snapTo(-90f); rotation.animateTo(0f, Motion.flip(index * 20)) }
        }
        previous = clockMode
    }
    Box(Modifier.graphicsLayer { rotationX = if (reduced) 0f else rotation.value; this.alpha = alpha.value; cameraDistance = 12 * density }) { content() }
}

@Composable
fun SettlingText(text: String, modeKey: Boolean, style: TextStyle, color: Color) {
    val reduced = LocalReduceMotion.current
    key(modeKey) {
        AnimatedContent(text, transitionSpec = {
            val transform = if (reduced) fadeIn(Motion.reduced()) togetherWith fadeOut(Motion.reduced()) else
                (slideInVertically(Motion.settle()) { it / 2 } + fadeIn(Motion.fadeIn())) togetherWith fadeOut(Motion.fadeOut())
            transform.using(null)
        }, label = "projected time") { Text(it, style = style, color = color) }
    }
}

@Composable
fun Arriving(index: Int = 0, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    val distance = with(LocalDensity.current) { 32.dp.roundToPx() }
    val exitDistance = with(LocalDensity.current) { (-24).dp.roundToPx() }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!reduced) delay(index * 60L); visible = true }
    AnimatedVisibility(visible, enter = Motion.enter(reduced, distance), exit = Motion.exit(reduced, exitDistance), content = { content() })
}

fun Modifier.settleSize(): Modifier = composed {
    // Reduced mode must not animate layout dimensions.
    if (LocalReduceMotion.current) this else animateContentSize(Motion.settle())
}

@Composable
fun TimerArrival(animate: Boolean = true, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    val origin = LocalTimerOriginY.current
    var rowY by remember { mutableFloatStateOf(0f) }
    var arrived by remember { mutableStateOf(!animate) }
    val scale by animateFloatAsState(if (arrived || reduced) 1f else .8f,
        if (reduced) Motion.reduced() else Motion.arrive(), label = "timer arrival")
    val alpha by animateFloatAsState(if (arrived) 1f else 0f,
        if (reduced) Motion.reduced() else Motion.fadeIn(), label = "timer arrival fade")
    val travel by animateFloatAsState(if (arrived) 1f else 0f,
        if (reduced) Motion.reduced() else Motion.arrive(), label = "timer origin")
    LaunchedEffect(Unit) { arrived = true }
    Box(Modifier.onGloballyPositioned { rowY = it.positionInRoot().y }.graphicsLayer {
        scaleX = if (reduced) 1f else scale; scaleY = scaleX; this.alpha = alpha
        translationY = if (reduced || origin == null || !animate) 0f else (origin.value - rowY) * (1f - travel)
        transformOrigin = TransformOrigin(.5f, 0f)
    }) { content() }
}

@Composable
fun EndingTimer(ending: Boolean = true, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    val scale = remember { Animatable(1f) }
    LaunchedEffect(ending, reduced) {
        if (ending && !reduced) {
            scale.snapTo(1f)
            withTimeoutOrNull(MotionPolicy.TimerPulseMs / 2) { scale.animateTo(1.05f, Motion.arrive()) }
            scale.snapTo(1.05f)
            withTimeoutOrNull(MotionPolicy.TimerPulseMs / 2) { scale.animateTo(1f, Motion.arrive()) }
            scale.snapTo(1f)
        }
        else scale.snapTo(1f)
    }
    Box(Modifier.graphicsLayer { scaleX = if (reduced) 1f else scale.value; scaleY = scaleX }) { content() }
}

@Composable
fun ExtensionBump(revision: Any?, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    var previous by remember { mutableStateOf(revision) }
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(revision, reduced) {
        alpha.snapTo(1f)
        if (reduced) scale.snapTo(1f)
        if (revision != previous) {
            if (reduced) { alpha.snapTo(.5f); alpha.animateTo(1f, Motion.reduced()) }
            else { scale.snapTo(1.12f); scale.animateTo(1f, Motion.arrive()) }
        }
        previous = revision
    }
    Box(Modifier.graphicsLayer { scaleX = if (reduced) 1f else scale.value; scaleY = scaleX; this.alpha = alpha.value }) { content() }
}

@Composable
fun <T> AmountChange(value: T, index: Int = 0, content: @Composable (T) -> Unit) {
    val reduced = LocalReduceMotion.current
    Crossfade(value, animationSpec = if (reduced) Motion.reduced() else Motion.fadeIn(MotionPolicy.amountDelay(index)), label = "amount", content = content)
}

fun Modifier.recipeGrowth(): Modifier = composed {
    if (LocalReduceMotion.current) this else animateContentSize(Motion.arrive())
}

@Composable
fun DrawnCheck(modifier: Modifier = Modifier, color: Color = Foreground) {
    val reduced = LocalReduceMotion.current
    val length = remember { Animatable(0f) }
    LaunchedEffect(Unit) { length.animateTo(1f, if (reduced) Motion.reduced() else Motion.check()) }
    Canvas(modifier.size(18.dp)) {
        val points = listOf(Offset(size.width * .15f, size.height * .5f), Offset(size.width * .4f, size.height * .75f), Offset(size.width * .85f, size.height * .2f))
        if (reduced) drawPath(Path().apply { moveTo(points[0].x, points[0].y); lineTo(points[1].x, points[1].y); lineTo(points[2].x, points[2].y) }, color.copy(alpha = length.value), style = Stroke(2.dp.toPx()))
        else {
            val t = length.value * 2f
            val path = Path().apply {
                moveTo(points[0].x, points[0].y)
                val first = points[0] + (points[1] - points[0]) * t.coerceAtMost(1f)
                lineTo(first.x, first.y)
                if (t > 1) { val second = points[1] + (points[2] - points[1]) * (t - 1); lineTo(second.x, second.y) }
            }
            drawPath(path, color, style = Stroke(2.dp.toPx()))
        }
    }
}

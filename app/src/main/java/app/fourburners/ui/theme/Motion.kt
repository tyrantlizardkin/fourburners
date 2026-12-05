package app.fourburners.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Rect
import app.fourburners.model.Session
import app.fourburners.model.Kind
import app.fourburners.model.Status

object MotionPolicy {
    fun reduced(appSetting: Boolean, systemScale: Float) = appSetting || systemScale == 0f
    fun amountDelay(index: Int) = index.coerceIn(0, 7) * 15
    const val TimerPulseMs = 200L
    fun endedTimerIds(previous: Session, next: Session): Set<String> {
        if (previous.startedAtMs != next.startedAtMs || previous.plan != next.plan) return emptySet()
        return next.plan.steps.filter { it.kind == Kind.PASSIVE &&
            previous.steps[it.id]?.status == Status.RUNNING && next.steps[it.id]?.status == Status.DONE }
            .map { it.id }.toSet()
    }
}

val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalSystemMotionDisabled = staticCompositionLocalOf { false }

/** All motion durations and easing live here; screens choose purpose, never new timings. */
object Motion {
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = .8f, stiffness = 600f)
    fun <T> arrive(): FiniteAnimationSpec<T> = spring(dampingRatio = .55f, stiffness = 350f)
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)
    fun <T> fadeIn(delay: Int = 0): FiniteAnimationSpec<T> = tween(200, delayMillis = delay)
    fun <T> fadeOut(): FiniteAnimationSpec<T> = tween(120)
    fun <T> reduced(): FiniteAnimationSpec<T> = tween(120)
    fun <T> digits(): FiniteAnimationSpec<T> = tween(120, easing = LinearEasing)
    fun <T> check(): FiniteAnimationSpec<T> = tween(200)
    fun reject(): FiniteAnimationSpec<Float> = keyframes {
        durationMillis = 180
        0f at 0
        -4f at 45
        4f at 90
        0f at 180
    }
    fun timerTravel(): FiniteAnimationSpec<Rect> = tween(200)
    fun <T> flip(delay: Int = 0): FiniteAnimationSpec<T> = tween(200, delayMillis = delay)
    fun <T> ambient(): InfiniteRepeatableSpec<T> = infiniteRepeatable(tween(2000, easing = LinearEasing))
    fun <T> ring(): InfiniteRepeatableSpec<T> = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse)
    fun enter(reduced: Boolean, distance: Int = 32, delay: Int = 0): EnterTransition =
        if (reduced) fadeIn(animationSpec = reduced()) else
            fadeIn(animationSpec = fadeIn(delay)) + slideInVertically(animationSpec = arrive<IntOffset>()) { distance }
    fun exit(reduced: Boolean, distance: Int = -24): ExitTransition = if (reduced) fadeOut(animationSpec = reduced()) else
        fadeOut(animationSpec = fadeOut()) + slideOutVertically(animationSpec = settle<IntOffset>()) { distance }
    fun screen(reduced: Boolean, slide: Boolean, distance: Int = 32): ContentTransform =
        (if (slide && !reduced) fadeIn(animationSpec = fadeIn()) +
            slideInVertically(animationSpec = settle()) { it } else fadeIn(animationSpec = if (reduced) reduced() else fadeIn())) togetherWith
            fadeOut(animationSpec = if (reduced) reduced() else fadeOut())
}

@Composable
fun MotionProvider(appReduced: Boolean, content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    fun scale() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    var systemScale by remember(resolver) { mutableFloatStateOf(scale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { systemScale = scale() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        systemScale = scale()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    CompositionLocalProvider(LocalReduceMotion provides MotionPolicy.reduced(appReduced, systemScale),
        LocalSystemMotionDisabled provides (systemScale == 0f), content = content)
}

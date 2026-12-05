@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.fourburners.ui.motion

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import app.fourburners.ui.theme.*
import app.fourburners.ui.Screen
import app.fourburners.ui.screens.*
import app.fourburners.engine.SessionEngine
import app.fourburners.model.*
import kotlinx.coroutines.delay

@Composable
fun DebugGalleryHost(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    if (!open) { content(); return }
    BackHandler { onClose() }
    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MotionTextButton(onClose) { Text("‹ Back") }
        Text("Motion gallery", style = MaterialTheme.typography.headlineLarge)
        Text(if (LocalReduceMotion.current) "Reduced motion: fades only; ringing continues." else "Production motion components and tokens.", color = Muted)
        GalleryEffect.entries.forEach { effect ->
            var replay by remember { mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth().border(1.dp, Hairline, MaterialTheme.shapes.medium).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(effect.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    MotionTextButton({ replay++ }) { Text("Replay") }
                }
                key(replay) { GalleryDemo(effect) }
            }
        }
    }
}

/** Each Replay mounts the real screen with an isolated, in-memory cook; nothing is persisted. */
@Composable
private fun GalleryDemo(effect: GalleryEffect) {
    var frame by remember { mutableStateOf(GalleryTimeline.initial(effect)) }
    val session = frame.session
    val plan = session.plan
    val now = frame.nowMs
    val clock = remember { derivedStateOf { frame.nowMs } }
    val clockMode = frame.clockMode
    val servings = frame.servings
    val route = frame.route
    LaunchedEffect(Unit) { delay(500); frame = GalleryTimeline.replay(effect, frame) }
    if (effect == GalleryEffect.PRESS) { MotionButton({}) { Text("Press me") }; return }
    Box(Modifier.fillMaxWidth().height(440.dp).border(1.dp, Hairline, MaterialTheme.shapes.medium)) {
        when (effect) {
            GalleryEffect.RECIPE, GalleryEffect.SERVINGS -> RecipeScreen(plan, "veg", session, clock,
                servings, false, true, clockMode, "Recipe demo", {},
                { frame = frame.copy(servings = (servings + it * .5).coerceIn(.5, 16.0)) }, { frame = frame.copy(servings = 4.0) }, {}, {})
            GalleryEffect.DONE_TILES -> DoneScreen(session, {})
            else -> MotionNavigation(route, 0f) { screen ->
                when (screen) {
                    Screen.Kitchen -> KitchenScreen(session, clock, clockMode) { frame = frame.copy(route = Screen.Live) }
                    Screen.Schedule -> ScheduleScreen(session, 0L, { frame = frame.copy(route = Screen.Live) }, clockMode, clock = clock)
                    is Screen.Recipe -> RecipeScreen(plan, screen.recipeId, session, clock,
                        servings, false, true, clockMode, "Back to demo", { frame = frame.copy(route = Screen.Live) },
                        { frame = frame.copy(servings = (servings + it * .5).coerceIn(.5, 16.0)) }, { frame = frame.copy(servings = 4.0) }, {}, {})
                    else -> LiveScreen(session, 0L,
                        onDone = { frame = frame.copy(session = SessionEngine.done(session, it, now)) },
                        onStartEarly = { frame = frame.copy(session = SessionEngine.startEarly(session, now)) },
                        onExtend = { id, sec -> frame = frame.copy(session = SessionEngine.extend(session, id, sec, now)) },
                        onAcknowledge = { frame = frame.copy(session = SessionEngine.acknowledge(session, it, now)) },
                        onUndo = { frame = frame.copy(session = SessionEngine.undo(session, now)) },
                        onViewSchedule = { frame = frame.copy(route = Screen.Schedule) }, showClockTimes = clockMode,
                        onToggleClockTimes = { frame = frame.copy(clockMode = !clockMode) }, clock = clock,
                        onKitchen = { frame = frame.copy(route = Screen.Kitchen) }, onOpenRecipe = { frame = frame.copy(route = Screen.Recipe(it, Screen.Live)) })
                }
            }
        }
    }
}


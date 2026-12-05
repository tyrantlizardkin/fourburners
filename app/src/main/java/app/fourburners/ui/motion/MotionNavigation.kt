@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.fourburners.ui.motion

import androidx.compose.animation.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.fourburners.ui.Screen
import app.fourburners.ui.gestures.LocalGestureEnabled
import app.fourburners.ui.theme.*

@Composable
fun MotionNavigation(screen: Screen, backProgress: Float, content: @Composable (Screen) -> Unit) {
    val reduced = LocalReduceMotion.current
    val gestureEnabled = LocalGestureEnabled.current
    val distance = with(LocalDensity.current) { 32.dp.roundToPx() }
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedMotion provides this) {
            AnimatedContent(screen, transitionSpec = {
                Motion.screen(reduced, targetState == Screen.Schedule || targetState == Screen.Kitchen, distance).using(null)
            }, modifier = Modifier.fillMaxSize(), label = "screen") { route ->
                CompositionLocalProvider(LocalMotionVisibility provides this, LocalRouteVisibility provides this,
                    LocalGestureEnabled provides (gestureEnabled && route == screen)) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        if (reduced) alpha = 1f - backProgress * .25f
                        else { translationX = size.width * backProgress * .2f; scaleX = 1f - backProgress * .05f; scaleY = scaleX }
                    }) { content(route) }
                }
            }
        }
    }
}

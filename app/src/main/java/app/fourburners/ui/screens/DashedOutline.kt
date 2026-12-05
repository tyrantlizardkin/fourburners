package app.fourburners.ui.screens

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.animation.core.*
import androidx.compose.ui.composed
import app.fourburners.ui.theme.*
import app.fourburners.ui.motion.freeOutline

internal fun Modifier.dashedOutline(color: Color): Modifier = composed {
    val reduced = LocalReduceMotion.current
    val phase = if (reduced) remember { mutableFloatStateOf(0f) } else {
        val transition = rememberInfiniteTransition(label = "free drift")
        transition.animateFloat(0f, 14f, Motion.ambient(), label = "dash offset")
    }
    freeOutline(phase.value, color)
}

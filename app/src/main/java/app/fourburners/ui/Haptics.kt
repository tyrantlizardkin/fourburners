package app.fourburners.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

enum class HapticEvent { CONFIRM, TICK, HOLD, TOGGLE_ON, TOGGLE_OFF, REJECT, END }
val LocalRejectionRevision = staticCompositionLocalOf { 0 }

object Haptics {
    /** Older platforms receive the nearest available feedback, without bypassing user settings. */
    fun constant(event: HapticEvent, sdk: Int): Int = when (event) {
        HapticEvent.CONFIRM -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        HapticEvent.TICK -> HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.HOLD -> HapticFeedbackConstants.LONG_PRESS
        HapticEvent.TOGGLE_ON -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.TOGGLE_OFF -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.REJECT -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        HapticEvent.END -> HapticFeedbackConstants.CONTEXT_CLICK
    }
}

@Composable
fun rememberHaptics(): (HapticEvent) -> Unit {
    val view = LocalView.current
    return remember(view) { { event -> view.performHapticFeedback(Haptics.constant(event, Build.VERSION.SDK_INT)) } }
}

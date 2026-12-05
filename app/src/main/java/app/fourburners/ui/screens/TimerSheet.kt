package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fourburners.format.Times
import app.fourburners.ui.theme.Muted

/** The session owns the end time; shortening may be clamped or refused by the engine. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun TimerSheet(
    stepTitle: String, timerLabel: String?, endMs: Long,
    showClockTimes: Boolean, clock: State<Long>, recipeName: String?, onOpenRecipe: () -> Unit,
    onExtend: (Int) -> Unit, onDismiss: () -> Unit,
) {
    MotionBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stepTitle.ifBlank { timerLabel ?: "Timer" }, style = MaterialTheme.typography.headlineSmall)
            val end = if (showClockTimes) "Ends at ${clockTime(endMs)}"
                else "Ends in ${Times.countdown(((endMs - clock.value) / 1000L).toInt())}"
            ClockLabel(showClockTimes) { Text(end, style = MaterialTheme.typography.bodyLarge, color = Muted) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(-60 to "−1 min", 60 to "+1 min", 300 to "+5 min").forEach { (sec, label) ->
                    MotionButton(onClick = { onExtend(sec) }, modifier = Modifier.weight(1f).height(72.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)) { Text(label, fontSize = 20.sp) }
                }
            }
            if (recipeName != null) MotionTextButton(onClick = onOpenRecipe, modifier = Modifier.heightIn(min = 56.dp)) {
                Text("Open recipe: $recipeName")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

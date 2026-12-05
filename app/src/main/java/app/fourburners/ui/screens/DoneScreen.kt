package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import app.fourburners.ui.durationLabel
import app.fourburners.ui.totalLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fourburners.ui.CookingTimes
import app.fourburners.format.Times
import app.fourburners.ui.theme.Aqua
import app.fourburners.ui.theme.Amber
import app.fourburners.ui.theme.Background
import app.fourburners.ui.theme.Foreground
import app.fourburners.ui.theme.Muted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoneScreen(
    session: app.fourburners.model.Session,
    onClose: () -> Unit,
    showClockTimes: Boolean = false,
    onOpenRecipe: (String) -> Unit = {},
    onSavedMeals: () -> Unit = {},
) {
    val summary = CookingTimes.summary(session)
    val elapsedSec = summary.elapsedSec
    val totalPlannedSec = summary.plannedSec
    val diffSec = summary.diffSec

    Column(
        modifier = Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Overline
        Text("Done", style = MaterialTheme.typography.labelLarge.copy(color = Aqua, fontWeight = FontWeight.SemiBold))

        Spacer(Modifier.height(8.dp))

        // Main title
        Text("Everything is ready.", style = MaterialTheme.typography.displayMedium.copy(color = Foreground, fontWeight = FontWeight.Bold))

        Spacer(Modifier.height(24.dp))

        // Stat tiles
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Arriving(0) { StatTile("Took", totalLabel(elapsedSec)) }
            Arriving(1) { StatTile("Planned", totalLabel(totalPlannedSec)) }
            val diffColor = if (diffSec > 0) Amber else Foreground
            Arriving(2) { StatTile("Diff", if (diffSec > 0) "+${durationLabel(diffSec)}" else if (diffSec < 0) "−${durationLabel(-diffSec)}" else durationLabel(0), color = diffColor) }
        }

        Spacer(Modifier.height(24.dp))

        // One line info
        val startTime = clockTime(session.startedAtMs)
        ClockLabel(showClockTimes) { Text("${if (showClockTimes) "Started $startTime · " else ""}${totalLabel(summary.activeSec)} hands-on · ${totalLabel(summary.freeSec)} free", style = MaterialTheme.typography.bodyMedium.copy(color = Muted)) }

        Spacer(Modifier.height(32.dp))

        RecipeChips(session.plan, shortNames = true, onOpenRecipe = onOpenRecipe)
        Spacer(Modifier.height(16.dp))

        // Close button
        MotionButton(onClick = onClose, modifier = Modifier.width(200.dp).height(56.dp)) {
            Text("Close")
        }
        Text("Choose whether to save this meal when you close.", color = Muted,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        MotionTextButton(onClick = onSavedMeals, modifier = Modifier.height(56.dp)) { Text("Saved meals") }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: androidx.compose.ui.graphics.Color = Foreground) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium.copy(color = color, fontWeight = FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(color = Muted))
    }
}

package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fourburners.engine.SessionEngine
import app.fourburners.engine.ToolChanges
import app.fourburners.format.Times
import app.fourburners.model.Session
import app.fourburners.ui.KitchenText
import app.fourburners.ui.theme.*

/** What every tool is doing right now, and the next changes the projection expects (§9.6). */
@Composable
fun KitchenScreen(session: Session, clock: State<Long>, showClockTimes: Boolean, onBack: () -> Unit) {
    // Recomputed each second; the rows only recompose when a tool or a projected time changes.
    val tools by remember(session) { derivedStateOf { SessionEngine.toolStates(session, clock.value) } }
    val changes by remember(session) { derivedStateOf { ToolChanges.upcoming(session, clock.value) } }
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val time = { ms: Long ->
        if (showClockTimes) Times.clock(ms, is24h = is24h)
        else Times.offset(((ms - session.startedAtMs) / 1000L).toInt())
    }
    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MotionTextButton(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp)) { Text("‹ Live") }
        Text("Kitchen", style = MaterialTheme.typography.headlineSmall)
        tools.forEachIndexed { index, tool ->
            val user = session.plan.steps.firstOrNull { it.id == tool.occupiedBy.firstOrNull() }
            val shape = RoundedCornerShape(14.dp)
            val row = if (user == null) Modifier.background(Surface, shape)
                else Modifier.background(recipeTint(session.plan, user.recipe), shape)
                    .border(1.5.dp, recipeAccent(session.plan, user.recipe), shape)
            Column(Modifier.fillMaxWidth().then(row).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tool.tool.name, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall)
                    if (tool.state.isNotEmpty()) Text(tool.state, Modifier.background(Background, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
                }
                ClockLabel(showClockTimes, index) { Text(KitchenText.line(session, tool, time), color = Muted, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        if (changes.isNotEmpty()) {
            Text("Coming up", Modifier.padding(top = 8.dp), color = Muted, style = MaterialTheme.typography.labelMedium)
            changes.forEachIndexed { index, change -> ClockLabel(showClockTimes, tools.size + index) { Text(KitchenText.change(change, time), style = MaterialTheme.typography.bodyMedium) } }
        }
    }
}

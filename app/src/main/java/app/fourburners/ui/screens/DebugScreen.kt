package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.fourburners.engine.SessionEngine
import app.fourburners.model.Session
import app.fourburners.ui.theme.MonoFont

@Composable
fun DebugScreen(session: Session, nowMs: Long, onDone: (String) -> Unit, onBack: () -> Unit) {
    val view = SessionEngine.view(session, nowMs)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MotionTextButton(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp)) { Text("‹ Live") }
        Text("Engine debug", style = MaterialTheme.typography.headlineSmall)
        Text("Elapsed ${SessionEngine.elapsedSec(session, nowMs)} s\nSlip ${session.slipSec} s\n$view", fontFamily = MonoFont)
        (listOfNotNull(view.nowStepId) + view.interruptIds).distinct().forEach { id ->
            MotionButton(onClick = { onDone(id) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Done: $id") }
        }
        SessionEngine.project(session, nowMs).forEach { ps ->
            Text("${ps.stepId}: ${session.steps.getValue(ps.stepId).status}\n${ps.startMs} → ${ps.endMs}", fontFamily = MonoFont)
        }
        SessionEngine.toolStates(session, nowMs).forEach { Text(it.toString(), fontFamily = MonoFont) }
    }
}

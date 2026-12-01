package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import app.fourburners.engine.*
import app.fourburners.format.Times
import app.fourburners.model.*
import app.fourburners.ui.theme.*

@Composable
fun ScheduleScreen(session: Session, nowMs: Long, onBack: () -> Unit, showClockTimes: Boolean = false) {
    val projected = SessionEngine.project(session, nowMs).sortedBy { it.startMs }
    val nowId = SessionEngine.view(session, nowMs).nowStepId
    val gaps = buildList {
        var coveredThrough = session.startedAtMs
        projected.filter { ps -> session.plan.steps.first { it.id == ps.stepId }.kind == Kind.ACTIVE }
            .forEach { ps ->
                val seconds = ((ps.startMs - coveredThrough) / 1000L).toInt()
                if (seconds >= 120) add(ThenItem(null, coveredThrough, ps.startMs, seconds))
                coveredThrough = maxOf(coveredThrough, ps.endMs)
            }
    }
    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp)) { Text("‹ Live") }
        Text("Full schedule", style = MaterialTheme.typography.headlineSmall)
        session.plan.recipes.forEach { recipe -> Text(recipe.short ?: recipe.name, color = recipeColor(session, recipe.id)) }
        val shownGaps = mutableSetOf<Long>()
        projected.forEach { ps ->
            gaps.filter { it.endMs <= ps.startMs && it.startMs !in shownGaps }.forEach { gap ->
                shownGaps += gap.startMs
                Text("– – Free for ${Times.duration(gap.freeSec)} – –", Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Muted)
            }
            val step = session.plan.steps.first { it.id == ps.stepId }
            val state = session.steps.getValue(step.id)
            val isDone = state.status == Status.DONE
            val isNow = step.id == nowId
            val start = state.startedAtMs ?: ps.startMs
            val color = recipeColor(session, step.recipe)
            val rowModifier = Modifier.fillMaxWidth().alpha(if (isDone) .45f else 1f)
                .then(if (isNow) Modifier.border(1.5.dp, color, RoundedCornerShape(8.dp)) else Modifier)
                .padding(8.dp)
            Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
                Text(if (showClockTimes) clockTime(start) else Times.offset(((start - session.startedAtMs) / 1000L).toInt()),
                    modifier = Modifier.width(if (showClockTimes) 80.dp else 48.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                Box(Modifier.width(4.dp).height(32.dp).background(color))
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    val recipe = session.plan.recipes.firstOrNull { it.id == step.recipe }
                    recipe?.let { Text(it.short ?: it.name, color = Muted, style = MaterialTheme.typography.labelSmall) }
                    Text(step.title, style = MaterialTheme.typography.bodyMedium)
                }
                val tag = when {
                    isDone -> "done"
                    state.status == Status.RUNNING && step.kind == Kind.PASSIVE -> Times.countdown(((ps.endMs - nowMs) / 1000L).toInt())
                    isNow -> "Now"
                    state.status == Status.RUNNING -> "running"
                    else -> Times.duration(step.durationSec)
                }
                Text(tag, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        val finish = projected.maxOfOrNull { it.endMs } ?: nowMs
        Text("${if (showClockTimes) clockTime(finish) else Times.offset(((finish - session.startedAtMs) / 1000L).toInt())}  Everything is ready", color = Aqua, style = MaterialTheme.typography.titleMedium)
    }
}

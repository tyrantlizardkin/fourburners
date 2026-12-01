package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fourburners.format.Times
import app.fourburners.model.*
import app.fourburners.parse.PlanError
import app.fourburners.ui.CookingTimes
import app.fourburners.ui.theme.*

@Composable
fun ImportScreen(plan: Plan?, errors: List<PlanError>, onStartCooking: () -> Unit,
    onCancel: () -> Unit, onPasteCorrected: () -> Unit,
    nowMs: Long = System.currentTimeMillis(), receivedText: String = "",
    showClockTimes: Boolean = false, onToggleClockTimes: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (plan != null && errors.isEmpty()) {
            val total = CookingTimes.plannedSec(plan)
            Text("New cook plan", color = Muted, style = MaterialTheme.typography.labelLarge)
            Text(plan.title ?: "Untitled plan", style = MaterialTheme.typography.headlineSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("Total", Times.total(total))
                Stat("Hands-on", Times.total(plan.steps.filter { it.kind == Kind.ACTIVE }.sumOf { it.durationSec }))
                Stat("Steps", plan.steps.size.toString())
            }
            Text("Start now, ready at ${clockTime(nowMs + total * 1000L)}", color = Aqua)
            Text("${plan.recipes.size} recipes", color = Muted, style = MaterialTheme.typography.labelLarge)
            plan.recipes.forEachIndexed { index, recipe ->
                Row(Modifier.fillMaxWidth().background(RecipeColors[index % RecipeColors.size].copy(alpha = .2f), RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(RecipeColors[index % RecipeColors.size], RoundedCornerShape(8.dp)))
                    Text(recipe.name, Modifier.padding(start = 8.dp))
                }
            }
            Surface(shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    plan.steps.sortedBy { it.plannedStartSec }.forEach { step ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (showClockTimes) clockTime(nowMs + step.plannedStartSec * 1000L) else Times.offset(step.plannedStartSec), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.width(if (showClockTimes) 78.dp else 44.dp))
                            val index = plan.recipes.indexOfFirst { it.id == step.recipe }
                            Box(Modifier.size(8.dp).background(if (index >= 0) RecipeColors[index % RecipeColors.size] else Muted, RoundedCornerShape(8.dp)))
                            Text(step.title, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Text(if (step.kind == Kind.PASSIVE) "timer ${Times.duration(step.durationSec)}" else Times.duration(step.durationSec), style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Show clock times", Modifier.weight(1f))
                Switch(checked = showClockTimes, onCheckedChange = { onToggleClockTimes() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Cancel") }
                Button(onClick = onStartCooking, modifier = Modifier.weight(2f).heightIn(min = 56.dp)) { Text("Start cooking") }
            }
        } else {
            Text("Plan not loaded", color = Rose, style = MaterialTheme.typography.labelLarge)
            Text(errors.firstOrNull()?.message ?: "No cook plan was found.", style = MaterialTheme.typography.headlineSmall, color = Rose)
            Surface(shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    errors.forEach { Text("Rule ${it.rule}: ${it.message}", color = Rose) }
                }
            }
            Text("Nothing was changed.", color = Muted)
            Text("What was received", style = MaterialTheme.typography.titleMedium)
            Text(receivedText.take(300), fontFamily = MonoFont, style = MaterialTheme.typography.bodySmall)
            Text("${receivedText.length} characters", color = Muted)
            Button(onClick = onPasteCorrected, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Paste a corrected plan") }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Close") }
        }
    }
}
@Composable private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
    }
}

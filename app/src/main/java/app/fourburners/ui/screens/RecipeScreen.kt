package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fourburners.engine.IngredientState
import app.fourburners.engine.ProjectedStep
import app.fourburners.engine.SessionEngine
import app.fourburners.format.Times
import app.fourburners.model.Ingredient
import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Session
import app.fourburners.model.Status
import app.fourburners.model.Step
import app.fourburners.recipe.Amounts
import app.fourburners.recipe.CardStep
import app.fourburners.recipe.recipeCard
import app.fourburners.ui.CookingTimes
import app.fourburners.ui.theme.*

/**
 * One recipe by itself, ingredients under the step that uses them (§9.7, §9.8). Read-only:
 * [session] only drives the progress display, and is null for a plan that has not started.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(
    plan: Plan, recipeId: String, session: Session?, clock: State<Long>,
    chosenServings: Double?, gramsMode: Boolean, trackProgress: Boolean, showClockTimes: Boolean,
    backLabel: String, onBack: () -> Unit,
    onStepServings: (Int) -> Unit, onResetServings: () -> Unit,
    onGramsMode: (Boolean) -> Unit, onTrackProgress: (Boolean) -> Unit,
) {
    val card = remember(plan, recipeId) { recipeCard(plan, recipeId) } ?: return
    val accent = recipeAccent(plan, recipeId)
    val tint = recipeTint(plan, recipeId)
    val base = card.recipe.servings
    val factor = Amounts.factor(chosenServings, base)
    val noUses = card.steps.all { it.ingredients.isEmpty() }
    var expanded by rememberSaveable(session == null, noUses) { mutableStateOf(session == null || noUses) }
    val tracking = session != null && trackProgress
    // Recomputed each second, but readers only recompose when a projected time actually moves.
    val projected by remember(session) { derivedStateOf {
        session?.let { s -> SessionEngine.project(s, clock.value).associateBy { it.stepId } }.orEmpty()
    } }
    val ingredientStates = if (tracking) SessionEngine.ingredientStates(requireNotNull(session), recipeId) else emptyMap()

    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 44.dp)) { Text(backLabel) }
        Column {
            Text("Recipe · ${Times.total(card.handsOnSec)} hands on · ${Times.total(card.totalSec)} total".uppercase(),
                color = accent, style = MaterialTheme.typography.labelSmall)
            Text(card.recipe.name, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp,
                style = MaterialTheme.typography.headlineLarge)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (base != null) "Serves" else "Scale", style = MaterialTheme.typography.bodyMedium)
                StepperButton("−", if (base != null) "Half a serving fewer" else "Scale down by half") { onStepServings(-1) }
                Text(if (base != null) Amounts.format(chosenServings ?: base) else "×${Amounts.decimal(chosenServings ?: 1.0)}",
                    Modifier.widthIn(min = 32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                StepperButton("+", if (base != null) "Half a serving more" else "Scale up by half") { onStepServings(1) }
                if (chosenServings != null) TextButton(onClick = onResetServings, modifier = Modifier.heightIn(min = 44.dp)) { Text("Reset") }
            }
            Row(Modifier.background(Surface, RoundedCornerShape(8.dp)).padding(3.dp)) {
                ModeOption("As written", !gramsMode) { onGramsMode(false) }
                ModeOption("Grams", gramsMode) { onGramsMode(true) }
            }
        }
        Amounts.scaledNote(chosenServings, base)?.let {
            Text(it, color = Amber, style = MaterialTheme.typography.bodySmall)
        }

        if (card.recipe.ingredients.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { expanded = !expanded }.heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("All ingredients (${card.recipe.ingredients.size})", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
                Text(if (expanded) "Hide" else "Show", color = Aqua, style = MaterialTheme.typography.labelLarge)
            }
            if (expanded) Column(Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(12.dp)).padding(12.dp)) {
                card.recipe.ingredients.forEach { ingredient ->
                    IngredientRow(ingredient, factor, gramsMode,
                        Modifier.alpha(if (ingredientStates[ingredient.id] == IngredientState.DONE) .45f else 1f))
                }
            }
        }

        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Steps", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (session != null) {
                Text("Track progress", Modifier.padding(end = 8.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                Switch(checked = trackProgress, onCheckedChange = onTrackProgress)
            }
        }
        Column {
            card.steps.forEachIndexed { index, cardStep ->
                val status = if (tracking) session.steps[cardStep.step.id]?.status else null
                StepNode(cardStep, index + 1, last = index == card.steps.lastIndex, accent, tint, status,
                    isNow = status == Status.RUNNING && cardStep.step.kind == Kind.ACTIVE,
                    factor, gramsMode, plan, session, projected[cardStep.step.id], clock, showClockTimes)
            }
        }

        if (card.alsoNeeded.isNotEmpty() && card.steps.any { it.ingredients.isNotEmpty() }) {
            Text("Also needed", style = MaterialTheme.typography.titleSmall)
            Column { card.alsoNeeded.forEach { IngredientRow(it, factor, gramsMode) } }
        }
        card.recipe.notes?.takeIf { it.isNotBlank() }?.let {
            Text("Notes", style = MaterialTheme.typography.titleSmall)
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        if (gramsMode) Text("Weights for cups, spoons and whole items are estimates.", color = Muted,
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable private fun StepperButton(label: String, description: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.size(44.dp).semantics { contentDescription = description },
        shape = CircleShape, contentPadding = PaddingValues(0.dp)) { Text(label, fontSize = 18.sp) }
}

@Composable private fun ModeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) Hairline else Color.Transparent)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
        .heightIn(min = 38.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Foreground else Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable private fun IngredientRow(ingredient: Ingredient, factor: Double, gramsMode: Boolean, modifier: Modifier = Modifier) {
    val line = Amounts.line(ingredient, factor, gramsMode)
    Row(modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(line.amount, Modifier.widthIn(min = 52.dp), textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall)
        Text(buildAnnotatedString {
            append(line.name)
            line.aside?.takeIf { it.isNotBlank() }?.let { withStyle(SpanStyle(color = Muted)) { append(" ($it)") } }
        }, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun StepNode(
    cardStep: CardStep, number: Int, last: Boolean, accent: Color, tint: Color, status: Status?, isNow: Boolean,
    factor: Double, gramsMode: Boolean, plan: Plan, session: Session?, projected: ProjectedStep?,
    clock: State<Long>, showClockTimes: Boolean,
) {
    val step = cardStep.step
    val done = status == Status.DONE
    Row(Modifier.height(IntrinsicSize.Min).alpha(if (done) .45f else 1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.width(26.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            val node = when {
                done -> Modifier.background(Hairline, CircleShape)
                isNow -> Modifier.background(accent, CircleShape)
                else -> Modifier.border(1.5.dp, if (step.kind == Kind.PASSIVE) accent else Hairline, CircleShape)
            }
            Box(Modifier.size(26.dp).then(node), contentAlignment = Alignment.Center) {
                Text(if (done) "✓" else number.toString(), color = if (isNow) Background else Foreground,
                    style = MaterialTheme.typography.labelSmall)
            }
            if (!last) Box(Modifier.padding(top = 4.dp).width(2.dp).weight(1f).background(if (isNow) accent else Hairline))
        }
        val body = if (isNow) Modifier.background(tint, RoundedCornerShape(12.dp))
            .border(1.5.dp, accent, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp) else Modifier
        Column(Modifier.weight(1f).padding(bottom = 12.dp).then(body)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(step.title, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium)
                if (isNow) Text("NOW", style = MaterialTheme.typography.labelSmall)
            }
            step.detail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            cardStep.ingredients.forEach { IngredientRow(it, factor, gramsMode) }
            StepMeta(step, plan, session, status, projected, clock, showClockTimes)
            if (step.tools.isNotEmpty()) Text(step.tools.mapNotNull { use -> plan.tools.firstOrNull { it.id == use.id }?.name }
                .joinToString(" · "), color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** The clock is read here, so a countdown tick recomposes only this line. */
@Composable private fun StepMeta(step: Step, plan: Plan, session: Session?, status: Status?, projected: ProjectedStep?,
    clock: State<Long>, showClockTimes: Boolean) {
    val length = (if (step.kind == Kind.PASSIVE) "timer " else "") + Times.duration(step.durationSec)
    val text = when {
        session != null && status == Status.RUNNING && step.kind == Kind.PASSIVE && projected != null ->
            "$length · ${Times.countdown(((projected.endMs - clock.value) / 1000L).toInt())}"
        session != null && status == Status.RUNNING -> {
            val (number, unit) = Times.remaining(CookingTimes.remainingSec(session, step.id, clock.value))
            "$length · $number $unit"
        }
        else -> {
            val start = when {
                session != null && projected != null ->
                    if (showClockTimes) clockTime(projected.startMs)
                    else Times.offset(((projected.startMs - session.startedAtMs) / 1000L).toInt())
                showClockTimes -> clockTime(clock.value + step.plannedStartSec * 1000L)
                else -> Times.offset(step.plannedStartSec)
            }
            val afterTimer = step.interrupt && step.after.any { id -> plan.steps.firstOrNull { it.id == id }?.kind == Kind.PASSIVE }
            when {
                afterTimer -> "when the timer ends · $start"
                step.kind == Kind.PASSIVE -> "$length · starts $start"
                else -> "$length · $start"
            }
        }
    }
    Text(text, color = Muted, style = MaterialTheme.typography.labelSmall)
}

package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.fourburners.format.Times
import app.fourburners.model.SavedMeal
import app.fourburners.recipe.Amounts
import app.fourburners.ui.CookingTimes
import app.fourburners.ui.theme.Background
import app.fourburners.ui.theme.Muted
import java.text.DateFormat
import java.util.Date

private fun cookedDate(meal: SavedMeal): String = DateFormat.getDateInstance(DateFormat.MEDIUM)
    .format(Date(meal.session.steps.values.mapNotNull { it.endedAtMs }.maxOrNull() ?: meal.savedAtMs))

@Composable
fun SavedMealsScreen(meals: List<SavedMeal>, error: String?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(Background), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 44.dp)) { Text("‹ Back") } }
        item { Text("Saved meals", style = MaterialTheme.typography.headlineLarge) }
        if (error != null) item { Text(error, color = MaterialTheme.colorScheme.error) }
        else if (meals.isEmpty()) item {
            Text("No saved meals yet. Choose Save meal from a plan preview or after a cook finishes.", color = Muted)
        }
        items(meals, key = { it.id }) { meal ->
            OutlinedCard(onClick = { onOpen(meal.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(meal.name, style = MaterialTheme.typography.titleLarge)
                    Text(meal.session.plan.recipes.joinToString(" · ") { it.name }, color = Muted)
                    Text(if (meal.isPlan) "Not cooked yet · planned ${Times.total(CookingTimes.plannedSec(meal.session.plan))}"
                        else "${cookedDate(meal)} · ${Times.total(CookingTimes.summary(meal.session).elapsedSec)}", color = Muted)
                }
            }
        }
    }
}

@Composable
fun SavedMealScreen(meal: SavedMeal, error: String?, onBack: () -> Unit, onOpenRecipe: (String) -> Unit,
    onCookAgain: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by rememberSaveable(meal.id) { mutableStateOf(false) }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("Delete saved meal?") },
        text = { Text("Remove ${meal.name} from saved meals?") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } })
    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 44.dp)) { Text("‹ Saved meals") }
        Text(meal.name, style = MaterialTheme.typography.headlineLarge)
        if (meal.isPlan) {
            Text("Not cooked yet", color = Muted)
            Text("Planned ${Times.total(CookingTimes.plannedSec(meal.session.plan))}", style = MaterialTheme.typography.titleMedium)
        } else {
            val summary = CookingTimes.summary(meal.session)
            Text("Cooked ${cookedDate(meal)}", color = Muted)
            Text("Took ${Times.total(summary.elapsedSec)} · planned ${Times.total(summary.plannedSec)}", style = MaterialTheme.typography.titleMedium)
            Text("${Times.total(summary.activeSec)} hands on · ${Times.total(summary.freeSec)} free", color = Muted)
        }
        if (meal.note.isNotBlank()) {
            Text("Your note", style = MaterialTheme.typography.titleSmall)
            Text(meal.note)
        }
        Text("Recipes", style = MaterialTheme.typography.titleMedium)
        RecipeChips(meal.session.plan, shortNames = false, onOpenRecipe = onOpenRecipe)
        meal.session.plan.recipes.forEach { recipe ->
            val chosen = meal.scales[recipe.id] ?: recipe.servings
            Text("${recipe.short ?: recipe.name} · " +
                if (recipe.servings == null) "×${Amounts.decimal(chosen ?: 1.0)}"
                else "${Amounts.format(requireNotNull(chosen))} servings", color = Muted)
        }
        Text(if (meal.isPlan) "Cook this meal uses the saved schedule and servings."
            else "Cook again uses the original schedule and saved servings. Your recorded cook stays here.", color = Muted)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = onCookAgain, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (meal.isPlan) "Cook this meal" else "Cook again") }
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
            Text("Delete saved meal", color = MaterialTheme.colorScheme.error)
        }
    }
}

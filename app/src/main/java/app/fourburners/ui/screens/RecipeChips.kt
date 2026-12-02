package app.fourburners.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.fourburners.model.Plan
import app.fourburners.ui.theme.Muted
import app.fourburners.ui.theme.RecipeColors
import app.fourburners.ui.theme.RecipeTints
import app.fourburners.ui.theme.Surface

internal fun recipeAccent(plan: Plan, recipeId: String?): Color =
    plan.recipes.indexOfFirst { it.id == recipeId }.takeIf { it >= 0 }?.let { RecipeColors[it % RecipeColors.size] } ?: Muted

internal fun recipeTint(plan: Plan, recipeId: String?): Color =
    plan.recipes.indexOfFirst { it.id == recipeId }.takeIf { it >= 0 }?.let { RecipeTints[it % RecipeTints.size] } ?: Surface

/** One chip per recipe; tapping one opens its card (§9.2, §9.5). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipeChips(plan: Plan, shortNames: Boolean, onOpenRecipe: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.recipes.forEach { recipe ->
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(recipeTint(plan, recipe.id))
                .clickable(role = Role.Button, onClickLabel = "Open recipe card") { onOpenRecipe(recipe.id) }
                .heightIn(min = 44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(recipeAccent(plan, recipe.id), CircleShape))
                Text(if (shortNames) recipe.short ?: recipe.name else recipe.name,
                    Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

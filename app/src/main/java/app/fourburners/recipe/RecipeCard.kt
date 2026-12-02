package app.fourburners.recipe

import app.fourburners.model.Ingredient
import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Recipe
import app.fourburners.model.Step

data class CardStep(val step: Step, val ingredients: List<Ingredient>)
data class RecipeCardData(
    val recipe: Recipe,
    val handsOnSec: Int,
    val totalSec: Int,
    val steps: List<CardStep>,
    val alsoNeeded: List<Ingredient>,
)

/** One recipe by itself (§9.7). Null when the plan has no such recipe. */
fun recipeCard(plan: Plan, recipeId: String): RecipeCardData? {
    val recipe = plan.recipes.firstOrNull { it.id == recipeId } ?: return null
    val own = plan.steps.filter { it.recipe == recipeId }
    val ownIds = own.map { it.id }.toSet()

    // Topological within the recipe; among ready steps the earliest planned start wins, then plan order.
    val ordered = mutableListOf<Step>()
    val remaining = own.toMutableList()
    while (remaining.isNotEmpty()) {
        val placed = ordered.map { it.id }.toSet()
        val next = remaining.filter { step -> step.after.all { it !in ownIds || it in placed } }
            .minByOrNull { it.plannedStartSec }
            ?: remaining.minBy { it.plannedStartSec } // a cycle cannot pass the validator; never loop on one
        ordered += next
        remaining -= next
    }

    val byId = recipe.ingredients.filter { it.id != null }.associateBy { it.id }
    val used = own.flatMap { it.uses }.toSet()
    return RecipeCardData(
        recipe = recipe,
        handsOnSec = own.filter { it.kind == Kind.ACTIVE }.sumOf { it.durationSec },
        totalSec = if (own.isEmpty()) 0
            else own.maxOf { it.plannedStartSec + it.durationSec } - own.minOf { it.plannedStartSec },
        steps = ordered.map { step -> CardStep(step, step.uses.mapNotNull { byId[it] }) },
        alsoNeeded = recipe.ingredients.filter { it.id == null || it.id !in used },
    )
}

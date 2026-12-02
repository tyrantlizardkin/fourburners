package app.fourburners.recipe

import app.fourburners.format.Times
import app.fourburners.model.Ingredient
import app.fourburners.model.Kind
import app.fourburners.model.Plan
import app.fourburners.model.Recipe
import app.fourburners.model.Step
import app.fourburners.reference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeCardTest {
    @Test fun `rice lists its steps in recipe order with hands-on and total time`() {
        val card = recipeCard(reference(), "r")!!
        assertEquals(listOf("r1", "r2", "r3", "r4", "r5", "r6"), card.steps.map { it.step.id })
        assertEquals(675, card.handsOnSec)
        assertEquals(2490, card.totalSec)
        assertEquals("11 min", Times.total(card.handsOnSec))
        assertEquals("42 min", Times.total(card.totalSec))
    }

    @Test fun `ingredients sit under every step that uses them in uses order`() {
        val steps = recipeCard(reference(), "r")!!.steps.associate { it.step.id to it.ingredients.map { i -> i.id } }
        assertEquals(listOf("onion"), steps["r1"])
        assertEquals(listOf("onion", "butter", "rice", "stock", "salt"), steps["r2"])
        assertEquals(emptyList<String?>(), steps["r3"])
    }

    @Test fun `only this recipe's steps and ingredients appear`() {
        val card = recipeCard(reference(), "b")!!
        assertEquals(listOf("b1", "b_pot", "b_boil", "b2", "b3"), card.steps.map { it.step.id })
        assertEquals(emptyList<Ingredient>(), card.alsoNeeded)
    }

    @Test fun `ingredients without an id or without a step are also needed`() {
        val plan = reference().let { p ->
            p.copy(recipes = p.recipes.map {
                if (it.id == "r") it.copy(ingredients = it.ingredients +
                    Ingredient(name = "parsley") + Ingredient(id = "pepper", name = "white pepper")) else it
            })
        }
        assertEquals(listOf("parsley", "white pepper"), recipeCard(plan, "r")!!.alsoNeeded.map { it.name })
    }

    @Test fun `dependencies order steps before planned start and ties fall to planned start`() {
        fun step(id: String, start: Int, vararg after: String) = Step(id, recipe = "x", kind = Kind.ACTIVE,
            title = id, durationSec = 10, plannedStartSec = start, after = after.toList())
        val plan = Plan(1, recipes = listOf(Recipe("x", "X")), steps = listOf(
            step("late", 300), step("child", 100, "parent"), step("parent", 200), step("early", 50)))
        assertEquals(listOf("early", "parent", "child", "late"), recipeCard(plan, "x")!!.steps.map { it.step.id })
    }

    @Test fun `an unknown recipe has no card`() {
        assertNull(recipeCard(reference(), "nope"))
    }
}

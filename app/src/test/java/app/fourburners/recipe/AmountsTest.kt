package app.fourburners.recipe

import app.fourburners.model.Ingredient
import app.fourburners.reference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountsTest {
    private fun ingredient(recipe: String, id: String) =
        reference().recipes.first { it.id == recipe }.ingredients.first { it.id == id }

    @Test fun `amounts use fraction characters where they match exactly`() {
        assertEquals("1½", Amounts.format(1.5))
        assertEquals("2¾", Amounts.format(2.75))
        assertEquals("½", Amounts.format(0.5))
        assertEquals("8", Amounts.format(8.0))
        assertEquals("1.2", Amounts.format(1.2))
        assertEquals("4⅛", Amounts.format(4.125))
        assertEquals("⅓", Amounts.format(0.33))
        assertEquals("1⅔", Amounts.format(1.667))
        assertEquals("0.05", Amounts.format(0.05))
        assertEquals("3", Amounts.format(2.999))
    }

    @Test fun `rice from four to six servings rounds by unit`() {
        fun shown(id: String) = Amounts.line(ingredient("r", id), 1.5, gramsMode = false).amount
        assertEquals("2¼ cup", shown("rice"))
        assertEquals("3 tbsp", shown("butter"))
        assertEquals("1½", shown("onion"))
        assertEquals("4⅛ cup", shown("stock"))
    }

    @Test fun `amounts as written are never rounded`() {
        assertEquals(1.2, Amounts.scaled(1.2, "cup", 1.0), 0.0)
        assertEquals("1.2 cup", Amounts.line(Ingredient(name = "milk", amount = 1.2, unit = "cup"), 1.0, false).amount)
    }

    @Test fun `an amount that would round to zero shows the smallest increment`() {
        assertEquals("¼ tsp", Amounts.line(Ingredient(name = "salt", amount = 0.25, unit = "tsp"), 0.125, false).amount)
        assertEquals("⅛ Cups", Amounts.line(Ingredient(name = "oil", amount = 0.25, unit = "Cups"), 0.125, false).amount)
    }

    @Test fun `servings step by half and clamp at half and four times the base`() {
        assertEquals(4.5, Amounts.stepServings(4.0, 4.0, 1), 0.0)
        assertEquals(0.5, Amounts.stepServings(0.5, 4.0, -1), 0.0)
        assertEquals(16.0, Amounts.stepServings(16.0, 4.0, 1), 0.0)
        assertEquals(16.0, Amounts.stepServings(15.5, 4.0, 5), 0.0)
    }

    @Test fun `without servings the stepper is a multiplier from half to four`() {
        assertEquals(1.5, Amounts.stepServings(1.0, null, 1), 0.0)
        assertEquals(0.5, Amounts.stepServings(0.5, null, -1), 0.0)
        assertEquals(4.0, Amounts.stepServings(4.0, null, 1), 0.0)
    }

    @Test fun `factor is chosen over base and one when nothing is chosen`() {
        assertEquals(1.5, Amounts.factor(6.0, 4.0), 0.0)
        assertEquals(1.0, Amounts.factor(null, 4.0), 0.0)
        assertEquals(1.5, Amounts.factor(1.5, null), 0.0)
        assertEquals(1.0, Amounts.factor(null, null), 0.0)
    }

    @Test fun `grams at six servings use supplied weights and convert mass units only`() {
        fun grams(recipe: String, id: String) = Amounts.grams(ingredient(recipe, id), 1.5)?.let(Amounts::roundGrams)
        assertEquals(415.0, grams("r", "rice")!!, 0.0)
        assertEquals(42.0, grams("r", "butter")!!, 0.0)
        assertEquals(1800.0, grams("c", "thighs")!!, 0.0)
        assertEquals(680.0, grams("b", "beans")!!, 0.0)
        assertNull(grams("b", "lemon"))
        assertEquals("¾", Amounts.line(ingredient("b", "lemon"), 1.5, gramsMode = true).amount)
    }

    @Test fun `gram rounding depends on size`() {
        assertEquals(4.5, Amounts.roundGrams(4.3), 0.0)
        assertEquals(37.0, Amounts.roundGrams(37.4), 0.0)
        assertEquals(415.0, Amounts.roundGrams(417.0), 0.0)
        assertEquals(0.5, Amounts.roundGrams(0.1), 0.0)
        assertEquals(9.5, Amounts.roundGrams(9.74), 0.0)
        assertEquals(10.0, Amounts.roundGrams(9.75), 0.0)
        assertEquals(10.0, Amounts.roundGrams(10.0), 0.0)
        assertEquals(100.0, Amounts.roundGrams(100.4), 0.0)
        assertEquals(105.0, Amounts.roundGrams(102.5), 0.0)
        assertEquals("0.34", Amounts.format(0.34))
        assertEquals("⅜", Amounts.format(0.375))
    }

    @Test fun `mass units match in any case and spelling`() {
        fun grams(unit: String?) = Amounts.grams(Ingredient(name = "x", amount = 1.0, unit = unit), 1.0)
        assertEquals(453.592, grams("LBS")!!, 1e-9)
        assertEquals(28.3495, grams("Ounces")!!, 1e-9)
        assertEquals(1000.0, grams("kilogram")!!, 1e-9)
        assertEquals(1.0, grams(" g ")!!, 1e-9)
        assertNull(grams("cup"))
        assertNull(grams(null))
        assertNull(Amounts.grams(Ingredient(name = "salt", unit = "g"), 1.0))
    }

    @Test fun `as written rows show the measure then the note`() {
        val onion = Amounts.line(ingredient("r", "onion"), 1.0, gramsMode = false)
        assertEquals(IngredientLine("1", "yellow onion", "small, finely chopped"), onion)
        assertEquals(IngredientLine("1½ cup", "long-grain white rice", null),
            Amounts.line(ingredient("r", "rice"), 1.0, gramsMode = false))
        assertEquals(IngredientLine("", "salt", "to taste"),
            Amounts.line(Ingredient(name = "salt", note = "to taste"), 2.0, gramsMode = true))
    }

    @Test fun `gram rows keep the scaled original measure beside the name`() {
        assertEquals(IngredientLine("280 g", "long-grain white rice", "1½ cup"),
            Amounts.line(ingredient("r", "rice"), 1.0, gramsMode = true))
        assertEquals(IngredientLine("415 g", "long-grain white rice", "2¼ cup"),
            Amounts.line(ingredient("r", "rice"), 1.5, gramsMode = true))
        assertEquals(IngredientLine("110 g", "yellow onion", "1, small, finely chopped"),
            Amounts.line(ingredient("r", "onion"), 1.0, gramsMode = true))
        assertEquals(IngredientLine("4.5 g", "kosher salt", "1¼ tsp"),
            Amounts.line(ingredient("r", "salt"), 1.5, gramsMode = true))
    }

    @Test fun `a scaled card says what the schedule was planned for`() {
        assertEquals("Amounts scaled to 6 servings. Step times and the schedule were planned for 4.",
            Amounts.scaledNote(6.0, 4.0))
        assertEquals("Amounts scaled to 1 serving. Step times and the schedule were planned for 4.",
            Amounts.scaledNote(1.0, 4.0))
        assertEquals("Amounts scaled ×1.5. Step times and the schedule were planned for ×1.",
            Amounts.scaledNote(1.5, null))
        assertNull(Amounts.scaledNote(4.0, 4.0))
        assertNull(Amounts.scaledNote(null, 4.0))
    }
}

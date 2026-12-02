package app.fourburners.recipe

import app.fourburners.model.Ingredient
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor

/** What one ingredient row shows: the amount column, the name, and the Muted text after it. */
data class IngredientLine(val amount: String, val name: String, val aside: String?)

/** Scaling and gram weights for recipe cards (§9.8). Changes displayed amounts only. */
object Amounts {
    private val eighths = listOf("", "⅛", "¼", "⅜", "½", "⅝", "¾", "⅞")
    private val massUnits = mapOf(
        "g" to 1.0, "gram" to 1.0, "grams" to 1.0,
        "kg" to 1000.0, "kilogram" to 1000.0, "kilograms" to 1000.0,
        "oz" to 28.3495, "ounce" to 28.3495, "ounces" to 28.3495,
        "lb" to 453.592, "lbs" to 453.592, "pound" to 453.592, "pounds" to 453.592,
    )

    fun format(x: Double): String {
        val whole = floor(x)
        val part = x - whole
        val eighth = Math.round(part * 8).toInt()
        val fraction = when {
            abs(part - 1.0 / 3) <= 0.005 -> "⅓"
            abs(part - 2.0 / 3) <= 0.005 -> "⅔"
            eighth in 1..7 && abs(part * 8 - eighth) < 1e-9 -> eighths[eighth]
            else -> null
        }
        return if (fraction == null) decimal(x) else (if (whole > 0) decimal(whole) else "") + fraction
    }

    /** Up to two decimals with trailing zeros dropped. */
    fun decimal(x: Double): String {
        val rounded = BigDecimal(x).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (rounded.signum() == 0) "0" else rounded.toPlainString()
    }

    fun factor(chosen: Double?, base: Double?): Double = when {
        chosen == null -> 1.0
        base == null -> chosen
        else -> chosen / base
    }

    /** Display rounding applies only to a scaled amount; an amount as written is never touched. */
    fun scaled(amount: Double, unit: String?, factor: Double): Double {
        if (factor == 1.0) return amount
        val increment = if (unit?.trim()?.lowercase() in setOf("cup", "cups")) 0.125 else 0.25
        return (Math.round(amount * factor / increment) * increment).coerceAtLeast(increment)
    }

    /** Null means no weight is known: show the amount as written. Never estimated from volume. */
    fun grams(ing: Ingredient, factor: Double): Double? {
        val amount = ing.amount ?: return null
        ing.grams?.let { return it * factor }
        val perUnit = massUnits[ing.unit?.trim()?.lowercase()] ?: return null
        return amount * factor * perUnit
    }

    fun roundGrams(g: Double): Double = when {
        g < 10 -> (Math.round(g * 2) / 2.0).coerceAtLeast(0.5)
        g <= 100 -> Math.round(g).toDouble()
        else -> Math.round(g / 5) * 5.0
    }

    fun stepServings(current: Double, base: Double?, delta: Int): Double {
        val max = maxOf(0.5, if (base == null) 4.0 else base * 4)
        return (current + delta * 0.5).coerceIn(0.5, max)
    }

    fun line(ing: Ingredient, factor: Double, gramsMode: Boolean): IngredientLine {
        val measure = ing.amount?.let { amount ->
            listOfNotNull(format(scaled(amount, ing.unit, factor)), ing.unit?.trim()?.ifEmpty { null }).joinToString(" ")
        }
        val weight = if (gramsMode) grams(ing, factor) else null
        return if (weight == null) IngredientLine(measure.orEmpty(), ing.name, ing.note)
        else IngredientLine("${decimal(roundGrams(weight))} g", ing.name,
            listOfNotNull(measure, ing.note).joinToString(", "))
    }

    /** The Amber line under the controls while a card is scaled; null when it is as planned. */
    fun scaledNote(chosen: Double?, base: Double?): String? {
        if (chosen == null || factor(chosen, base) == 1.0) return null
        return if (base == null) "Amounts scaled ×${decimal(chosen)}. Step times and the schedule were planned for ×1."
        else "Amounts scaled to ${decimal(chosen)} ${if (chosen == 1.0) "serving" else "servings"}. " +
            "Step times and the schedule were planned for ${decimal(base)}."
    }
}

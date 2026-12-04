package app.fourburners.model

import kotlinx.serialization.Serializable

/** A kept meal or uncooked plan. Replay always starts fresh from its plan. */
@Serializable
data class SavedMeal(
    val id: String,
    val name: String,
    val note: String,
    val savedAtMs: Long,
    val session: Session,
    val scales: Map<String, Double> = emptyMap(),
    val isPlan: Boolean = false,
)

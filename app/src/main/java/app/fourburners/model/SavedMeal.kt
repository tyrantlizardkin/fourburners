package app.fourburners.model

import kotlinx.serialization.Serializable

/** An explicitly kept completed cook. Replay uses its plan, never its recorded step states. */
@Serializable
data class SavedMeal(
    val id: String,
    val name: String,
    val note: String,
    val savedAtMs: Long,
    val session: Session,
    val scales: Map<String, Double> = emptyMap(),
)

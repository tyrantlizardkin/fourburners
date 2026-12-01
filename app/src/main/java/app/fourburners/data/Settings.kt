package app.fourburners.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SettingsData(
    val showClockTimes: Boolean = false,
    val gramsMode: Boolean = false,
    val trackProgress: Boolean = true,
    val volumeButtons: Boolean = true,
    val reduceMotion: Boolean = false,
    val volumeHintShown: Boolean = false,
    val notificationPrompted: Boolean = false,
    val scales: Map<String, Double> = emptyMap(),
)

class Settings(dir: File) {
    private val file = AtomicJsonFile(File(dir, "settings.json"))
    private val json = Json { ignoreUnknownKeys = true }
    private val mutable = MutableStateFlow(try {
        file.read()?.let { json.decodeFromString<SettingsData>(it) } ?: SettingsData()
    } catch (_: Exception) { file.delete(); SettingsData() })
    val data: StateFlow<SettingsData> = mutable.asStateFlow()
    @Synchronized fun update(change: (SettingsData) -> SettingsData) {
        val next = change(mutable.value)
        if (next == mutable.value) return
        file.write(json.encodeToString(next))
        mutable.value = next
    }
    fun clearScales() = update { it.copy(scales = emptyMap()) }
}

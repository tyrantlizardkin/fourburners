package app.fourburners.ui.live

import app.fourburners.engine.LiveState
import app.fourburners.engine.Ring

enum class VolumeKey { DOWN, UP }

sealed interface VolumeAction {
    data class Silence(val stepId: String, val followUpId: String?) : VolumeAction
    data class Done(val stepId: String) : VolumeAction
    data class Extend(val stepId: String) : VolumeAction
    object StartEarly : VolumeAction
    object None : VolumeAction
}

/** A silenced timer's running follow-up takes priority over the main hands-on step. */
fun onVolume(key: VolumeKey, live: LiveState, ringing: List<Ring>, runningFollowUp: String?): VolumeAction =
    when (key) {
        VolumeKey.DOWN -> ringing.firstOrNull()?.let { VolumeAction.Silence(it.stepId, it.followUpId) }
            ?: (runningFollowUp ?: live.nowStepId)?.let { VolumeAction.Done(it) } ?: VolumeAction.None
        VolumeKey.UP -> live.nowStepId?.let { VolumeAction.Extend(it) }
            ?: if (!live.finished && live.free?.nextStepId != null) VolumeAction.StartEarly else VolumeAction.None
    }

/** Consume both phases, without repeated actions or leaking a release after Done changes the route. */
class VolumeKeyCapture {
    private val held = mutableSetOf<VolumeKey>()

    fun handle(key: VolumeKey, isDown: Boolean, repeatCount: Int, enabled: Boolean, onPress: (VolumeKey) -> Unit): Boolean {
        if (!isDown) return held.remove(key) || enabled
        // A dialog can receive UP without this Activity seeing it. Zero repeats starts a new press.
        if (repeatCount == 0) held.remove(key)
        if (!enabled) return key in held
        held.add(key)
        if (repeatCount == 0) onPress(key)
        return true
    }

    fun clear() = held.clear()
}

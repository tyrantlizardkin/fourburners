package app.fourburners.alarm

/** Retry failed audio setup on the next tick without resetting the vibration waveform. */
class AlarmPlayback(
    private val start: () -> Boolean,
    private val stop: () -> Unit,
    private val vibrate: (Boolean) -> Unit,
) {
    private var playing = false
    private var vibrating = false
    fun update(soundOn: Boolean) {
        if (soundOn) {
            if (!playing) playing = start()
            if (!vibrating) { vibrate(true); vibrating = true }
        } else {
            if (playing) { stop(); playing = false }
            if (vibrating) { vibrate(false); vibrating = false }
        }
    }
}

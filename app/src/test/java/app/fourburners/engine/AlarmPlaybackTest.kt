package app.fourburners.engine

import app.fourburners.alarm.AlarmPlayback
import org.junit.Assert.*
import org.junit.Test

class AlarmPlaybackTest {
    @Test fun `failed audio start retries without restarting vibration each second`() {
        var starts = 0
        var stops = 0
        val vibration = mutableListOf<Boolean>()
        val playback = AlarmPlayback(start = { ++starts > 1 }, stop = { stops++ }, vibrate = { vibration += it })
        playback.update(true)
        playback.update(true)
        playback.update(true)
        assertEquals(2, starts)
        assertEquals(listOf(true), vibration)
        playback.update(false)
        playback.update(false)
        assertEquals(1, stops)
        assertEquals(listOf(true, false), vibration)
    }
}

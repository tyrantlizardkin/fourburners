package app.fourburners.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Times {
    fun offset(sec: Int): String {
        val minutes = abs(sec.toLong()) / 60L
        return (if (sec < 0) "−" else "") + "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
    }
    fun total(sec: Int): String = if (abs(sec.toLong()) < 60L) "$sec s"
        else "${(abs(sec.toLong()) + 30L) / 60L} min"
    fun duration(sec: Int): String = if (abs(sec.toLong()) < 60L) "$sec s" else "${abs(sec.toLong()) / 60L} min"
    fun countdown(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        return "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    }
    fun remaining(sec: Int): Pair<String, String> {
        val magnitude = abs(sec.toLong())
        return if (sec < 0) maxOf(1, magnitude / 60).toString() to "min over"
        else if (sec < 60) sec.toString() to "s left" else (sec / 60).toString() to "min left"
    }
    fun clock(ms: Long, zone: ZoneId = ZoneId.systemDefault(), is24h: Boolean = false): String =
        DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault())
            .withZone(zone).format(Instant.ofEpochMilli(ms))
}

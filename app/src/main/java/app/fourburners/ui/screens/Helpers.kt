package app.fourburners.ui.screens

fun formatOffset(sec: Int): String {
    val seconds = kotlin.math.abs(sec.toLong())
    val sign = if (sec < 0) "−" else ""
    return "$sign${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

fun formatTime(sec: Int): String {
    val seconds = kotlin.math.abs(sec.toLong())
    val sign = if (sec < 0) "−" else ""
    return sign + when {
        seconds < 60 -> "$seconds s"
        seconds < 3600 -> "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
        else -> "${seconds / 3600}:${(seconds % 3600 / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
    }
}

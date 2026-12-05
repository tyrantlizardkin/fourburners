package app.fourburners.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import app.fourburners.R
import kotlin.math.abs

/** UI quantities use resources; pure engine formatting remains independent of Android. */
@Composable
fun durationLabel(seconds: Int): String {
    val magnitude = abs(seconds.toLong())
    return if (magnitude < 60) pluralStringResource(R.plurals.duration_seconds, magnitude.toInt(), seconds)
    else {
        val minutes = (magnitude / 60).toInt()
        pluralStringResource(R.plurals.duration_minutes, minutes, minutes)
    }
}

@Composable
fun totalLabel(seconds: Int): String {
    val magnitude = abs(seconds.toLong())
    return if (magnitude < 60) pluralStringResource(R.plurals.duration_seconds, magnitude.toInt(), seconds)
    else {
        val minutes = ((magnitude + 30) / 60).toInt()
        pluralStringResource(R.plurals.duration_minutes, minutes, minutes)
    }
}

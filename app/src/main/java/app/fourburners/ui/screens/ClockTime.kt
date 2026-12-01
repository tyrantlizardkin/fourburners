package app.fourburners.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.fourburners.format.Times

@Composable
internal fun clockTime(ms: Long): String = Times.clock(ms,
    is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current))

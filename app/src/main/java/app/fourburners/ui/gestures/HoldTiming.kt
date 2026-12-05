package app.fourburners.ui.gestures

/** Timing shared by touch recognition and accessibility-independent hold controls. */
object HoldTiming {
    const val RECOGNIZE_MS = 400L
    const val END_MS = 1200L
    fun recognized(elapsedMs: Long) = elapsedMs >= RECOGNIZE_MS
    fun repeatDelay(completedRepeats: Int) = if (completedRepeats >= 5) 120L else 300L
    fun endProgress(elapsedMs: Long) = (elapsedMs.toFloat() / END_MS).coerceIn(0f, 1f)
    fun completeOnRelease(released: Boolean, completed: Boolean, elapsedMs: Long) =
        released && !completed && endComplete(elapsedMs)
    fun endComplete(elapsedMs: Long) = elapsedMs >= END_MS
}

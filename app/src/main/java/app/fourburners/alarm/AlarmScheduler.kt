package app.fourburners.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import app.fourburners.MainActivity
import app.fourburners.data.AlarmGateway
import app.fourburners.engine.Alerts
import app.fourburners.model.Session

class AlarmScheduler(private val context: Context) : AlarmGateway {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("alarm_schedule", Context.MODE_PRIVATE)
    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    override fun sync(session: Session?, nowMs: Long) {
        prefs.getStringSet("keys", emptySet()).orEmpty().forEach { key -> manager.cancel(pending(key)) }
        val entries = session?.let { s ->
            Alerts.alarms(s, nowMs).map { "${s.startedAtMs}|${it.kind}|${it.stepId}" to it.atMs }.toMutableList().also {
                // Recovery on process restore or reboot is delivered through an alarm, never a boot-started service.
                if (Alerts.ringing(s, nowMs).isNotEmpty() || Alerts.holdWarnings(s, nowMs).isNotEmpty() ||
                    Alerts.quietlyEnded(s, nowMs).isNotEmpty()) {
                    it += "${s.startedAtMs}|RECOVERY|" to nowMs + 1000L
                }
            }
        } ?: emptyList()
        prefs.edit().putStringSet("keys", entries.map { it.first }.toSet()).commit()
        entries.forEach { (key, time) ->
            val operation = pending(key)
            val trigger = maxOf(time, nowMs + 100L)
            if (exactAllowed()) {
                try {
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, openApp()), operation)
                } catch (_: SecurityException) {
                    setFallback(trigger, operation)
                }
            } else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        }
    }
    private fun setFallback(time: Long, operation: PendingIntent) {
        try {
            if (exactAllowed()) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, operation)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, operation)
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, operation)
        }
    }
    private fun pending(key: String): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ALARM)
            .setData(Uri.parse("fourburners://alarm/${Uri.encode(key)}"))
            .putExtra("session", key.substringBefore('|').toLong()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun openApp() = PendingIntent.getActivity(context, 0,
        Intent(context, MainActivity::class.java).setAction("app.fourburners.OPEN_LIVE"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

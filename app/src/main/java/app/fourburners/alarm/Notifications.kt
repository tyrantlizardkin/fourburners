package app.fourburners.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import app.fourburners.MainActivity
import app.fourburners.R
import app.fourburners.engine.Alerts
import app.fourburners.engine.Simulator
import app.fourburners.fourBurners
import app.fourburners.model.Kind
import app.fourburners.model.Session
import app.fourburners.model.Status

class Notifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.getSharedPreferences("posted_notifications", Context.MODE_PRIVATE)
    init {
        manager.createNotificationChannel(NotificationChannel(TIMERS, "Timers", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Cooking timers requiring your attention"
            setSound(null, null) // The service owns the single alarm sound and vibration.
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        manager.createNotificationChannel(NotificationChannel(SESSION, "Session", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(UPDATES, "Timer updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        })
    }
    fun update(session: Session?, nowMs: Long) {
        val currentTags = mutableSetOf<String>()
        if (session != null) {
            val ring = Alerts.ringing(session, nowMs)
            ring.forEach { r ->
                val step = session.plan.steps.first { it.id == r.stepId }
                val next = Alerts.followUp(session.plan, step.id)
                val tag = "${session.startedAtMs}:timer:${step.id}"
                currentTags += tag
                val builder = base(TIMERS, next?.title ?: "${step.timerLabel ?: step.title} done")
                    .setCategory(Notification.CATEGORY_ALARM).setOngoing(true).setOnlyAlertOnce(true)
                    .setContentText(session.plan.recipes.firstOrNull { it.id == step.recipe }?.name ?: session.plan.title)
                if (r.followUpIsInterrupt) builder.addAction(action(session, step.id, TimerReceiver.DONE, "Done"))
                builder.addAction(action(session, step.id, TimerReceiver.SILENCE, "Silence"))
                builder.addAction(action(session, step.id, TimerReceiver.PLUS_ONE, "+1 min"))
                post(tag, builder.build())
            }
            Alerts.holdWarnings(session, nowMs).forEach { r ->
                val step = session.plan.steps.first { it.id == r.stepId }
                val tag = "${session.startedAtMs}:hold:${step.id}"
                currentTags += tag
                post(tag, base(TIMERS, "${step.title} has been waiting ${(nowMs - r.endedAtMs) / 60000} min.")
                    .setCategory(Notification.CATEGORY_ALARM).setOnlyAlertOnce(true)
                    .addAction(action(session, step.id, TimerReceiver.SILENCE, "Silence"))
                    .setContentText("Planned hold was ${(step.maxHoldSec ?: 0) / 60} min.").build())
            }
            Alerts.quietlyEnded(session, nowMs).forEach { id ->
                val tag = "${session.startedAtMs}:quiet:$id"
                val seen = prefs.getStringSet("quiet", emptySet()).orEmpty()
                if (tag !in seen) {
                    val step = session.plan.steps.first { it.id == id }
                    post(tag, base(UPDATES, "${step.timerLabel ?: step.title} done").setAutoCancel(true).build())
                    prefs.edit().putStringSet("quiet", seen + tag).commit()
                }
            }
            if (!context.fourBurners.visible && session.steps.values.any { it.status != Status.DONE }) {
                postSession(ongoing(session, nowMs))
            } else manager.cancel(ONGOING_ID)
        } else {
            manager.cancel(ONGOING_ID)
            prefs.getStringSet("quiet", emptySet()).orEmpty().forEach { manager.cancel(it, 0) }
            prefs.edit().remove("quiet").commit()
        }
        val oldTags = prefs.getStringSet("active", emptySet()).orEmpty()
        oldTags.filter { it !in currentTags }.forEach { manager.cancel(it, 0) }
        if (oldTags != currentTags) prefs.edit().putStringSet("active", currentTags).commit()
    }

    fun ongoing(session: Session?, nowMs: Long): Notification {
        val nowStep = session?.plan?.steps?.firstOrNull {
            it.kind == Kind.ACTIVE && session.steps.getValue(it.id).status == Status.RUNNING && !it.interrupt
        }
        val builder = base(SESSION, nowStep?.title ?: "Four Burners")
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE)
        session?.plan?.steps?.filter { it.kind == Kind.PASSIVE && session.steps.getValue(it.id).status == Status.RUNNING }
            ?.minByOrNull { Simulator.endMs(session, it) }?.let { timer ->
                builder.setWhen(Simulator.endMs(session, timer)).setUsesChronometer(true).setChronometerCountDown(true)
                    .setContentText("${timer.timerLabel ?: timer.title} · next timer")
            }
        if (session != null && Alerts.ringing(session, nowMs).isNotEmpty()) builder.setContentText("A timer needs your attention")
        return builder.build()
    }

    private fun base(channel: String, title: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_timer).setContentTitle(title).setVisibility(Notification.VISIBILITY_PUBLIC)
        .setContentIntent(PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).setAction("app.fourburners.OPEN_LIVE"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))

    private fun action(session: Session, step: String, action: String, label: String): Notification.Action {
        val intent = Intent(context, TimerReceiver::class.java).setAction(action)
            .setData(Uri.parse("fourburners://action/${session.startedAtMs}/${Uri.encode(step)}/${Uri.encode(action)}"))
            .putExtra("session", session.startedAtMs).putExtra("step", step)
        return Notification.Action.Builder(null, label, PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
    }
    private fun post(tag: String, notification: Notification) {
        try { manager.notify(tag, 0, notification) } catch (_: SecurityException) { /* Live presents Allow. */ }
    }
    private fun postSession(notification: Notification) {
        try { manager.notify(ONGOING_ID, notification) } catch (_: SecurityException) { }
    }
    companion object {
        const val TIMERS = "timers"
        const val SESSION = "session"
        const val UPDATES = "timer_updates"
        const val ONGOING_ID = 1001
        const val SERVICE_ID = 1002
    }
}

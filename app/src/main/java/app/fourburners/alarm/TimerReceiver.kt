package app.fourburners.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.fourburners.engine.Alerts
import app.fourburners.engine.SessionEngine
import app.fourburners.fourBurners

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.fourBurners
        val controller = app.controller
        val session = controller.session.value ?: return
        // Pending notifications from a replaced cook must never change the new cook.
        if (intent.getLongExtra("session", Long.MIN_VALUE) != session.startedAtMs) return
        val step = intent.getStringExtra("step")
        when (intent.action) {
            DONE -> if (step != null) controller.act { s, now ->
                val next = Alerts.followUp(s.plan, step)
                if (next?.interrupt == true) SessionEngine.done(s, next.id, now) else s
            }
            SILENCE -> if (step != null) controller.act { s, now -> SessionEngine.acknowledge(s, step, now) }
            PLUS_ONE -> if (step != null) controller.act { s, now -> SessionEngine.extend(s, step, 60, now) }
            ALARM -> controller.refresh()
            else -> return
        }
        RingingService.reconcile(context, allowStart = intent.action != ALARM || app.alarms.exactAllowed())
    }
    companion object {
        const val ALARM = "app.fourburners.ALARM"
        const val DONE = "app.fourburners.DONE"
        const val SILENCE = "app.fourburners.SILENCE"
        const val PLUS_ONE = "app.fourburners.PLUS_ONE"
    }
}

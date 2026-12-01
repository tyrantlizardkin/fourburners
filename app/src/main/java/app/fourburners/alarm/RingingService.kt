package app.fourburners.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import app.fourburners.engine.Alerts
import app.fourburners.engine.SessionEngine
import app.fourburners.fourBurners

class RingingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private lateinit var wakeLock: PowerManager.WakeLock
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val playback by lazy { AlarmPlayback(
        start = { startAudio() },
        stop = { player?.release(); player = null },
        vibrate = { on ->
            if (on) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
            else vibrator.cancel()
        },
    ) }
    private val loop = object : Runnable {
        override fun run() {
            val app = fourBurners
            app.controller.refresh()
            val session = app.controller.session.value
            val now = System.currentTimeMillis()
            if (session == null || (Alerts.ringing(session, now).isEmpty() && Alerts.holdWarnings(session, now).isEmpty())) {
                stopSelf(); return
            }
            if (!wakeLock.isHeld) wakeLock.acquire(10 * 60_000L)
            app.notifications.update(session, now)
            playback.update(Alerts.soundOn(session, now))
            handler.postDelayed(this, 1000L)
        }
    }
    override fun onCreate() {
        super.onCreate()
        running = true
        val app = fourBurners
        val notification = app.notifications.ongoing(app.controller.session.value, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= 29) startForeground(Notifications.SERVICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(Notifications.SERVICE_ID, notification)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FourBurners:ringing")
        wakeLock.setReferenceCounted(false)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(loop)
        handler.post(loop)
        return START_STICKY
    }
    private fun startAudio(): Boolean {
        val candidate = MediaPlayer()
        try {
            candidate.apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                setDataSource(this@RingingService, uri)
                isLooping = true
                prepare(); start()
            }
            player = candidate
            return true
        } catch (_: Exception) { candidate.release(); return false }
    }
    override fun onDestroy() {
        handler.removeCallbacks(loop)
        playback.update(false)
        if (::wakeLock.isInitialized && wakeLock.isHeld) wakeLock.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        running = false
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private var running = false
        fun reconcile(context: Context, allowStart: Boolean = true) {
            val app = context.fourBurners
            app.controller.refresh()
            var session = app.controller.session.value
            val now = System.currentTimeMillis()
            app.notifications.update(session, now)
            session?.let { s ->
                val quiet = Alerts.quietlyEnded(s, now)
                if (quiet.isNotEmpty()) app.controller.act { current, time ->
                    quiet.fold(current) { result, id -> SessionEngine.acknowledge(result, id, time) }
                }
            }
            session = app.controller.session.value
            val needed = session != null && (Alerts.ringing(session, now).isNotEmpty() || Alerts.holdWarnings(session, now).isNotEmpty())
            if (!needed) context.stopService(Intent(context, RingingService::class.java))
            else if (!running && allowStart) {
                try { ContextCompat.startForegroundService(context, Intent(context, RingingService::class.java)) }
                catch (_: IllegalStateException) { /* Notification remains available if Android refuses a background start. */ }
                catch (_: SecurityException) { }
            }
        }
    }
}

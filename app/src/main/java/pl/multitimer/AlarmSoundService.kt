package pl.multitimer

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Odtwarza dźwięk alarmu po upływie czasu timera.
 *
 * Dźwięk idzie strumieniem ALARM (jak w aplikacji Zegar), więc gra także
 * w trybie wibracji/ciszy, a jego głośność to "głośność alarmów" w telefonie.
 * Gra w pętli, aż użytkownik go wyciszy (okienko, „Wycisz”, odsunięcie
 * powiadomienia, otwarcie aplikacji) albo minie [MAX_RING_MS].
 */
class AlarmSoundService : Service() {

    private var player: MediaPlayer? = null
    private val ringing = mutableSetOf<Long>()
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopAll() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(EXTRA_ID, ALL) ?: ALL
        when (intent?.action) {
            ACTION_PLAY -> {
                goForeground(id)
                ringing += id
                startPlayer()
                handler.removeCallbacks(autoStop)
                handler.postDelayed(autoStop, MAX_RING_MS)
            }
            ACTION_STOP -> {
                if (id == ALL) ringing.clear() else ringing -= id
                if (ringing.isEmpty()) stopAll()
            }
            else -> if (ringing.isEmpty()) stopAll()
        }
        return START_NOT_STICKY
    }

    private fun goForeground(id: Long) {
        val name = TimerRepository.find(id)?.displayName ?: "Timer"
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_PLAYBACK)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Dzwoni: $name")
            .setContentText("Dotknij „Wycisz”, aby wyłączyć dźwięk")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)   // pełna treść na ekranie blokady
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Wycisz", stopPendingIntent(this, ALL))
            .build()
        ServiceCompat.startForeground(
            this, FOREGROUND_ID, notification,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
    }

    private fun startPlayer() {
        if (player?.isPlaying == true) return
        player?.release()
        player = null
        for (uri in soundCandidates()) {
            val p = MediaPlayer()
            val ok = runCatching {
                p.setAudioAttributes(ALARM_ATTRIBUTES)
                p.setDataSource(this, uri)
                p.isLooping = true
                p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                p.prepare()
                p.start()
            }.isSuccess
            if (ok) {
                player = p
                return
            }
            p.release()
        }
    }

    private fun stopAll() {
        handler.removeCallbacks(autoStop)
        ringing.clear()
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        player?.release()
        player = null
        isRunning = false
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PLAY = "pl.multitimer.SOUND_PLAY"
        private const val ACTION_STOP = "pl.multitimer.SOUND_STOP"
        private const val EXTRA_ID = "timer_id"
        private const val ALL = -1L
        private const val FOREGROUND_ID = 0x5EED
        private const val MAX_RING_MS = 30_000L

        @Volatile
        private var isRunning = false

        val ALARM_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        private fun soundCandidates(): List<Uri> = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            Settings.System.DEFAULT_ALARM_ALERT_URI,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )

        /** Zacznij dzwonić dla timera [id]. Wywoływane z odbiornika alarmu. */
        fun play(ctx: Context, id: Long) {
            val intent = Intent(ctx, AlarmSoundService::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_ID, id)
            try {
                ContextCompat.startForegroundService(ctx, intent)
            } catch (e: Exception) {
                // Gdy system nie pozwoli uruchomić usługi (np. alarm niedokładny),
                // zagraj chociaż raz bez pętli.
                runCatching {
                    soundCandidates().firstNotNullOfOrNull { RingtoneManager.getRingtone(ctx, it) }
                        ?.apply { audioAttributes = ALARM_ATTRIBUTES }
                        ?.play()
                }
            }
        }

        /** Wycisz timer [id] albo wszystkie (domyślnie). */
        fun stop(ctx: Context, id: Long = ALL) {
            if (!isRunning) return
            runCatching {
                ctx.startService(
                    Intent(ctx, AlarmSoundService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, id),
                )
            }
        }

        /** PendingIntent do przycisku „Wycisz” i do odsunięcia powiadomienia. */
        fun stopPendingIntent(ctx: Context, id: Long): PendingIntent =
            PendingIntent.getService(
                ctx, (id and 0xFFFFL).toInt() + 0x10000,
                Intent(ctx, AlarmSoundService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_ID, id)
                    .setData(Uri.parse("multitimer://stop/$id")),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

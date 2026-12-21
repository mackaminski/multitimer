package pl.multitimer

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifications {
    // Same powiadomienia są bezgłośne – dźwięk odtwarza AlarmSoundService strumieniem
    // alarmu, bo dźwięk powiadomienia jest pomijany w trybie wibracji/ciszy.
    // Ustawień kanału nie da się zmienić po utworzeniu, dlatego nowe identyfikatory.
    private const val CHANNEL_ALERT = "timer_alert_v2"     // timer z dźwiękiem: wibracja
    private const val CHANNEL_QUIET = "timer_quiet_v2"     // timer bez dźwięku: nic
    const val CHANNEL_PLAYBACK = "alarm_playback"          // "Dzwoni: …" z przyciskiem Wycisz
    private val OLD_CHANNELS = listOf("timer_alarms", "timer_sound", "timer_silent")

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        OLD_CHANNELS.forEach { nm.deleteNotificationChannel(it) }

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "Timery – z dźwiękiem", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Upływ czasu timerów z włączonym dźwiękiem"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET, "Timery – bez dźwięku", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Upływ czasu timerów z wyłączonym dźwiękiem"
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PLAYBACK, "Odtwarzanie alarmu", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Widoczne, gdy gra dźwięk timera"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
    }

    fun messageText(t: TimerItem): String = when {
        t.message.isNotBlank() -> t.message
        t.state == TimerState.RUNNING ->
            "Cykl #${t.firedCount} zakończony · następny za ${formatDuration(t.intervalMs)}"
        else -> "Czas minął"
    }

    @SuppressLint("MissingPermission")
    fun showFired(ctx: Context, t: TimerItem) {
        if (t.sound) AlarmSoundService.play(ctx, t.id)

        // Okienko: gdy aplikacja jest na ekranie albo ma zgodę na wyświetlanie nad innymi
        // aplikacjami, otwieramy je od razu. W pozostałych przypadkach robi to
        // powiadomienie pełnoekranowe (przy zablokowanym ekranie) lub baner.
        if (t.popup && (TimerApp.isInForeground || Settings.canDrawOverlays(ctx))) {
            runCatching { ctx.startActivity(AlertActivity.intent(ctx, t.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val tapIntent = if (t.popup) AlertActivity.intent(ctx, t.id)
        else Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = PendingIntent.getActivity(
            ctx, t.id.toInt(), tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(ctx, if (t.sound) CHANNEL_ALERT else CHANNEL_QUIET)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(t.displayName)
            .setContentText(messageText(t))
            .setStyle(NotificationCompat.BigTextStyle().bigText(messageText(t)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)   // pełna treść na ekranie blokady
            .setAutoCancel(true)
            .setContentIntent(tap)
        if (t.sound) {
            val silence = AlarmSoundService.stopPendingIntent(ctx, t.id)
            builder.addAction(0, "Wycisz", silence)
                .setDeleteIntent(silence)   // odsunięcie powiadomienia też wycisza
        } else {
            builder.setSilent(true)
        }
        if (t.popup) builder.setFullScreenIntent(tap, true)

        NotificationManagerCompat.from(ctx).notify(t.id.toInt(), builder.build())
    }

    /** Usuwa powiadomienie timera i wycisza jego dźwięk. */
    fun cancel(ctx: Context, id: Long) {
        AlarmSoundService.stop(ctx, id)
        NotificationManagerCompat.from(ctx).cancel(id.toInt())
    }
}

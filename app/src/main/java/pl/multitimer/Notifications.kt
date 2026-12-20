package pl.multitimer

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifications {
    // Dźwięk kanału nie da się zmieniać per powiadomienie, dlatego są dwa kanały.
    private const val CHANNEL_SOUND = "timer_sound"
    private const val CHANNEL_SILENT = "timer_silent"
    private const val OLD_CHANNEL = "timer_alarms"   // z wersji 1.0

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(OLD_CHANNEL)

        if (nm.getNotificationChannel(CHANNEL_SOUND) == null) {
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SOUND, "Timery – z dźwiękiem", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Upływ czasu timerów z włączonym dźwiękiem"
                    setSound(
                        sound,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_SILENT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SILENT, "Timery – bez dźwięku", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Upływ czasu timerów z wyłączonym dźwiękiem"
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        }
    }

    fun messageText(t: TimerItem): String = when {
        t.message.isNotBlank() -> t.message
        t.state == TimerState.RUNNING ->
            "Cykl #${t.firedCount} zakończony · następny za ${formatDuration(t.intervalMs)}"
        else -> "Czas minął"
    }

    @SuppressLint("MissingPermission")
    fun showFired(ctx: Context, t: TimerItem) {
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

        val builder = NotificationCompat.Builder(ctx, if (t.sound) CHANNEL_SOUND else CHANNEL_SILENT)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(t.displayName)
            .setContentText(messageText(t))
            .setStyle(NotificationCompat.BigTextStyle().bigText(messageText(t)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(tap)
        if (!t.sound) builder.setSilent(true)
        if (t.popup) builder.setFullScreenIntent(tap, true)

        NotificationManagerCompat.from(ctx).notify(t.id.toInt(), builder.build())
    }

    fun cancel(ctx: Context, id: Long) {
        NotificationManagerCompat.from(ctx).cancel(id.toInt())
    }
}

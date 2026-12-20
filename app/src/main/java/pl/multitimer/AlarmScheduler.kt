package pl.multitimer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {
    const val EXTRA_ID = "timer_id"

    fun canScheduleExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun schedule(ctx: Context, id: Long, triggerAt: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = firePending(ctx, id)
        if (canScheduleExact(ctx)) {
            // setAlarmClock: najdokładniejszy, działa też w trybie Doze i bez limitu częstotliwości
            val show = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, show), pi)
        } else {
            // awaryjnie (brak zgody na dokładne alarmy): system może opóźnić o kilka minut
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancel(ctx: Context, id: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(firePending(ctx, id))
    }

    private fun firePending(ctx: Context, id: Long): PendingIntent {
        val intent = Intent(ctx, TimerReceiver::class.java)
            .setAction("pl.multitimer.FIRE.$id")
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            ctx, id.toInt(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

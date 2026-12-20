package pl.multitimer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Odpala się, gdy upłynie czas timera. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        TimerRepository.init(context)
        TimerRepository.onFired(id)?.let { Notifications.showFired(context, it) }
    }
}

/** Przywraca alarmy po restarcie telefonu i po aktualizacji aplikacji. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerRepository.init(context)
        TimerRepository.rescheduleAll()
    }
}

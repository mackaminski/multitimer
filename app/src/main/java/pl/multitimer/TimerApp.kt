package pl.multitimer

import android.app.Application

class TimerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        TimerRepository.init(this)
        TimerRepository.rescheduleAll()
    }

    companion object {
        /** Czy główne okno aplikacji jest teraz na ekranie (ustawia MainActivity). */
        @Volatile
        var isInForeground: Boolean = false
    }
}

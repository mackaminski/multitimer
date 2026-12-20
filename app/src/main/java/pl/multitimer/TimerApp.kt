package pl.multitimer

import android.app.Application

class TimerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
        TimerRepository.init(this)
        TimerRepository.rescheduleAll()
    }
}

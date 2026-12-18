package ru.tutor.schedule

import android.app.Application

class TutorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
    }
}

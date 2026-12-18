package ru.tutor.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class LessonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0)
        val student = intent.getStringExtra("student") ?: return
        val start = intent.getLongExtra("start", 0)
        Notifier.show(
            context,
            Scheduler.LESSON_NOTIF_BASE + id.toInt(),
            "Скоро урок: $student",
            "Начало в ${fmtTime(start)}"
        )
    }
}

class EveningReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val today = LocalDate.now()
                val unmarked = AppDb.get(app).dao()
                    .getRange(today.startMillis(), today.plusDays(1).startMillis())
                    .count { !it.done }
                if (unmarked > 0) {
                    Notifier.show(
                        app, Scheduler.EVENING_NOTIF_ID,
                        "Итоги дня",
                        "Отметьте проведённые уроки (сегодня без отметки: $unmarked)"
                    )
                }
                Scheduler.scheduleEvening(app)
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Scheduler.rescheduleAll(app)
            } finally {
                pending.finish()
            }
        }
    }
}

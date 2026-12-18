package ru.tutor.schedule

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime

object Notifier {
    const val CHANNEL = "lessons"

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Уроки", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Напоминания об уроках и итогах дня"
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun show(c: Context, notifId: Int, title: String, text: String) {
        createChannel(c)
        val open = PendingIntent.getActivity(
            c, 0,
            Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(notifId, n)
    }
}

object Scheduler {
    private const val EVENING_CODE = Int.MAX_VALUE
    const val EVENING_NOTIF_ID = 1
    const val LESSON_NOTIF_BASE = 1000

    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)

    private fun setAt(c: Context, at: Long, pi: PendingIntent) {
        val a = am(c)
        val exact = Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms()
        try {
            if (exact) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    // ---- напоминание перед уроком ----

    private fun lessonIntent(c: Context, id: Long) =
        Intent(c, LessonReceiver::class.java).setData(Uri.parse("tutor://lesson/$id"))

    fun cancel(c: Context, id: Long) {
        PendingIntent.getBroadcast(
            c, id.toInt(), lessonIntent(c, id),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            am(c).cancel(it)
            it.cancel()
        }
    }

    fun schedule(c: Context, l: Lesson) {
        cancel(c, l.id)
        if (l.done) return
        val at = l.start - Prefs.minutesBefore(c) * 60_000L
        if (at <= System.currentTimeMillis()) return
        val intent = lessonIntent(c, l.id)
            .putExtra("id", l.id)
            .putExtra("student", l.student)
            .putExtra("start", l.start)
        val pi = PendingIntent.getBroadcast(
            c, l.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAt(c, at, pi)
    }

    // ---- вечернее напоминание «отметьте уроки» ----

    private fun eveningIntent(c: Context) =
        Intent(c, EveningReceiver::class.java).setData(Uri.parse("tutor://evening"))

    fun scheduleEvening(c: Context) {
        PendingIntent.getBroadcast(
            c, EVENING_CODE, eveningIntent(c),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            am(c).cancel(it)
            it.cancel()
        }
        if (!Prefs.eveningEnabled(c)) return
        var t = LocalDate.now().atTime(Prefs.eveningHour(c), 0)
        if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
        val pi = PendingIntent.getBroadcast(
            c, EVENING_CODE, eveningIntent(c),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAt(c, t.atZone(zone).toInstant().toEpochMilli(), pi)
    }

    /** Перепланировать всё: при запуске приложения, после перезагрузки, смены настроек. */
    suspend fun rescheduleAll(c: Context) {
        val dao = AppDb.get(c).dao()
        dao.futureUndone(System.currentTimeMillis()).forEach { schedule(c, it) }
        scheduleEvening(c)
    }
}

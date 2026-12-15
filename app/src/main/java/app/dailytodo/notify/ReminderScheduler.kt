package app.dailytodo.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskStatus
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Programa una alarma a la hora de cada tarea con hora que no esté en Done. */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(task: Task) {
        cancel(task.id)
        val date = task.dueDate ?: return
        val time = task.dueTime ?: return
        if (task.deleted || task.status == TaskStatus.DONE) return
        val at = LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant()
        if (at.isBefore(Instant.now())) return
        val pi = pendingIntent(task.id, task.title)
        val ms = at.toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    fun cancel(id: String) {
        alarms.cancel(pendingIntent(id, ""))
    }

    private fun pendingIntent(id: String, title: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setData(Uri.parse("dailytodo://reminder/$id")) // data distinta => PendingIntent distinto por tarea
            .putExtra(ReminderReceiver.EXTRA_ID, id)
            .putExtra(ReminderReceiver.EXTRA_TITLE, title)
        return PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "task_reminders"

        fun createChannel(context: Context) {
            val ch = NotificationChannel(CHANNEL_ID, "Recordatorios de tareas", NotificationManager.IMPORTANCE_HIGH)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }
}

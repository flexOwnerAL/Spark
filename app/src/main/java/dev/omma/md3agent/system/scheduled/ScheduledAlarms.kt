package dev.omma.md3agent.system.scheduled

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import dev.omma.md3agent.R
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.system.notifications.AppChannel
import dev.omma.md3agent.system.notifications.AppNotifications

/**
 * Exact alarms for scheduled agent tasks, mirroring ReminderAlarms: exact
 * when the user allowed it, inexact-but-waking otherwise. The receiver
 * re-arms the next occurrence after every run, so one alarm per task is
 * enough for any recurrence.
 */
class ScheduledAlarms(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    val canScheduleExact: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    val canNotify: Boolean get() = AppNotifications.canPost(context)

    fun schedule(task: ScheduledTask) {
        val at = task.nextRunAt ?: return cancel(task.id)
        val trigger = firePendingIntent(task.id)
        if (canScheduleExact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, trigger)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, trigger)
        }
    }

    fun cancel(taskId: String) {
        alarms.cancel(firePendingIntent(taskId))
    }

    @SuppressLint("MissingPermission")
    fun notifyDone(task: ScheduledTask, chatId: String?, replyPreview: String?) {
        if (!canNotify) return
        val text = replyPreview?.takeIf { it.isNotBlank() } ?: task.prompt
        val notification = NotificationCompat.Builder(context, AppChannel.RESULTS.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title.ifBlank { "Задача по расписанию" })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(AppNotifications.openChatIntent(context, chatId, task.id.hashCode()))
            .build()
        NotificationManagerCompat.from(context).notify(task.id, NOTIFICATION_ID, notification)
    }

    private fun firePendingIntent(taskId: String): PendingIntent {
        val intent = Intent(context, ScheduledTaskReceiver::class.java)
            .setAction(ScheduledTaskReceiver.ACTION_FIRE)
            .setData("$URI_PREFIX$taskId".toUri())
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        private const val NOTIFICATION_ID = 4_200
        private const val URI_PREFIX = "md3agent://scheduled-task/"

        fun taskId(intent: Intent): String? = intent.dataString?.removePrefix(URI_PREFIX)?.takeIf { it.isNotEmpty() }
    }
}

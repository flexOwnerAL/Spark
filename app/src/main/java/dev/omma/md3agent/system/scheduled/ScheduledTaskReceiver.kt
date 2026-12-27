package dev.omma.md3agent.system.scheduled

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.omma.md3agent.App
import kotlinx.coroutines.launch

class ScheduledTaskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as App).container
        val work: suspend () -> Unit = when (intent.action) {
            ACTION_FIRE -> ScheduledAlarms.taskId(intent)?.let { id ->
                { container.scheduledExecutor.run(id) }
            } ?: return
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> {
                {
                    container.scheduled.restore().forEach { overdue ->
                        container.scheduledExecutor.run(overdue.id)
                    }
                }
            }
            else -> return
        }
        val pending = goAsync()
        container.applicationScope.launch {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "dev.omma.md3agent.action.FIRE_SCHEDULED_TASK"
    }
}

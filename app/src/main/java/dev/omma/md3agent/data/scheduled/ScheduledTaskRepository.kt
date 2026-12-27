package dev.omma.md3agent.data.scheduled

import android.content.Context
import androidx.core.content.edit
import dev.omma.md3agent.system.scheduled.ScheduledAlarms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Scheduled agent tasks, stored as one JSON list in SharedPreferences (the
 * same approach as chat drafts) so no database migration is needed. Every
 * mutation re-arms the task's alarm; [restore] re-arms everything after a
 * reboot or an app update.
 */
class ScheduledTaskRepository(
    context: Context,
    private val alarms: ScheduledAlarms,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(ScheduledTask.serializer())

    private val _tasks = MutableStateFlow(load())
    val tasks: StateFlow<List<ScheduledTask>> = _tasks.asStateFlow()

    val canScheduleExact: Boolean get() = alarms.canScheduleExact
    val canNotify: Boolean get() = alarms.canNotify

    fun get(id: String): ScheduledTask? = _tasks.value.firstOrNull { it.id == id }

    /** Creates or updates a task, recomputing its next run and alarm. */
    fun upsert(task: ScheduledTask): ScheduledTask {
        val now = clock()
        val cleaned = task.copy(
            id = task.id.ifBlank { UUID.randomUUID().toString() },
            title = task.title.trim().take(ScheduledTask.MAX_TITLE)
                .ifBlank { task.prompt.trim().lineSequence().firstOrNull()?.take(48).orEmpty() },
            prompt = task.prompt.trim().take(ScheduledTask.MAX_PROMPT),
            hour = task.hour.coerceIn(0, 23),
            minute = task.minute.coerceIn(0, 59),
            daysOfWeek = task.daysOfWeek.filter { it in 1..7 }.toSet(),
            intervalHours = task.intervalHours.coerceIn(1, ScheduledTask.MAX_INTERVAL_HOURS),
            createdAt = if (task.createdAt > 0) task.createdAt else now,
        )
        require(cleaned.prompt.isNotBlank()) { "Промпт задачи пустой" }
        val armed = cleaned.copy(nextRunAt = ScheduleMath.nextRun(cleaned, now))
        _tasks.update { current ->
            (current.filter { it.id != armed.id } + armed).sortedWith(TASK_ORDER)
        }
        persist()
        if (armed.enabled && armed.nextRunAt != null) alarms.schedule(armed) else alarms.cancel(armed.id)
        return armed
    }

    fun setEnabled(id: String, enabled: Boolean) {
        get(id)?.let { upsert(it.copy(enabled = enabled)) }
    }

    fun delete(id: String) {
        alarms.cancel(id)
        _tasks.update { current -> current.filter { it.id != id } }
        persist()
    }

    /**
     * Records a finished run: stamps last run/chat, then either re-arms the
     * next occurrence or, for one-off tasks, disables the task.
     */
    fun markRun(id: String, chatId: String?): ScheduledTask? {
        val task = get(id) ?: return null
        val now = clock()
        val updated = if (task.kind == ScheduleKind.ONCE) {
            task.copy(enabled = false, lastRunAt = now, lastChatId = chatId, nextRunAt = null)
        } else {
            val stamped = task.copy(lastRunAt = now, lastChatId = chatId)
            stamped.copy(nextRunAt = ScheduleMath.nextRun(stamped, now))
        }
        _tasks.update { current -> current.map { if (it.id == id) updated else it }.sortedWith(TASK_ORDER) }
        persist()
        if (updated.enabled && updated.nextRunAt != null) alarms.schedule(updated) else alarms.cancel(id)
        return updated
    }

    /**
     * Re-arms every enabled task (boot, app update, timezone change).
     * Recurring runs missed while the device was off are skipped to the
     * next slot instead of firing in a burst; a missed one-off task is
     * returned so the caller can run it now.
     */
    fun restore(): List<ScheduledTask> {
        val now = clock()
        val overdueOnce = mutableListOf<ScheduledTask>()
        val refreshed = _tasks.value.map { task ->
            when {
                !task.enabled -> task.copy(nextRunAt = null).also { alarms.cancel(it.id) }
                task.kind == ScheduleKind.ONCE && (task.onceAt ?: Long.MAX_VALUE) <= now -> {
                    overdueOnce += task
                    task
                }
                else -> {
                    val next = ScheduleMath.nextRun(task, now)
                    task.copy(nextRunAt = next).also { armed ->
                        if (next != null) alarms.schedule(armed) else alarms.cancel(armed.id)
                    }
                }
            }
        }
        _tasks.value = refreshed.sortedWith(TASK_ORDER)
        persist()
        return overdueOnce
    }

    /** Replaces all tasks (backup import) and re-arms their alarms. */
    fun replaceAll(imported: List<ScheduledTask>) {
        _tasks.value.forEach { alarms.cancel(it.id) }
        val now = clock()
        // An imported one-off task whose moment already passed stays
        // disabled instead of firing the moment the backup lands.
        _tasks.value = imported.map { task ->
            if (task.kind == ScheduleKind.ONCE && (task.onceAt ?: Long.MAX_VALUE) <= now) {
                task.copy(enabled = false, nextRunAt = null)
            } else {
                task
            }
        }.sortedWith(TASK_ORDER)
        persist()
        restore()
    }

    private fun load(): List<ScheduledTask> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .sortedWith(TASK_ORDER)
    }

    private fun persist() {
        prefs.edit { putString(KEY_TASKS, json.encodeToString(serializer, _tasks.value)) }
    }

    private companion object {
        const val PREFS_NAME = "scheduled_tasks"
        const val KEY_TASKS = "tasks"
        val TASK_ORDER = compareBy<ScheduledTask> { it.nextRunAt ?: Long.MAX_VALUE }.thenBy { it.title.lowercase() }
    }
}

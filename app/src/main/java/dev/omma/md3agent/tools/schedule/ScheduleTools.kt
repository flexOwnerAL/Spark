package dev.omma.md3agent.tools.schedule

import dev.omma.md3agent.data.scheduled.ScheduleKind
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.data.scheduled.ScheduledTaskRepository
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolArgumentException
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalArray
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE yyyy-MM-dd HH:mm", Locale.ENGLISH)

private fun formatAt(epochMillis: Long?): String =
    epochMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(FORMAT) } ?: "—"

private fun ScheduledTask.describeForModel(): String =
    "[$id] $title — ${describe()}, next: ${formatAt(nextRunAt)}${if (enabled) "" else " (disabled)"}\nPrompt: $prompt"

/**
 * Lets the model set up recurring agent work from chat («каждое утро присылай
 * погоду и план дня»): the prompt runs in a fresh chat on schedule and the
 * user is notified with the reply.
 */
class ScheduleTaskTool(private val tasks: ScheduledTaskRepository) : Tool {
    override val spec = ToolSpec(
        name = NAME,
        description = "Schedules a recurring or one-off agent task: at the chosen time a new chat starts with your " +
            "\"prompt\" as the first message, you answer it with tools as usual, and the user gets a notification " +
            "with the reply. Use for requests like \"every morning send me X\" or \"tomorrow at 9 check Y\". " +
            "Kinds: \"daily\" (hour/minute), \"weekly\" (days 1=Mon..7=Sun + hour/minute), \"every_hours\" " +
            "(interval_hours), \"once\" (at, local ISO time). Write the prompt as a self-contained instruction " +
            "in the user's language, including what the reply should contain.",
        parameters = objectSchema(required = listOf("prompt", "kind")) {
            stringProperty("prompt", "Self-contained instruction for the scheduled run")
            stringProperty("title", "Short task name shown in the list and notification")
            stringProperty("kind", "daily, weekly, every_hours or once")
            integerProperty("hour", "Local hour 0-23 for daily/weekly", minimum = 0, maximum = 23)
            integerProperty("minute", "Local minute 0-59 for daily/weekly", minimum = 0, maximum = 59)
            integerProperty("interval_hours", "Hours between runs for every_hours", minimum = 1, maximum = ScheduledTask.MAX_INTERVAL_HOURS)
            stringProperty("at", "Local date and time for once, ISO format like 2026-10-08T18:30")
            putJsonArrayDays()
        },
    )

    private fun kotlinx.serialization.json.JsonObjectBuilder.putJsonArrayDays() {
        put(
            "days",
            kotlinx.serialization.json.buildJsonObject {
                put("type", JsonPrimitive("array"))
                put("description", JsonPrimitive("Weekdays for weekly: 1=Monday .. 7=Sunday"))
                put("items", kotlinx.serialization.json.buildJsonObject {
                    put("type", JsonPrimitive("integer"))
                    put("minimum", JsonPrimitive(1))
                    put("maximum", JsonPrimitive(7))
                })
            },
        )
    }

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val kind = when (arguments.requireString("kind").lowercase()) {
            "daily" -> ScheduleKind.DAILY
            "weekly" -> ScheduleKind.WEEKLY
            "every_hours", "interval" -> ScheduleKind.EVERY_HOURS
            "once" -> ScheduleKind.ONCE
            else -> throw ToolArgumentException("kind must be daily, weekly, every_hours or once")
        }
        val onceAt = if (kind == ScheduleKind.ONCE) {
            val raw = arguments.optionalString("at")
                ?: throw ToolArgumentException("at is required for a one-off task")
            try {
                LocalDateTime.parse(raw.trim().replace(' ', 'T'))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (e: DateTimeParseException) {
                throw ToolArgumentException("at must look like 2026-10-08T18:30 in the user's local time")
            }
        } else {
            null
        }
        if (onceAt != null && onceAt <= System.currentTimeMillis()) {
            return ToolOutcome.error("That time is in the past")
        }
        val task = try {
            tasks.upsert(
                ScheduledTask(
                    id = "",
                    title = arguments.optionalString("title").orEmpty(),
                    prompt = arguments.requireString("prompt"),
                    kind = kind,
                    hour = arguments.optionalInt("hour") ?: 8,
                    minute = arguments.optionalInt("minute") ?: 0,
                    daysOfWeek = arguments.optionalArray("days")
                        .mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                        .filter { it in 1..7 }
                        .toSet(),
                    intervalHours = arguments.optionalInt("interval_hours") ?: 24,
                    onceAt = onceAt,
                ),
            )
        } catch (e: IllegalArgumentException) {
            return ToolOutcome.error(e.message.orEmpty())
        }
        val notes = buildList {
            if (!tasks.canNotify) add("Notifications are turned off for the app, so the user will not see the result until they allow them.")
            if (!tasks.canScheduleExact) add("Exact alarms are not allowed, so runs may start a few minutes late.")
        }
        return ToolOutcome(
            (listOf("Scheduled: ${task.describeForModel()}") + notes).joinToString("\n"),
        )
    }

    companion object {
        const val NAME = "schedule_task"
    }
}

class ListScheduledTasksTool(private val tasks: ScheduledTaskRepository) : Tool {
    override val spec = ToolSpec(
        name = NAME,
        description = "Lists the user's scheduled agent tasks with their next run times.",
        parameters = objectSchema(required = emptyList()) {},
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val all = tasks.tasks.value
        if (all.isEmpty()) return ToolOutcome("No scheduled tasks")
        return ToolOutcome(all.joinToString("\n\n") { it.describeForModel() })
    }

    companion object {
        const val NAME = "list_scheduled_tasks"
    }
}

class CancelScheduledTaskTool(private val tasks: ScheduledTaskRepository) : Tool {
    override val spec = ToolSpec(
        name = NAME,
        description = "Deletes a scheduled agent task by the id from list_scheduled_tasks.",
        parameters = objectSchema(required = listOf("id")) {
            stringProperty("id", "Task id")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val id = arguments.requireString("id")
        val task = tasks.get(id) ?: return ToolOutcome.error("No scheduled task with id $id")
        tasks.delete(id)
        return ToolOutcome("Deleted scheduled task: ${task.title}")
    }

    companion object {
        const val NAME = "cancel_scheduled_task"
    }
}

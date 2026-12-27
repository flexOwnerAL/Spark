package dev.omma.md3agent.data.scheduled

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Serializable
enum class ScheduleKind {
    /** Run once at [ScheduledTask.onceAt]. */
    ONCE,

    /** Every day at hour:minute local time («каждое утро в 8:00»). */
    DAILY,

    /** On the chosen weekdays at hour:minute local time. */
    WEEKLY,

    /** Every [ScheduledTask.intervalHours] hours, anchored at the previous run. */
    EVERY_HOURS,
}

/**
 * A prompt the agent runs on a schedule. Each run starts a fresh chat with
 * [prompt] as the first message; when the reply is done the user gets a
 * notification that opens that chat.
 */
@Serializable
data class ScheduledTask(
    val id: String,
    val title: String,
    val prompt: String,
    val kind: ScheduleKind = ScheduleKind.DAILY,
    val hour: Int = 8,
    val minute: Int = 0,
    /** ISO day numbers, 1 = Monday … 7 = Sunday. WEEKLY only. */
    val daysOfWeek: Set<Int> = emptySet(),
    val intervalHours: Int = 24,
    val onceAt: Long? = null,
    val enabled: Boolean = true,
    val createdAt: Long = 0L,
    val lastRunAt: Long? = null,
    val lastChatId: String? = null,
    val nextRunAt: Long? = null,
) {
    /** Human schedule, e.g. «каждый день в 08:00», «пн, ср, пт в 09:30». */
    fun describe(): String = when (kind) {
        ScheduleKind.ONCE -> "один раз"
        ScheduleKind.DAILY -> "каждый день в ${timeText()}"
        ScheduleKind.WEEKLY -> {
            val days = daysOfWeek.sorted().joinToString(", ") { DAY_NAMES[it - 1] }
            if (days.isEmpty()) "каждый день в ${timeText()}" else "$days в ${timeText()}"
        }
        ScheduleKind.EVERY_HOURS -> "каждые $intervalHours ч"
    }

    fun timeText(): String = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    companion object {
        val DAY_NAMES = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
        const val MAX_TITLE = 80
        const val MAX_PROMPT = 4_000
        const val MAX_INTERVAL_HOURS = 24 * 30
    }
}

/**
 * Next fire time strictly after [afterMillis], in the device zone. Pure and
 * unit-tested; the repository and the alarm layer both go through here so
 * the UI preview and the real alarm can never disagree.
 */
object ScheduleMath {
    fun nextRun(task: ScheduledTask, afterMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!task.enabled) return null
        return when (task.kind) {
            ScheduleKind.ONCE -> task.onceAt?.takeIf { it > afterMillis }
            ScheduleKind.EVERY_HOURS -> {
                val step = task.intervalHours.coerceIn(1, ScheduledTask.MAX_INTERVAL_HOURS) * MILLIS_PER_HOUR
                val anchor = task.lastRunAt ?: task.createdAt
                if (anchor <= 0L || afterMillis < anchor) {
                    afterMillis + step
                } else {
                    val elapsedSteps = (afterMillis - anchor) / step
                    anchor + (elapsedSteps + 1) * step
                }
            }
            ScheduleKind.DAILY, ScheduleKind.WEEKLY -> {
                val time = LocalTime.of(task.hour.coerceIn(0, 23), task.minute.coerceIn(0, 59))
                val after = Instant.ofEpochMilli(afterMillis).atZone(zone)
                val wanted: Set<DayOfWeek> = if (task.kind == ScheduleKind.DAILY || task.daysOfWeek.isEmpty()) {
                    DayOfWeek.values().toSet()
                } else {
                    task.daysOfWeek.mapNotNull { runCatching { DayOfWeek.of(it) }.getOrNull() }.toSet()
                }
                if (wanted.isEmpty()) return null
                var date: LocalDate = after.toLocalDate()
                repeat(DAYS_TO_SCAN) {
                    if (date.dayOfWeek in wanted) {
                        val candidate: ZonedDateTime = date.atTime(time).atZone(zone)
                        if (candidate.toInstant().toEpochMilli() > afterMillis) {
                            return candidate.toInstant().toEpochMilli()
                        }
                    }
                    date = date.plusDays(1)
                }
                null
            }
        }
    }

    private const val MILLIS_PER_HOUR = 60L * 60 * 1000
    private const val DAYS_TO_SCAN = 8
}

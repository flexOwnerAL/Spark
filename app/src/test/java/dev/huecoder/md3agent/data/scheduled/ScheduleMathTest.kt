package dev.omma.md3agent.data.scheduled

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleMathTest {
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun at(text: String): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun task(
        kind: ScheduleKind,
        hour: Int = 8,
        minute: Int = 0,
        days: Set<Int> = emptySet(),
        intervalHours: Int = 24,
        onceAt: Long? = null,
        createdAt: Long = 0L,
        lastRunAt: Long? = null,
        enabled: Boolean = true,
    ) = ScheduledTask(
        id = "t1",
        title = "Утро",
        prompt = "погода",
        kind = kind,
        hour = hour,
        minute = minute,
        daysOfWeek = days,
        intervalHours = intervalHours,
        onceAt = onceAt,
        enabled = enabled,
        createdAt = createdAt,
        lastRunAt = lastRunAt,
    )

    @Test
    fun `daily runs later today, then tomorrow`() {
        val daily = task(ScheduleKind.DAILY, hour = 8, minute = 30)
        assertEquals(at("2026-12-28T08:30"), ScheduleMath.nextRun(daily, at("2026-12-28T07:00"), zone))
        assertEquals(at("2026-12-29T08:30"), ScheduleMath.nextRun(daily, at("2026-12-28T08:30"), zone))
        assertEquals(at("2026-12-29T08:30"), ScheduleMath.nextRun(daily, at("2026-12-28T23:59"), zone))
    }

    @Test
    fun `weekly skips days that are not chosen`() {
        // 2026-12-28 is a Monday; weekdays only, 09:00.
        val weekdays = task(ScheduleKind.WEEKLY, hour = 9, days = setOf(1, 2, 3, 4, 5))
        assertEquals(at("2026-12-28T09:00"), ScheduleMath.nextRun(weekdays, at("2026-12-28T08:00"), zone))
        // Friday after the run -> next Monday.
        assertEquals(at("2027-01-04T09:00"), ScheduleMath.nextRun(weekdays, at("2027-01-01T10:00"), zone))
    }

    @Test
    fun `every hours anchors at the last run`() {
        val every6 = task(
            ScheduleKind.EVERY_HOURS,
            intervalHours = 6,
            createdAt = at("2026-12-28T00:00"),
            lastRunAt = at("2026-12-28T06:00"),
        )
        assertEquals(at("2026-12-28T12:00"), ScheduleMath.nextRun(every6, at("2026-12-28T06:00"), zone))
        // Missed slots collapse into the next future one, no burst.
        assertEquals(at("2026-12-29T00:00"), ScheduleMath.nextRun(every6, at("2026-12-28T23:00"), zone))
    }

    @Test
    fun `once in the past and disabled tasks never run`() {
        val once = task(ScheduleKind.ONCE, onceAt = at("2026-12-28T10:00"))
        assertEquals(at("2026-12-28T10:00"), ScheduleMath.nextRun(once, at("2026-12-28T09:00"), zone))
        assertNull(ScheduleMath.nextRun(once, at("2026-12-28T10:00"), zone))
        assertNull(ScheduleMath.nextRun(task(ScheduleKind.DAILY, enabled = false), at("2026-12-28T07:00"), zone))
    }
}

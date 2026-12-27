package dev.omma.md3agent.data.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours

class UpdatePromptPolicyTest {
    private val available = UpdateStatus.Available("0.9.6", "page", "apk")

    @Test
    fun checksOnlyAfterTheInterval() {
        val last = 1_000_000L
        assertFalse(UpdatePromptPolicy.shouldCheck(last + 11.hours.inWholeMilliseconds, last))
        assertTrue(UpdatePromptPolicy.shouldCheck(last + 12.hours.inWholeMilliseconds, last))
    }

    @Test
    fun failedCheckRetriesAfterAnHourNotEveryLaunch() {
        val failed = 1_000_000L
        // No successful check yet, but the failure an hour ago still throttles.
        assertFalse(UpdatePromptPolicy.shouldCheck(failed + 59 * 60_000L, 0, failed))
        assertTrue(UpdatePromptPolicy.shouldCheck(failed + 60 * 60_000L, 0, failed))
    }

    @Test
    fun disabledNeverChecks() {
        assertFalse(UpdatePromptPolicy.shouldCheck(Long.MAX_VALUE / 2, 0, 0, enabled = false))
    }

    @Test
    fun offersAnAvailableVersionOnce() {
        assertEquals(available, UpdatePromptPolicy.offerFor(available, ""))
        assertNull(UpdatePromptPolicy.offerFor(available, "0.9.6"))
    }

    @Test
    fun otherStatusesOfferNothing() {
        assertNull(UpdatePromptPolicy.offerFor(UpdateStatus.UpToDate("0.9.5"), ""))
        assertNull(UpdatePromptPolicy.offerFor(UpdateStatus.Unreachable("test"), ""))
    }
}

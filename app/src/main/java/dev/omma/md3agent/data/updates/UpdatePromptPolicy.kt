package dev.omma.md3agent.data.updates

import kotlin.time.Duration.Companion.hours

object UpdatePromptPolicy {
    private val CHECK_INTERVAL_MS = 12.hours.inWholeMilliseconds
    private val FAILURE_RETRY_INTERVAL_MS = 1.hours.inWholeMilliseconds

    /**
     * Background checks run at most every 12 hours after a successful one.
     * A failed check (offline, GitHub unreachable) retries sooner — after an
     * hour — instead of on every launch, so a dead network does not turn
     * each cold start into a round of doomed requests.
     */
    fun shouldCheck(
        now: Long,
        lastCheckAt: Long,
        lastFailedAt: Long = 0,
        enabled: Boolean = true,
    ): Boolean = enabled &&
        (lastCheckAt == 0L || now - lastCheckAt >= CHECK_INTERVAL_MS) &&
        (lastFailedAt == 0L || now - lastFailedAt >= FAILURE_RETRY_INTERVAL_MS)

    fun offerFor(status: UpdateStatus, dismissedVersion: String): UpdateStatus.Available? =
        (status as? UpdateStatus.Available)?.takeIf { it.version != dismissedVersion }
}

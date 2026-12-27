package dev.omma.md3agent.conversation

import dev.omma.md3agent.llm.ProviderException
import dev.omma.md3agent.net.NetworkFailureKind

object ReplyRetry {
    data class Plan(val delayMs: Long, val limit: Int)

    const val MAX_ATTEMPTS = 10
    const val MAX_ATTEMPTS_MALFORMED = 3
    const val MAX_ATTEMPTS_RATE_LIMITED = 5
    const val MAX_ATTEMPTS_TRUNCATED = 5
    const val MAX_ATTEMPTS_EMPTY = 3
    const val MAX_ATTEMPTS_RATE_LIMIT = 6
    private const val FIRST_DELAY_MS = 2_000L
    private const val MAX_DELAY_MS = 60_000L
    private const val MAX_RATE_LIMIT_DELAY_MS = 300_000L
    private const val MAX_DOUBLINGS = 5
    private const val REQUEST_TIMEOUT = 408
    private const val TOO_EARLY = 425
    private const val TOO_MANY_REQUESTS = 429
    private const val IN_STREAM_ERROR = 0
    private val SERVER_ERRORS = 500..599
    private val TRANSIENT_MARKERS = listOf(
        "overloaded", "internal server error", "temporarily", "try again",
        "unavailable", "timeout", "timed out", "capacity",
        "rate limit", "rate_limit", "too many requests",
    )

    fun plan(failure: Throwable, attempt: Int, waitOutRateLimit: Boolean = false): Plan? {
        val limit = if (waitOutRateLimit && isRateLimit(failure)) MAX_ATTEMPTS_RATE_LIMIT else limitFor(failure)
        if (limit == 0 || attempt !in 1..limit) return null
        return Plan(delayFor(failure, attempt), limit)
    }

    fun isRateLimit(failure: Throwable): Boolean = failure is ProviderException.Http && failure.code == TOO_MANY_REQUESTS

    fun delayMs(attempt: Int): Long =
        (FIRST_DELAY_MS shl (attempt - 1).coerceIn(0, MAX_DOUBLINGS)).coerceAtMost(MAX_DELAY_MS)

    private fun delayFor(failure: Throwable, attempt: Int): Long {
        val backoff = delayMs(attempt)
        // A 429's Retry-After is the provider telling us exactly when to
        // come back; honour it over our own backoff, within sane bounds.
        val hinted = (failure as? ProviderException.Http)?.retryAfterMs ?: return backoff
        return maxOf(backoff, hinted.coerceIn(1_000L, MAX_RATE_LIMIT_DELAY_MS))
    }

    private fun limitFor(failure: Throwable): Int = when (failure) {
        is ProviderException.Network -> if (failure.kind == NetworkFailureKind.INSECURE) 0 else MAX_ATTEMPTS
        is ProviderException.Http -> when {
            // Compaction handles these in the runner; a plain retry of the
            // same oversized prompt would fail identically forever.
            ReplyErrors.isContextLimit(failure) -> 0
            ReplyErrors.isQuotaSpent(failure) -> 0
            failure.code == TOO_MANY_REQUESTS -> MAX_ATTEMPTS_RATE_LIMITED
            isTransient(failure) -> MAX_ATTEMPTS
            else -> 0
        }
        is ProviderException.Truncated -> MAX_ATTEMPTS_TRUNCATED
        is ProviderException.EmptyResponse -> MAX_ATTEMPTS_EMPTY
        is ProviderException.MalformedResponse -> MAX_ATTEMPTS_MALFORMED
        // Filtered / InvalidConfiguration / bugs: retrying changes nothing.
        else -> 0
    }

    private fun isTransient(failure: ProviderException.Http): Boolean = when (failure.code) {
        IN_STREAM_ERROR -> failure.message.orEmpty().let { text ->
            TRANSIENT_MARKERS.any { text.contains(it, ignoreCase = true) }
        }
        REQUEST_TIMEOUT, TOO_EARLY -> true
        else -> failure.code in SERVER_ERRORS
    }
}

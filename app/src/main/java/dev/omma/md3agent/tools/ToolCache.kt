package dev.omma.md3agent.tools

import java.util.concurrent.ConcurrentHashMap

/**
 * Short-lived in-memory cache for read-only tool results (web search, weather,
 * currency, …). The model often repeats the same lookup within a chat or
 * across rounds; answering from memory is instant and spares the network.
 * Only successful, attachment-free outcomes are stored, entries expire by
 * their tool's TTL, and the map is capped so it cannot grow without bound.
 */
class ToolCache(private val clock: () -> Long = System::currentTimeMillis) {
    private data class Entry(val outcome: ToolOutcome, val expiresAt: Long)

    private val entries = ConcurrentHashMap<String, Entry>()

    fun get(key: String): ToolOutcome? {
        val entry = entries[key] ?: return null
        if (clock() >= entry.expiresAt) {
            entries.remove(key, entry)
            return null
        }
        return entry.outcome
    }

    fun put(key: String, outcome: ToolOutcome, ttlMs: Long) {
        if (ttlMs <= 0 || outcome.isError || outcome.isDenied || outcome.attachments.isNotEmpty()) return
        if (entries.size >= MAX_ENTRIES) evictExpiredOrOldest()
        entries[key] = Entry(outcome, clock() + ttlMs)
    }

    fun clear() = entries.clear()

    val size: Int get() = entries.size

    private fun evictExpiredOrOldest() {
        val now = clock()
        entries.entries.removeIf { it.value.expiresAt <= now }
        while (entries.size >= MAX_ENTRIES) {
            val oldest = entries.entries.minByOrNull { it.value.expiresAt } ?: return
            entries.remove(oldest.key, oldest.value)
        }
    }

    private companion object {
        const val MAX_ENTRIES = 256
    }
}

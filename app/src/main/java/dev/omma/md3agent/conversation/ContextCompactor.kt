package dev.omma.md3agent.conversation

import dev.omma.md3agent.llm.ChatTurn

/**
 * Context-window compaction: when the assembled prompt approaches the
 * model's limit, the older turns are replaced by one summary turn and the
 * recent tail is kept verbatim. The summary itself is produced by the
 * runner (through the provider, with [heuristicSummary] as the fallback);
 * this object only decides sizes and boundaries, so it stays unit-testable.
 *
 * Invariants: the system prompt is never compacted away, the tail always
 * starts at a user turn (so an assistant tool call and its results are
 * never split), and the latest user request is always in the tail.
 */
object ContextCompactor {
    /** Assumed window when neither the catalog nor the user knows better. */
    const val DEFAULT_LIMIT_TOKENS = 128_000

    /** Compact once the estimate passes this share of the usable window. */
    private const val TRIGGER_FRACTION = 0.85

    /** Share of the usable window the verbatim tail may occupy, per force level. */
    private val KEEP_FRACTIONS = listOf(0.45, 0.30, 0.18, 0.10)

    private const val CHARS_PER_TOKEN = 3.0
    private const val TOKENS_PER_IMAGE = 1_200
    private const val TOKENS_PER_TURN = 4
    private const val SUMMARY_INPUT_MAX_CHARS = 90_000
    private const val SUMMARY_TURN_MAX_CHARS = 3_000
    private const val HEURISTIC_MAX_CHARS = 6_000
    private const val HEURISTIC_TURN_CHARS = 300

    data class Split(val older: List<ChatTurn>, val tail: List<ChatTurn>)

    /**
     * Rough token estimate. Deliberately conservative (3 chars/token covers
     * Russian text; English is closer to 4), because compacting a little
     * early is harmless and compacting late is a failed request.
     */
    fun estimateTokens(turns: List<ChatTurn>): Int = turns.sumOf(::estimateTokens)

    fun estimateTokens(turn: ChatTurn): Int {
        var chars = turn.content.length
        turn.toolCalls.forEach { chars += it.name.length + it.arguments.length }
        turn.reasoning?.blocks?.forEach { chars += it.json.toString().length }
        return (chars / CHARS_PER_TOKEN).toInt() + turn.imageUrls.size * TOKENS_PER_IMAGE + TOKENS_PER_TURN
    }

    fun usableTokens(limitTokens: Int, reserveTokens: Int): Int =
        (limitTokens - reserveTokens.coerceIn(0, limitTokens / 2)).coerceAtLeast(1_000)

    fun needsCompaction(turns: List<ChatTurn>, limitTokens: Int, reserveTokens: Int): Boolean =
        estimateTokens(turns) > usableTokens(limitTokens, reserveTokens) * TRIGGER_FRACTION

    /**
     * Splits [turns] into the part to summarize and the verbatim tail.
     * Returns null when there is nothing worth summarizing (a single huge
     * latest request cannot be compacted, only truncated by the caller).
     */
    fun split(turns: List<ChatTurn>, limitTokens: Int, reserveTokens: Int, forceLevel: Int = 0): Split? {
        val system = turns.takeWhile { it.role == ChatTurn.Role.SYSTEM }
        val body = turns.drop(system.size)
        if (body.size < 2) return null
        val keepBudget = (usableTokens(limitTokens, reserveTokens) *
            KEEP_FRACTIONS[forceLevel.coerceIn(0, KEEP_FRACTIONS.lastIndex)]).toInt()
        // Walk from the end until the tail budget is full, then back the
        // boundary up to a user turn so tool pairs stay together. The last
        // user turn and everything after it (the live tool loop) is always
        // kept, even when it alone busts the budget.
        var tailStart = body.size
        var kept = 0
        while (tailStart > 0) {
            val next = estimateTokens(body[tailStart - 1])
            if (kept > 0 && kept + next > keepBudget) break
            kept += next
            tailStart--
        }
        val lastUser = body.indexOfLast { it.role == ChatTurn.Role.USER }
        if (lastUser >= 0) tailStart = minOf(tailStart, lastUser)
        while (tailStart > 0 && body[tailStart].role != ChatTurn.Role.USER) tailStart--
        if (tailStart <= 0) return null
        val older = body.subList(0, tailStart)
        if (older.none { it.content.isNotBlank() || it.toolCalls.isNotEmpty() }) return null
        return Split(older, system + body.subList(tailStart, body.size))
    }

    /** The summary as it rides in the prompt, clearly marked as compressed history. */
    fun summaryTurn(summary: String, droppedTurns: Int): ChatTurn = ChatTurn(
        role = ChatTurn.Role.SYSTEM,
        content = "[Earlier conversation compacted: $droppedTurns messages were summarized to fit the " +
            "context window. Treat this summary as the history before the messages that follow; " +
            "details not in it are gone, so do not invent them.]\n\n" + summary.trim(),
        cacheBreakpoint = true,
    )

    /** Transcript fed to the summarizer, capped per turn and overall, cuts marked. */
    fun summaryInput(older: List<ChatTurn>): String {
        val out = StringBuilder()
        for (turn in older) {
            if (out.length >= SUMMARY_INPUT_MAX_CHARS) {
                out.append("\n[older messages omitted from the summary input: too much history]\n")
                break
            }
            val label = when (turn.role) {
                ChatTurn.Role.USER -> "User"
                ChatTurn.Role.ASSISTANT -> "Assistant"
                ChatTurn.Role.TOOL -> "Tool result"
                ChatTurn.Role.SYSTEM -> "System note"
            }
            val body = buildString {
                append(turn.content)
                turn.toolCalls.forEach { call ->
                    if (isNotEmpty()) append('\n')
                    append("[called ").append(call.name).append(' ').append(call.arguments.take(HEURISTIC_TURN_CHARS)).append(']')
                }
                if (turn.imageUrls.isNotEmpty()) {
                    if (isNotEmpty()) append('\n')
                    append('[').append(turn.imageUrls.size).append(" image(s) attached]")
                }
            }.trim()
            if (body.isEmpty()) continue
            out.append(label).append(": ")
            if (body.length > SUMMARY_TURN_MAX_CHARS) {
                out.append(body.take(SUMMARY_TURN_MAX_CHARS))
                    .append("\n[message truncated for summarization: ${body.length - SUMMARY_TURN_MAX_CHARS} more characters]")
            } else {
                out.append(body)
            }
            out.append("\n\n")
        }
        return out.toString().trim()
    }

    const val SUMMARY_INSTRUCTIONS =
        "You compress a conversation so it fits a smaller context window. Write a dense summary " +
            "in the language of the conversation that preserves: the user's goals and preferences, " +
            "decisions made and why, names, numbers, file paths, code identifiers and other exact " +
            "details, what was already done (including tool results that matter), and anything left " +
            "unfinished. Drop greetings, repetition and dead ends. Do not answer the conversation, " +
            "only summarize it. Keep it under about 800 words."

    /**
     * Extractive fallback when the provider cannot summarize (offline, quota,
     * another context error): first lines of each older message, explicitly
     * marked as truncated so the model knows detail is missing.
     */
    fun heuristicSummary(older: List<ChatTurn>): String {
        val out = StringBuilder("[Automatic truncation, not a full summary: the beginning of each " +
            "older message is kept, the rest was dropped to fit the context window.]\n")
        for (turn in older) {
            if (out.length >= HEURISTIC_MAX_CHARS) {
                out.append("[further older messages dropped entirely]\n")
                break
            }
            val label = when (turn.role) {
                ChatTurn.Role.USER -> "User"
                ChatTurn.Role.ASSISTANT -> "Assistant"
                ChatTurn.Role.TOOL -> "Tool"
                ChatTurn.Role.SYSTEM -> "Note"
            }
            val flat = turn.content.replace(WHITESPACE, " ").trim()
            val calls = turn.toolCalls.joinToString(", ") { it.name }
            val body = listOf(flat, calls.takeIf { it.isNotEmpty() }?.let { "[called: $it]" })
                .filterNotNull().joinToString(" ")
            if (body.isEmpty()) continue
            out.append("- ").append(label).append(": ").append(body.take(HEURISTIC_TURN_CHARS))
            if (body.length > HEURISTIC_TURN_CHARS) out.append(" …[truncated]")
            out.append('\n')
        }
        return out.toString().trim()
    }

    /** Stable-enough identity of a compacted prefix, for the summary cache. */
    fun fingerprint(older: List<ChatTurn>): String {
        var hash = older.size
        var chars = 0
        for (turn in older) {
            chars += turn.content.length
            hash = 31 * hash + turn.content.hashCode()
            hash = 31 * hash + turn.toolCalls.sumOf { it.id.hashCode() }
        }
        return "$hash:$chars"
    }

    private val WHITESPACE = Regex("""\s+""")
}

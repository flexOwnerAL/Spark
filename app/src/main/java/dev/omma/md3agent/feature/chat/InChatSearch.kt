package dev.omma.md3agent.feature.chat

/**
 * Search inside one chat over the already-built timeline items: user message
 * text and reply text (including work/thought steps). Returns matching item
 * ids in chronological order; navigation wraps around.
 */
object InChatSearch {
    fun matches(items: List<ChatItem>, query: String): List<String> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        return items.filter { item -> item.searchableText().contains(needle, ignoreCase = true) }.map { it.id }
    }

    /** Index of the next match after [current] (wrapping); -1 when there are none. */
    fun next(current: Int, count: Int): Int = if (count <= 0) -1 else (current + 1).mod(count)

    fun previous(current: Int, count: Int): Int = if (count <= 0) -1 else (current - 1).mod(count)

    private fun ChatItem.searchableText(): String = when (this) {
        is ChatItem.LoadEarlier -> ""
        is ChatItem.SubagentNotice -> title
        is ChatItem.User -> content
        is ChatItem.Reply -> buildString {
            end?.fullText?.let(::append)
            parts.forEach { part ->
                when (part) {
                    is ReplyPart.Text -> append('\n').append(part.content)
                    is ReplyPart.Work -> part.steps.forEach { step ->
                        if (step is WorkStep.Thought) append('\n').append(step.text)
                    }
                    else -> Unit
                }
            }
        }
    }
}

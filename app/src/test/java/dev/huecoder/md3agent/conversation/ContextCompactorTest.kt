package dev.omma.md3agent.conversation

import dev.omma.md3agent.llm.ChatTurn
import dev.omma.md3agent.llm.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextCompactorTest {
    private fun user(text: String) = ChatTurn(ChatTurn.Role.USER, text)
    private fun assistant(text: String) = ChatTurn(ChatTurn.Role.ASSISTANT, text)

    private fun history(pairs: Int, chars: Int): List<ChatTurn> =
        listOf(ChatTurn(ChatTurn.Role.SYSTEM, "system")) +
            (1..pairs).flatMap { listOf(user("q$it " + "x".repeat(chars)), assistant("a$it " + "y".repeat(chars))) }

    @Test
    fun `small history needs no compaction`() {
        assertFalse(ContextCompactor.needsCompaction(history(3, 100), 128_000, 8_000))
    }

    @Test
    fun `history near the limit triggers compaction`() {
        assertTrue(ContextCompactor.needsCompaction(history(55, 3_000), 128_000, 8_000))
    }

    @Test
    fun `split keeps the system prompt and a verbatim tail starting at a user turn`() {
        val turns = history(40, 3_000)
        val split = ContextCompactor.split(turns, 128_000, 8_000)
        assertNotNull(split)
        split!!
        assertEquals(ChatTurn.Role.SYSTEM, split.tail.first().role)
        assertEquals(ChatTurn.Role.USER, split.tail[1].role)
        assertTrue(split.older.isNotEmpty())
        assertTrue(split.tail.last().content.startsWith("a40"))
    }

    @Test
    fun `split never separates a tool call from its result`() {
        val call = ToolCall("c1", "web_search", "{}")
        val turns = history(30, 3_000) + listOf(
            user("latest question"),
            ChatTurn(ChatTurn.Role.ASSISTANT, "", toolCalls = listOf(call)),
            ChatTurn(ChatTurn.Role.TOOL, "result", toolCallId = "c1"),
        )
        val split = ContextCompactor.split(turns, 128_000, 8_000)
        assertNotNull(split)
        val tail = split!!.tail
        val callIndex = tail.indexOfFirst { it.toolCalls.isNotEmpty() }
        assertTrue(callIndex >= 0)
        assertEquals(ChatTurn.Role.TOOL, tail[callIndex + 1].role)
        assertTrue(tail.any { it.content == "latest question" })
    }

    @Test
    fun `a single huge request cannot be split`() {
        val turns = listOf(ChatTurn(ChatTurn.Role.SYSTEM, "s"), user("x".repeat(500_000)))
        assertNull(ContextCompactor.split(turns, 128_000, 8_000))
    }

    @Test
    fun `heuristic summary marks its own truncation`() {
        val older = listOf(user("hello " + "x".repeat(2_000)), assistant("answer"))
        val summary = ContextCompactor.heuristicSummary(older)
        assertTrue(summary.contains("truncated"))
        assertTrue(summary.contains("hello"))
    }

    @Test
    fun `summary input caps long messages with a marker`() {
        val input = ContextCompactor.summaryInput(listOf(user("x".repeat(10_000))))
        assertTrue(input.contains("truncated for summarization"))
    }
}

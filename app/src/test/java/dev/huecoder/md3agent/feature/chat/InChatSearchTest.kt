package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class InChatSearchTest {
    private fun user(id: String, text: String) = ChatItem.User(id, text, emptyList())

    private fun reply(id: String, text: String, thought: String? = null) = ChatItem.Reply(
        id = id,
        parts = listOfNotNull(
            thought?.let { ReplyPart.Work(listOf(WorkStep.Thought(it, isStreaming = false))) },
            ReplyPart.Text(text, isStreaming = false),
        ),
        isActive = false,
        isWaiting = false,
        startedAt = 0,
        finishedAt = 1,
        usage = null,
        end = ReplyEnd(emptyList(), dev.omma.md3agent.tools.ReplyUi(emptyList(), emptyList()), text, isLatest = false),
        anchor = MessageEntity(id, "chat", MessageRole.ASSISTANT, text, null, MessageStatus.COMPLETE, null, 0, null, null, null),
    )

    private val items = listOf(
        user("u1", "Расскажи про Котов"),
        reply("a1", "Коты спят долго", thought = "думаю про собак"),
        user("u2", "А собаки?"),
        reply("a2", "Собаки гуляют"),
    )

    @Test
    fun `matches are case-insensitive and chronological`() {
        assertEquals(listOf("u1", "a1"), InChatSearch.matches(items, "кот"))
        assertEquals(listOf("a1", "u2", "a2"), InChatSearch.matches(items, "собак"))
    }

    @Test
    fun `blank query matches nothing`() {
        assertEquals(emptyList<String>(), InChatSearch.matches(items, "  "))
    }

    @Test
    fun `navigation wraps around`() {
        assertEquals(1, InChatSearch.next(0, 3))
        assertEquals(0, InChatSearch.next(2, 3))
        assertEquals(2, InChatSearch.previous(0, 3))
        assertEquals(0, InChatSearch.previous(1, 3))
        assertEquals(-1, InChatSearch.next(0, 0))
        assertEquals(-1, InChatSearch.previous(0, 0))
    }
}

package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.conversation.StreamingDraft
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class ChatTimelineCacheTest {
    private fun row(id: String, role: MessageRole, content: String, at: Long, parentId: String? = null) =
        MessageEntity(
            id = id,
            chatId = "chat",
            role = role,
            content = content,
            reasoning = null,
            status = if (id == "a2") MessageStatus.STREAMING else MessageStatus.COMPLETE,
            errorText = null,
            createdAt = at,
            modelId = null,
            toolCallsJson = null,
            toolCallId = if (role == MessageRole.TOOL) "call1" else null,
            parentId = parentId,
        )

    private val history = listOf(
        row("u1", MessageRole.USER, "привет", 1),
        row("a1", MessageRole.ASSISTANT, "ответ", 2, "u1"),
        row("t1", MessageRole.TOOL, "результат", 3, "a1"),
        row("u2", MessageRole.USER, "ещё", 4, "t1"),
        row("a2", MessageRole.ASSISTANT, "", 5, "u2"),
    )

    private fun draft(content: String) = StreamingDraft(
        messageId = "a2",
        content = content,
        reasoning = "",
        toolCalls = emptyList(),
        runningCallIds = emptySet(),
        awaitingCallId = null,
        usage = null,
    )

    @Test
    fun `streaming tokens reuse historical items as the same instances`() {
        val cache = ChatTimeline.Cache()
        val first = ChatTimeline.build(history, draft("раз"), cache = cache)
        val second = ChatTimeline.build(history, draft("раз два"), cache = cache)

        assertEquals(first.size, second.size)
        // Everything before the live reply is the identical instance.
        for (index in 0 until first.lastIndex) assertSame(first[index], second[index])
        // The live reply itself is rebuilt with the new text.
        assertNotSame(first.last(), second.last())
        val liveText = (second.last() as ChatItem.Reply).parts.filterIsInstance<ReplyPart.Text>().single()
        assertEquals("раз два", liveText.content)
    }

    @Test
    fun `reply carries every row id behind it for deletion`() {
        val items = ChatTimeline.build(history, draft = null)
        val reply = items.filterIsInstance<ChatItem.Reply>().first()
        assertEquals(listOf("a1", "t1"), reply.messageIds)
    }

    @Test
    fun `changed history invalidates the cached piece`() {
        val cache = ChatTimeline.Cache()
        val first = ChatTimeline.build(history, draft = null, cache = cache)
        val edited = history.map { if (it.id == "u1") it.copy(content = "другой") else it }
        val second = ChatTimeline.build(edited, draft = null, cache = cache)
        assertNotSame(first[0], second[0])
        assertEquals("другой", (second[0] as ChatItem.User).content)
        assertSame(first[1], second[1])
    }
}

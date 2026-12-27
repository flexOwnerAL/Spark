package dev.omma.md3agent.feature.home

import dev.omma.md3agent.data.db.ChatSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ChatGroupingTest {
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val today: LocalDate = LocalDate.of(2026, 12, 27)

    private fun at(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun entry(id: String, updated: LocalDate, pinnedAt: Long? = null) = ChatEntry(
        ChatSummary(
            id = id,
            title = id,
            updatedAt = at(updated),
            modelId = null,
            folderId = null,
            lastMessage = null,
            pinnedAt = pinnedAt,
        ),
        draft = null,
    )

    @Test
    fun `pinned chats form the first group, newest pin first`() {
        val entries = listOf(
            entry("today", today),
            entry("old-pinned", today.minusDays(30), pinnedAt = 100),
            entry("new-pinned", today.minusDays(10), pinnedAt = 200),
            entry("yesterday", today.minusDays(1)),
        )
        val groups = ChatGrouping.group(entries, ChatFilter.All, today, zone)
        assertEquals(listOf(ChatAge.PINNED, ChatAge.TODAY, ChatAge.YESTERDAY), groups.map { it.age })
        assertEquals(listOf("new-pinned", "old-pinned"), groups[0].chats.map { it.id })
        assertEquals(listOf("today"), groups[1].chats.map { it.id })
    }

    @Test
    fun `archive and trash keep plain age grouping`() {
        val entries = listOf(entry("pinned", today.minusDays(30), pinnedAt = 100))
        for (filter in listOf(ChatFilter.Archive, ChatFilter.Trash)) {
            val groups = ChatGrouping.group(entries, filter, today, zone)
            assertEquals(listOf(ChatAge.EARLIER), groups.map { it.age })
        }
    }

    @Test
    fun `no pinned chats means no pinned group`() {
        val groups = ChatGrouping.group(listOf(entry("a", today)), ChatFilter.All, today, zone)
        assertEquals(listOf(ChatAge.TODAY), groups.map { it.age })
    }
}

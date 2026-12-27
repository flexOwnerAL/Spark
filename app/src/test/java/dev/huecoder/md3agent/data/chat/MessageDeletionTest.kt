package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.db.MessageNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageDeletionTest {
    // u1 -> a1 -> u2 -> a2 (leaf), plus a branch u2' off a1
    private val nodes = listOf(
        MessageNode("u1", null, 1),
        MessageNode("a1", "u1", 2),
        MessageNode("u2", "a1", 3),
        MessageNode("a2", "u2", 4),
        MessageNode("u2b", "a1", 5),
    )

    @Test
    fun `deleting a middle message re-links its children to its parent`() {
        val plan = MessageDeletion.plan(nodes, listOf("a1"), leafId = "a2")!!
        assertEquals("u1", plan.parentId)
        assertEquals(mapOf("u2" to "a1", "u2b" to "a1"), plan.childParents)
        assertFalse(plan.leafWasDeleted)
    }

    @Test
    fun `deleting the head leaves children parentless`() {
        val plan = MessageDeletion.plan(nodes, listOf("u1"), leafId = "a2")!!
        assertNull(plan.parentId)
        assertEquals(mapOf("a1" to "u1"), plan.childParents)
    }

    @Test
    fun `deleting a whole reply group skips internal children`() {
        // a1 + its tool row t1; u2 hangs off t1
        val withTool = listOf(
            MessageNode("u1", null, 1),
            MessageNode("a1", "u1", 2),
            MessageNode("t1", "a1", 3),
            MessageNode("u2", "t1", 4),
        )
        val plan = MessageDeletion.plan(withTool, listOf("a1", "t1"), leafId = "u2")!!
        assertEquals("u1", plan.parentId)
        assertEquals(mapOf("u2" to "t1"), plan.childParents)
        assertFalse(plan.leafWasDeleted)
    }

    @Test
    fun `deleting the leaf is reported so it can fall back`() {
        val plan = MessageDeletion.plan(nodes, listOf("a2"), leafId = "a2")!!
        assertEquals("u2", plan.parentId)
        assertTrue(plan.childParents.isEmpty())
        assertTrue(plan.leafWasDeleted)
    }

    @Test
    fun `unknown ids produce no plan`() {
        assertNull(MessageDeletion.plan(nodes, listOf("nope"), leafId = "a2"))
        assertNull(MessageDeletion.plan(nodes, emptyList(), leafId = "a2"))
    }
}

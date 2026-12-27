package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.db.MessageNode

/**
 * Pure planning for deleting one message (or every row of one reply) from the
 * parent-linked thread: surviving children are re-linked to the deleted rows'
 * parent so the active path stays connected, and the leaf only falls back
 * when it was deleted itself.
 */
object MessageDeletion {
    data class Plan(
        /** Parent the surviving children move to; null when the thread head was deleted. */
        val parentId: String?,
        /** Surviving children and the parent each one had before the deletion (for undo). */
        val childParents: Map<String, String?>,
        val leafWasDeleted: Boolean,
    )

    fun plan(nodes: List<MessageNode>, deleteIds: Collection<String>, leafId: String?): Plan? {
        val doomed = deleteIds.toSet()
        val byId = nodes.associateBy { it.id }
        val rows = doomed.mapNotNull(byId::get)
        if (rows.isEmpty()) return null
        // The new parent is the first surviving ancestor of the earliest deleted row.
        var parentId = rows.minByOrNull { it.createdAt }?.parentId
        while (parentId != null && parentId in doomed) parentId = byId[parentId]?.parentId
        val childParents = nodes
            .filter { it.parentId in doomed && it.id !in doomed }
            .associate { it.id to it.parentId }
        return Plan(parentId, childParents, leafWasDeleted = leafId != null && leafId in doomed)
    }
}

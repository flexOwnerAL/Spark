package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.db.FolderEntity
import dev.omma.md3agent.data.db.ProjectEntity

data class FolderLook(val glyph: ChatGlyph?, val tint: ChatTint) {
    companion object {
        val Default = FolderLook(glyph = null, tint = ChatTint.Default)

        fun of(iconKey: String?, colorKey: String?) = FolderLook(ChatGlyph.of(iconKey), ChatTint.of(colorKey) ?: ChatTint.Default)
    }
}

val FolderEntity.look: FolderLook get() = FolderLook.of(iconKey, colorKey)

val ProjectEntity.look: FolderLook get() = FolderLook.of(iconKey, colorKey)

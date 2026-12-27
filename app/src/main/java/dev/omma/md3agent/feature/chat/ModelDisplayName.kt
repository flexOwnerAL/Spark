package dev.omma.md3agent.feature.chat

import dev.omma.md3agent.llm.models.PrettyModelName

/**
 * Pretty model names for the chat UI. The rules live in [PrettyModelName] so
 * the catalogue, the picker and the header all show the same name.
 */
object ModelDisplayName {
    /** "anthropic/claude-opus-4-5-20251101" → "Claude Opus 4.5". */
    fun pretty(id: String, providerName: String? = null): String =
        PrettyModelName.pretty(id, providerName)

    /** Shortens an already-displayed name; safe on pretty names and raw ids alike. */
    fun short(name: String): String =
        if (PrettyModelName.looksHuman(name)) name else PrettyModelName.pretty(name)
}

package dev.huecoder.md3agent.tools

import dev.omma.md3agent.data.settings.ChatHeaderOptions
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.feature.chat.applyPromptTemplate
import dev.omma.md3agent.feature.chat.promptTemplateLabel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTemplatesTest {

    @Test
    fun templateFillsEmptyDraft() {
        assertEquals("Переведи на русский:", applyPromptTemplate("Переведи на русский:", ""))
    }

    @Test
    fun templateSubstitutesDraft() {
        assertEquals(
            "Перепиши короче: длинный текст",
            applyPromptTemplate("Перепиши короче: {text}", "длинный текст"),
        )
    }

    @Test
    fun templateKeepsDraftBelow() {
        assertEquals(
            "Исправь ошибки:\nмой текст",
            applyPromptTemplate("Исправь ошибки:", "мой текст"),
        )
    }

    @Test
    fun labelIsFirstLineClipped() {
        assertEquals("Перепиши короче", promptTemplateLabel("Перепиши короче: {text}"))
        assertTrue(promptTemplateLabel("а".repeat(60)).length <= 28)
    }

    @Test
    fun oldChatSettingsJsonStillDecodesWithDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString(
            ChatSettings.serializer(),
            """{"header":"CLASSIC","showContext":true}""",
        )
        assertEquals(ChatHeaderOptions(), decoded.headerOptions)
        assertTrue(decoded.showQuickActions)
        assertTrue(decoded.customPromptTemplates.isEmpty())
    }

    @Test
    fun headerOptionsRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val settings = ChatSettings(
            headerOptions = ChatHeaderOptions(showAgent = true, opacity = 0.5f),
            customPromptTemplates = listOf("Шаблон: {text}"),
        )
        val decoded = json.decodeFromString(
            ChatSettings.serializer(),
            json.encodeToString(ChatSettings.serializer(), settings),
        )
        assertEquals(settings, decoded)
        assertEquals(0.5f, decoded.headerOptions.clampedOpacity)
        assertEquals(
            ChatHeaderOptions.MAX_OPACITY,
            ChatHeaderOptions(opacity = 5f).clampedOpacity,
        )
    }
}

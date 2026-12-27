package dev.omma.md3agent.conversation

import android.util.Log
import dev.omma.md3agent.data.chat.ChatGlyph
import dev.omma.md3agent.data.chat.ChatLook
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.chat.ChatShape
import dev.omma.md3agent.data.chat.ChatTint
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.db.TitleSource
import dev.omma.md3agent.data.models.ModelCatalog
import dev.omma.md3agent.llm.ChatCompletionClient
import dev.omma.md3agent.llm.ChatTurn
import dev.omma.md3agent.llm.CompletionEvent
import dev.omma.md3agent.llm.CompletionOptions
import dev.omma.md3agent.llm.ProviderException
import dev.omma.md3agent.llm.TokenUsage
import dev.omma.md3agent.llm.models.ModelOutput
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ChatTitler(
    private val chats: ChatRepository,
    private val completions: ChatCompletionClient,
    private val catalog: ModelCatalog,
) {
    /**
     * Labels the chat and returns the answer row id plus the tokens the
     * labeling call spent (also when it failed after reporting usage), so
     * the caller can add them to that reply's statistics instead of the
     * title call being invisible spend. Null when no call was made.
     */
    suspend fun labelIfNeeded(chatId: String, model: ResolvedModel): Pair<String, TokenUsage?>? {
        val chat = chats.chat(chatId) ?: return null
        if (chat.titleSource != TitleSource.FIRST_MESSAGE) return null
        val history = chats.history(chatId)
        val question = history.firstOrNull { it.role == MessageRole.USER }?.content?.takeIf { it.isNotBlank() } ?: return null
        val answerRow = history.firstOrNull {
            it.role == MessageRole.ASSISTANT && it.status == MessageStatus.COMPLETE && it.content.isNotBlank()
        } ?: return null
        val answer = answerRow.content
        val traits = catalog.infoLoaded(model.provider.id, model.modelId).traits
        if (traits.output == ModelOutput.IMAGE) return null
        val options = CompletionOptions(
            reasoningEffort = traits.reasoningEfforts.minOrNull().takeIf { traits.reasoning },
            reasoningControl = traits.reasoningControl,
            maxTokens = LABEL_MAX_TOKENS,
        )
        val turns = listOf(
            ChatTurn(ChatTurn.Role.SYSTEM, INSTRUCTIONS),
            ChatTurn(ChatTurn.Role.USER, "User: ${question.take(EXCERPT_CHARS)}\n\nAssistant: ${answer.take(EXCERPT_CHARS)}"),
        )
        val text = StringBuilder()
        var usage: TokenUsage? = null
        try {
            completions.stream(model.provider, model.modelId, turns, options = options).collect { event ->
                when (event) {
                    is CompletionEvent.ContentDelta -> text.append(event.text)
                    is CompletionEvent.Usage -> usage = event.usage
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderException) {
            Log.w(TAG, "Labeling failed", e)
            return answerRow.id to usage
        }
        val label = ChatLabels.parse(text.toString()) ?: return answerRow.id to usage
        chats.applyGeneratedLabel(chatId, label.first, label.second)
        return answerRow.id to usage
    }

    private companion object {
        const val TAG = "ChatTitler"
        const val EXCERPT_CHARS = 1_200
        const val LABEL_MAX_TOKENS = 800

        val INSTRUCTIONS = """
            You label conversations for a chat list. Read the exchange and answer with a single JSON object and nothing else:
            {"title": "...", "icon": "...", "color": "...", "shape": "..."}
            title: 2 to 5 words in the language of the conversation, sentence case, no quotes, no emoji, no final period.
            icon: the closest topic, one of ${ChatGlyph.entries.joinToString { it.key }}.
            color: fits the mood of the topic, one of ${ChatTint.entries.filter { it != ChatTint.THEME }.joinToString { it.key }}.
            shape: any of ${ChatShape.entries.joinToString { it.key }}, vary it so the list does not look uniform.
        """.trimIndent()
    }
}

object ChatLabels {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val TITLE_MAX_CHARS = 60
    private const val TITLE_DECORATIONS = "\"'«»“”."

    fun parse(reply: String): Pair<String, ChatLook>? {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val raw = try {
            json.decodeFromString(RawLabel.serializer(), reply.substring(start, end + 1))
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        val title = raw.title.trim { it.isWhitespace() || it in TITLE_DECORATIONS }.take(TITLE_MAX_CHARS).trim()
        if (title.isEmpty()) return null
        val look = ChatLook(
            glyph = ChatGlyph.of(raw.icon?.lowercase()) ?: ChatGlyph.Default,
            tint = ChatTint.of(raw.color?.lowercase()) ?: ChatTint.entries.random(),
            shape = ChatShape.of(raw.shape?.lowercase()) ?: ChatShape.entries.random(),
        )
        return title to look
    }

    @Serializable
    private data class RawLabel(val title: String, val icon: String? = null, val color: String? = null, val shape: String? = null)
}

package dev.omma.md3agent.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.data.chat.ChatLook
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.chat.SearchHistory
import dev.omma.md3agent.data.chat.SearchSnippet
import dev.omma.md3agent.data.db.MessageRole
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class ChatResult(val chatId: String, val title: String, val look: ChatLook, val match: IntRange?)

data class MessageResult(
    val messageId: String,
    val chatId: String,
    val chatTitle: String,
    val fromUser: Boolean,
    val createdAt: Long,
    val snippet: SearchSnippet,
)

data class SearchResults(
    val query: String = "",
    val chats: List<ChatResult> = emptyList(),
    val messages: List<MessageResult> = emptyList(),
    val hasMoreChats: Boolean = false,
    val hasMoreMessages: Boolean = false,
) {
    val isEmpty: Boolean get() = chats.isEmpty() && messages.isEmpty()
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ChatSearchViewModel(private val chats: ChatRepository, private val history: SearchHistory) : ViewModel() {
    private val query = MutableStateFlow("")
    private val chatLimit = MutableStateFlow(CHAT_PAGE)
    private val messageLimit = MutableStateFlow(MESSAGE_PAGE)

    val recent: StateFlow<List<String>> = history.entries

    val results: StateFlow<SearchResults> = combine(query.debounce(DEBOUNCE_MS), chatLimit, messageLimit) { text, chats, messages ->
        Triple(text, chats, messages)
    }
        .mapLatest { (text, chats, messages) -> if (text.isBlank()) SearchResults() else search(text.trim(), chats, messages) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchResults())

    fun setQuery(text: String) {
        if (text != query.value) {
            chatLimit.value = CHAT_PAGE
            messageLimit.value = MESSAGE_PAGE
        }
        query.value = text
    }

    fun showMoreChats() {
        chatLimit.value += CHAT_PAGE
    }

    fun showMoreMessages() {
        messageLimit.value += MESSAGE_PAGE
    }

    fun remember(text: String) = history.add(text)

    fun forget(text: String) = history.remove(text)

    private suspend fun search(text: String, chatLimit: Int, messageLimit: Int): SearchResults {
        val titledAll = chats.observeSummaries().first()
            .filter { it.trashedAt == null && it.title.contains(text, ignoreCase = true) }
        val titled = titledAll
            .take(chatLimit)
            .map { chat ->
                val at = chat.title.indexOf(text, ignoreCase = true)
                ChatResult(chat.id, chat.title, ChatLook.of(chat.iconKey, chat.colorKey, chat.shapeKey), at until at + text.length)
            }
        // One extra row tells whether another page exists without a count query.
        val hits = chats.searchMessages(text, messageLimit + 1)
        val messages = hits.take(messageLimit).map { hit ->
            MessageResult(
                messageId = hit.messageId,
                chatId = hit.chatId,
                chatTitle = hit.chatTitle,
                fromUser = hit.role == MessageRole.USER,
                createdAt = hit.createdAt,
                snippet = SearchSnippet.around(hit.content, text, SNIPPET_WIDTH),
            )
        }
        return SearchResults(
            query = text,
            chats = titled,
            messages = messages,
            hasMoreChats = titledAll.size > titled.size,
            hasMoreMessages = hits.size > messageLimit,
        )
    }

    private companion object {
        const val DEBOUNCE_MS = 200L
        const val STOP_TIMEOUT_MS = 5_000L
        const val CHAT_PAGE = 8
        const val MESSAGE_PAGE = 40
        const val SNIPPET_WIDTH = 120
    }
}

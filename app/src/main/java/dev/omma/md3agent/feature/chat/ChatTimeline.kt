package dev.omma.md3agent.feature.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import dev.omma.md3agent.R
import dev.omma.md3agent.conversation.ReplyErrors
import dev.omma.md3agent.conversation.StreamingDraft
import dev.omma.md3agent.conversation.TurnAssembler
import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.chat.MessageVersions
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.llm.TokenUsage
import dev.omma.md3agent.llm.ToolCall
import dev.omma.md3agent.net.NetworkFailureKind
import dev.omma.md3agent.subagents.SubagentReport
import dev.omma.md3agent.tools.ChartSpec
import dev.omma.md3agent.tools.ReplyUi
import dev.omma.md3agent.tools.ShowChartTool
import dev.omma.md3agent.tools.ShowDiagramTool
import dev.omma.md3agent.tools.DiagramSpec
import dev.omma.md3agent.tools.ShowUiTool
import dev.omma.md3agent.tools.web.ReadWebpageTool
import dev.omma.md3agent.tools.web.SearchResults
import dev.omma.md3agent.tools.web.WebSearchTool
import dev.omma.md3agent.ui.text.UiText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.net.URI

enum class ToolStatus { AWAITING_APPROVAL, RUNNING, DONE, ERROR, DENIED, CANCELLED }

@Immutable
data class ToolCallUi(
    val id: String,
    val name: String,
    val arguments: JsonObject,
    val status: ToolStatus,
    val result: String?,
    val attachments: List<Attachment> = emptyList(),
)

@Immutable
data class SourceUi(val title: String, val url: String, val host: String)

sealed interface ChatItem {
    val id: String

    @Immutable
    data class User(
        override val id: String,
        val content: String,
        val attachments: List<Attachment>,
        val versions: MessageVersions? = null,
        val createdAt: Long = 0L,
    ) : ChatItem

    @Immutable
    data class SubagentNotice(override val id: String, val title: String, val subagentIds: List<String>, val attachments: List<Attachment> = emptyList()) : ChatItem

    @Immutable
    data object LoadEarlier : ChatItem {
        override val id = "load-earlier"
    }

    data class Reply(
        override val id: String,
        val parts: List<ReplyPart>,
        val isActive: Boolean,
        val isWaiting: Boolean,
        val startedAt: Long,
        val finishedAt: Long?,
        val usage: TokenUsage?,
        val end: ReplyEnd?,
        val anchor: MessageEntity,
        val retry: RetryNotice? = null,
        /** Every DB row behind this reply (rounds + tool results), for deletion. */
        val messageIds: List<String> = listOf(id),
    ) : ChatItem
}

@Immutable
data class RetryNotice(val attempt: Int, val limit: Int, val resumesAt: Long, val reason: UiText)

sealed interface ReplyPart {
    @Immutable
    data class Work(val steps: List<WorkStep>) : ReplyPart {
        val calls: List<ToolCallUi> get() = steps.filterIsInstance<WorkStep.Call>().map { it.call }
    }

    @Immutable
    data class Text(val content: String, val isStreaming: Boolean, val isStopped: Boolean = false) : ReplyPart

    @Immutable
    data class Media(val attachments: List<Attachment>) : ReplyPart

    @Immutable
    data class Chart(val spec: ChartSpec) : ReplyPart

    @Immutable
    data class Diagram(val spec: DiagramSpec) : ReplyPart

    @Immutable
    data class Error(val text: UiText) : ReplyPart
}

sealed interface WorkStep {
    @Immutable
    data class Thought(val text: String, val isStreaming: Boolean) : WorkStep

    @Immutable
    data class Call(val call: ToolCallUi) : WorkStep
}

@Immutable
data class ReplyEnd(
    val sources: List<SourceUi>,
    val ui: ReplyUi,
    val fullText: String,
    val isLatest: Boolean,
)

object ChatTimeline {
    private const val MAX_SOURCES = 8
    private val json = Json { ignoreUnknownKeys = true }

    fun itemFor(messageId: String, messages: List<MessageEntity>, items: List<ChatItem>): String? {
        val createdAt = messages.associate { it.id to it.createdAt }
        val target = createdAt[messageId] ?: return null
        return items.lastOrNull { item -> createdAt[item.id]?.let { it <= target } == true }?.id
    }

    /**
     * Memoised timeline pieces. While a reply streams, the draft changes on
     * every token and [build] runs again; without this cache every historical
     * message was re-decoded (attachments JSON, tool calls, sources) per
     * token. Unchanged user messages and finished replies are returned as the
     * very same instances, so Compose can skip recomposing them too.
     */
    class Cache {
        internal val users = LinkedHashMap<Any, ChatItem.User>(64, 0.75f, true)
        internal val replies = LinkedHashMap<Any, ChatItem.Reply>(64, 0.75f, true)

        internal fun <K, V> getOrPutBounded(map: LinkedHashMap<K, V>, key: K, build: () -> V): V = synchronized(map) {
            map[key]?.let { return it }
            val value = build()
            map[key] = value
            while (map.size > MAX_ENTRIES) map.remove(map.keys.first())
            value
        }

        private companion object {
            const val MAX_ENTRIES = 1024
        }
    }

    fun build(messages: List<MessageEntity>, draft: StreamingDraft?, versions: Map<String, MessageVersions> = emptyMap(), cache: Cache? = null): List<ChatItem> {
        val results = messages.filter { it.role == MessageRole.TOOL }.associateBy { it.toolCallId }
        val items = mutableListOf<ChatItem>()
        val pendingRounds = mutableListOf<MessageEntity>()
        val pendingTools = mutableListOf<MessageEntity>()

        fun flushReply(isLatest: Boolean) {
            if (pendingRounds.isEmpty()) return
            val rounds = pendingRounds.toList()
            val tools = pendingTools.toList()
            pendingRounds.clear()
            pendingTools.clear()
            val live = draft?.takeIf { d -> rounds.any { it.id == d.messageId } }
            items += if (cache == null || live != null || (draft != null && isLatest)) {
                reply(rounds, tools, results, draft, isLatest)
            } else {
                cache.getOrPutBounded(cache.replies, ReplyKey(rounds, tools, isLatest)) {
                    reply(rounds, tools, results, draft = null, isLatest)
                }
            }
        }

        for (row in messages) {
            when (row.role) {
                MessageRole.ASSISTANT -> pendingRounds += row
                MessageRole.TOOL -> if (pendingRounds.isNotEmpty()) pendingTools += row
                MessageRole.USER -> {
                    flushReply(isLatest = false)
                    val reporters = SubagentReport.idsIn(row.contextNote)
                    if (reporters.isNotEmpty()) {
                        val attachments = Attachment.decode(row.attachmentsJson)
                        val earlier = items.lastOrNull() as? ChatItem.SubagentNotice
                        if (earlier == null) {
                            items += ChatItem.SubagentNotice(row.id, row.content, reporters, attachments)
                        } else {
                            items[items.lastIndex] = earlier.copy(
                                subagentIds = (earlier.subagentIds + reporters).distinct(),
                                attachments = earlier.attachments + attachments,
                            )
                        }
                    } else {
                        val version = versions[row.id]
                        items += if (cache == null) {
                            ChatItem.User(row.id, row.content, Attachment.decode(row.attachmentsJson), version, row.createdAt)
                        } else {
                            cache.getOrPutBounded(cache.users, row to version) {
                                ChatItem.User(row.id, row.content, Attachment.decode(row.attachmentsJson), version, row.createdAt)
                            }
                        }
                    }
                }
                MessageRole.SYSTEM, MessageRole.COMPACTION -> Unit
            }
        }
        flushReply(isLatest = true)
        return items
    }

    private data class ReplyKey(val rounds: List<MessageEntity>, val tools: List<MessageEntity>, val isLatest: Boolean)

    private fun reply(rounds: List<MessageEntity>, tools: List<MessageEntity>, results: Map<String?, MessageEntity>, draft: StreamingDraft?, isLatest: Boolean): ChatItem.Reply {
        val live = draft?.takeIf { d -> rounds.any { it.id == d.messageId } }
        val views = rounds.map { RoundView.of(it, live) }
        val isActive = draft != null && isLatest
        val usages = rounds.mapNotNull { row ->
            if (row.promptTokens != null && row.completionTokens != null) TokenUsage(row.promptTokens, row.completionTokens, row.cachedTokens ?: 0) else null
        } + listOfNotNull(live?.usage)
        val parts = views.flatMap { it.parts(results, live?.takeIf { d -> d.messageId == it.row.id }) }.mergeAdjacentWork()
        return ChatItem.Reply(
            id = rounds.first().id,
            parts = parts,
            isActive = isActive,
            isWaiting = isActive && parts.isEmpty(),
            startedAt = rounds.first().createdAt,
            finishedAt = if (isActive) null else rounds.last().finishedAt,
            usage = usages.reduceOrNull(TokenUsage::plus),
            end = if (isActive) null else replyEnd(rounds, results, isLatest),
            anchor = rounds.first(),
            retry = live?.retry?.let { RetryNotice(it.attempt, it.limit, it.resumesAt, errorText(it.error)) },
            messageIds = (rounds + tools).sortedBy { it.createdAt }.map { it.id },
        )
    }

    private class RoundView(val row: MessageEntity, val content: String, val reasoning: String, val calls: List<ToolCall>) {
        fun parts(results: Map<String?, MessageEntity>, live: StreamingDraft?): List<ReplyPart> = buildList {
            val isLive = live != null
            if (reasoning.isNotEmpty()) {
                add(ReplyPart.Work(listOf(WorkStep.Thought(reasoning, isStreaming = isLive && content.isBlank() && calls.isEmpty()))))
            }
            if (content.isNotBlank()) add(ReplyPart.Text(content, isStreaming = isLive, isStopped = row.status == MessageStatus.CANCELLED))
            val generated = Attachment.decode(row.attachmentsJson)
            if (generated.isNotEmpty()) add(ReplyPart.Media(generated))
            val shown = calls.filter { it.name != ShowUiTool.NAME }
            if (shown.isNotEmpty()) {
                val toolCalls = shown.map { it.toUi(results[it.id], live) }
                add(ReplyPart.Work(toolCalls.map(WorkStep::Call)))
                val sharedWithUser = toolCalls.flatMap { call -> call.attachments.filterNot { it.forModel } }
                if (sharedWithUser.isNotEmpty()) add(ReplyPart.Media(sharedWithUser))
                toolCalls.filter { it.name == ShowChartTool.NAME && it.status == ToolStatus.DONE }
                    .mapNotNull { ChartSpec.parse(it.arguments).getOrNull() }
                    .forEach { add(ReplyPart.Chart(it)) }
                toolCalls.filter { it.name == ShowDiagramTool.NAME && it.status == ToolStatus.DONE }
                    .mapNotNull { DiagramSpec.parse(it.arguments).getOrNull() }
                    .forEach { add(ReplyPart.Diagram(it)) }
            }
            when {
                isLive -> Unit
                row.status == MessageStatus.ERROR -> add(ReplyPart.Error(errorText(row.errorText)))
                row.status == MessageStatus.COMPLETE && content.isBlank() && calls.isEmpty() && generated.isEmpty() -> add(ReplyPart.Error(UiText.Resource(R.string.chat_error_empty_response)))
            }
        }

        companion object {
            fun of(row: MessageEntity, live: StreamingDraft?): RoundView {
                val draft = live?.takeIf { it.messageId == row.id }
                return RoundView(
                    row = row,
                    content = draft?.content ?: row.content,
                    reasoning = draft?.reasoning ?: row.reasoning.orEmpty(),
                    calls = draft?.toolCalls ?: TurnAssembler.decodeToolCalls(row.toolCallsJson),
                )
            }
        }
    }

    private fun errorText(stored: String?): UiText {
        val network = stored?.let(ReplyErrors::decodeNetwork)
        return when {
            network != null -> UiText.Resource(network.kind.message, listOf(network.detail))
            stored != null -> UiText.Raw(stored)
            else -> UiText.Resource(R.string.chat_error_unknown)
        }
    }

    @get:StringRes
    private val NetworkFailureKind.message: Int
        get() = when (this) {
            NetworkFailureKind.DROPPED -> R.string.chat_error_network_dropped
            NetworkFailureKind.UNREACHABLE -> R.string.chat_error_network_unreachable
            NetworkFailureKind.STALLED -> R.string.chat_error_network_stalled
            NetworkFailureKind.INSECURE -> R.string.chat_error_network_insecure
        }

    private fun List<ReplyPart>.mergeAdjacentWork(): List<ReplyPart> = fold(mutableListOf()) { merged, part ->
        val previous = merged.lastOrNull()
        if (part is ReplyPart.Work && previous is ReplyPart.Work) {
            merged[merged.lastIndex] = ReplyPart.Work(previous.steps + part.steps)
        } else {
            merged += part
        }
        merged
    }

    private fun ToolCall.toUi(result: MessageEntity?, live: StreamingDraft?): ToolCallUi {
        val status = when {
            result != null -> when (result.status) {
                MessageStatus.ERROR -> ToolStatus.ERROR
                MessageStatus.CANCELLED -> ToolStatus.DENIED
                else -> ToolStatus.DONE
            }
            live?.awaitingCallId == id -> ToolStatus.AWAITING_APPROVAL
            live != null -> ToolStatus.RUNNING
            else -> ToolStatus.CANCELLED
        }
        return ToolCallUi(id, name, parseArguments(arguments), status, result?.content, Attachment.decode(result?.attachmentsJson))
    }

    private fun replyEnd(rows: List<MessageEntity>, results: Map<String?, MessageEntity>, isLatest: Boolean): ReplyEnd {
        val calls = rows.flatMap { TurnAssembler.decodeToolCalls(it.toolCallsJson) }
        val ui = calls.lastOrNull { it.name == ShowUiTool.NAME }?.let { ReplyUi.parse(it.arguments) } ?: ReplyUi(emptyList())
        return ReplyEnd(
            sources = calls.flatMap { sourcesOf(it, results[it.id]) }.distinctBy { it.url }.take(MAX_SOURCES),
            ui = ui,
            fullText = rows.joinToString("\n\n") { it.content }.trim(),
            isLatest = isLatest,
        )
    }

    private fun sourcesOf(call: ToolCall, result: MessageEntity?): List<SourceUi> {
        if (result == null || result.status == MessageStatus.ERROR) return emptyList()
        return when (call.name) {
            WebSearchTool.NAME -> runCatching { json.decodeFromString(SearchResults.serializer(), result.content) }
                .getOrNull()?.results.orEmpty().mapNotNull { source(it.title, it.url) }
            ReadWebpageTool.NAME -> listOfNotNull(
                (parseArguments(call.arguments)["url"] as? JsonPrimitive)?.content?.let { source(title = it, url = it) },
            )
            else -> emptyList()
        }
    }

    private fun source(title: String, url: String): SourceUi? {
        val host = runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: return null
        return SourceUi(title, url, host)
    }

    internal fun parseArguments(raw: String): JsonObject =
        runCatching { json.parseToJsonElement(raw).jsonObject }.getOrDefault(JsonObject(emptyMap()))
}

fun ToolCall.toUi(status: ToolStatus): ToolCallUi =
    ToolCallUi(id, name, ChatTimeline.parseArguments(arguments), status, result = null)

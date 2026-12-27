package dev.omma.md3agent.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.conversation.TurnAssembler
import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.ProviderUsage
import dev.omma.md3agent.llm.ProviderUsageClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Rolling windows for the statistics tab: today, last 7 days, last 30 days, everything. */
enum class StatsPeriod { DAY, WEEK, MONTH, ALL }

/** One bar of a period chart; [start] is the bucket start (epoch millis, local time). */
data class StatsBucket(
    val start: Long,
    val promptTokens: Long,
    val completionTokens: Long,
    val requests: Int,
) {
    val totalTokens: Long get() = promptTokens + completionTokens
}

data class ModelUsage(
    val modelId: String?,
    val requests: Int,
    val promptTokens: Long,
    val completionTokens: Long,
    val cachedTokens: Long,
    val avgReplyMs: Long?,
) {
    val totalTokens: Long get() = promptTokens + completionTokens
}

data class ToolUsage(val name: String, val calls: Int)

/**
 * Everything shown for one [StatsPeriod], computed from the stored messages
 * of non-trashed chats (current branch of each chat — see the footnote in
 * the UI). "Requests" are assistant rounds: every stored assistant message
 * is one model call, including tool rounds.
 */
data class PeriodStats(
    val promptTokens: Long = 0,
    val completionTokens: Long = 0,
    val cachedTokens: Long = 0,
    val requests: Int = 0,
    val replies: Int = 0,
    val userMessages: Int = 0,
    val assistantMessages: Int = 0,
    val toolMessages: Int = 0,
    val toolCalls: Int = 0,
    val activeChats: Int = 0,
    val errors: Int = 0,
    val cancelled: Int = 0,
    val attachments: Int = 0,
    val avgReplyMs: Long? = null,
    val medianReplyMs: Long? = null,
    val p90ReplyMs: Long? = null,
    val maxReplyMs: Long? = null,
    val totalReplyMs: Long = 0,
    val timedReplies: Int = 0,
    val buckets: List<StatsBucket> = emptyList(),
    /** True when the ALL chart was cut to the last [MAX_MONTH_BUCKETS] months. */
    val bucketsTruncated: Boolean = false,
    val models: List<ModelUsage> = emptyList(),
    val tools: List<ToolUsage> = emptyList(),
) {
    val totalTokens: Long get() = promptTokens + completionTokens
    val messages: Int get() = userMessages + assistantMessages + toolMessages
    val avgTokensPerRequest: Long? get() = if (requests > 0) totalTokens / requests else null

    /** Cached share of input tokens, 0..100, when both were reported. */
    val cachedSharePercent: Int?
        get() = if (promptTokens > 0 && cachedTokens > 0) {
            (cachedTokens * 100 / promptTokens).toInt().coerceIn(0, 100)
        } else {
            null
        }
}

data class StatsState(
    /** Fixed token totals, independent of the selected period. */
    val tokensToday: Long = 0,
    val tokensWeek: Long = 0,
    val tokensAll: Long = 0,
    val totalChats: Int = 0,
    val firstAt: Long? = null,
    val lastAt: Long? = null,
    val periods: Map<StatsPeriod, PeriodStats> = emptyMap(),
) {
    fun period(period: StatsPeriod): PeriodStats = periods[period] ?: PeriodStats()
    val isEmpty: Boolean get() = (periods[StatsPeriod.ALL]?.messages ?: 0) == 0
}

/**
 * Statistics tab state, assembled from the messages already stored for the
 * chats (tokens, model, tool calls, start/finish times) plus the active
 * provider's own usage report when it shares one. No new storage: the
 * per-chat histories are re-read whenever the chat list changes, and all
 * four periods are aggregated in one pass off the main thread.
 */
class DashboardViewModel(
    settings: SettingsRepository,
    private val chats: ChatRepository,
    private val providerUsage: ProviderUsageClient,
) : ViewModel() {
    private val _usage = MutableStateFlow<ProviderUsage?>(null)
    val usage: StateFlow<ProviderUsage?> = _usage.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<StatsState?> = chats.observeSummaries()
        .catch { emit(emptyList()) }
        // Reload histories only when a chat actually changed, not on every
        // summary re-emission (titles, pins, folder moves stay cheap).
        .distinctUntilChanged { old, new ->
            old.size == new.size && old.zip(new).all { (a, b) ->
                a.id == b.id && a.updatedAt == b.updatedAt && a.trashedAt == b.trashedAt
            }
        }
        .flatMapLatest { summaries ->
            flow { emit(compute(summaries.filter { it.trashedAt == null }.map { it.id })) }
                .catch { emit(StatsState()) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        // Balance/usage for the active provider: show the cache at once,
        // refetch only when it is missing or stale. Fail-soft by design.
        viewModelScope.launch {
            settings.settings
                .map { it.provider(it.activeSelection?.providerId) }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { provider ->
                    if (provider == null) {
                        _usage.value = null
                        return@collect
                    }
                    val cached = runCatching { providerUsage.cached(provider) }.getOrNull()
                    _usage.value = cached
                    if (cached == null || cached.isStale) {
                        _usage.value = runCatching { providerUsage.fetch(provider) }.getOrNull() ?: cached
                    }
                }
        }
    }

    private suspend fun compute(chatIds: List<String>): StatsState {
        val messages = chatIds.flatMap { id ->
            runCatching { chats.history(id) }.getOrDefault(emptyList())
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val starts = mapOf(
            StatsPeriod.DAY to today.atStartOfDay(zone).toInstant().toEpochMilli(),
            StatsPeriod.WEEK to today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli(),
            StatsPeriod.MONTH to today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli(),
            StatsPeriod.ALL to Long.MIN_VALUE,
        )
        val periods = StatsPeriod.entries.associateWith { period ->
            aggregate(messages.filter { it.createdAt >= starts.getValue(period) }, period, today, zone)
        }
        val stamps = messages.map { it.createdAt }
        return StatsState(
            tokensToday = periods.getValue(StatsPeriod.DAY).totalTokens,
            tokensWeek = periods.getValue(StatsPeriod.WEEK).totalTokens,
            tokensAll = periods.getValue(StatsPeriod.ALL).totalTokens,
            totalChats = chatIds.size,
            firstAt = stamps.minOrNull(),
            lastAt = stamps.maxOrNull(),
            periods = periods,
        )
    }

    private fun aggregate(
        messages: List<MessageEntity>,
        period: StatsPeriod,
        today: LocalDate,
        zone: ZoneId,
    ): PeriodStats {
        val assistant = messages.filter { it.role == MessageRole.ASSISTANT }
        val durations = assistant.mapNotNull { replyDurationMs(it) }.sorted()
        val toolCounts = mutableMapOf<String, Int>()
        var toolCalls = 0
        for (message in assistant) {
            for (call in TurnAssembler.decodeToolCalls(message.toolCallsJson)) {
                toolCounts.merge(call.name, 1, Int::plus)
                toolCalls++
            }
        }
        val (buckets, truncated) = buckets(messages, period, today, zone)
        return PeriodStats(
            promptTokens = messages.sumOf { (it.promptTokens ?: 0).toLong() },
            completionTokens = messages.sumOf { (it.completionTokens ?: 0).toLong() },
            cachedTokens = messages.sumOf { (it.cachedTokens ?: 0).toLong() },
            requests = assistant.size,
            replies = assistant.count { it.content.isNotBlank() },
            userMessages = messages.count { it.role == MessageRole.USER },
            assistantMessages = assistant.size,
            toolMessages = messages.count { it.role == MessageRole.TOOL },
            toolCalls = toolCalls,
            activeChats = messages.mapTo(HashSet()) { it.chatId }.size,
            errors = messages.count { it.status == MessageStatus.ERROR },
            cancelled = messages.count { it.status == MessageStatus.CANCELLED },
            attachments = messages
                .filter { it.role == MessageRole.USER }
                .sumOf { Attachment.decode(it.attachmentsJson).size },
            avgReplyMs = durations.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            medianReplyMs = durations.percentile(50),
            p90ReplyMs = durations.percentile(90),
            maxReplyMs = durations.lastOrNull(),
            totalReplyMs = durations.sum(),
            timedReplies = durations.size,
            buckets = buckets,
            bucketsTruncated = truncated,
            models = assistant.groupBy { it.modelId?.takeIf { id -> id.isNotBlank() } }
                .map { (modelId, rows) ->
                    val times = rows.mapNotNull { replyDurationMs(it) }
                    ModelUsage(
                        modelId = modelId,
                        requests = rows.size,
                        promptTokens = rows.sumOf { (it.promptTokens ?: 0).toLong() },
                        completionTokens = rows.sumOf { (it.completionTokens ?: 0).toLong() },
                        cachedTokens = rows.sumOf { (it.cachedTokens ?: 0).toLong() },
                        avgReplyMs = times.takeIf { it.isNotEmpty() }?.average()?.toLong(),
                    )
                }
                .sortedWith(compareByDescending<ModelUsage> { it.totalTokens }.thenByDescending { it.requests }),
            tools = toolCounts.entries
                .map { (name, calls) -> ToolUsage(name, calls) }
                .sortedWith(compareByDescending<ToolUsage> { it.calls }.thenBy { it.name }),
        )
    }

    /** Chart buckets: hours for today, days for week/month, months for all time. */
    private fun buckets(
        messages: List<MessageEntity>,
        period: StatsPeriod,
        today: LocalDate,
        zone: ZoneId,
    ): Pair<List<StatsBucket>, Boolean> {
        val starts: List<Long>
        var truncated = false
        when (period) {
            StatsPeriod.DAY -> starts = (0..23).map { hour ->
                today.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            }
            StatsPeriod.WEEK -> starts = (6 downTo 0).map { back ->
                today.minusDays(back.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
            }
            StatsPeriod.MONTH -> starts = (29 downTo 0).map { back ->
                today.minusDays(back.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
            }
            StatsPeriod.ALL -> {
                val first = messages.minOfOrNull { it.createdAt }
                if (first == null) return emptyList<StatsBucket>() to false
                var month = YearMonth.from(Instant.ofEpochMilli(first).atZone(zone))
                val last = YearMonth.from(today)
                val months = mutableListOf<YearMonth>()
                while (!month.isAfter(last)) {
                    months += month
                    month = month.plusMonths(1)
                }
                truncated = months.size > MAX_MONTH_BUCKETS
                starts = months.takeLast(MAX_MONTH_BUCKETS).map {
                    it.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                }
            }
        }
        val prompt = LongArray(starts.size)
        val completion = LongArray(starts.size)
        val requests = IntArray(starts.size)
        for (message in messages) {
            val index = starts.binarySearch(message.createdAt).let { if (it >= 0) it else -it - 2 }
            if (index !in starts.indices) continue
            prompt[index] += (message.promptTokens ?: 0).toLong()
            completion[index] += (message.completionTokens ?: 0).toLong()
            if (message.role == MessageRole.ASSISTANT) requests[index]++
        }
        return starts.indices.map { StatsBucket(starts[it], prompt[it], completion[it], requests[it]) } to truncated
    }

    /** Stored round duration; only finished assistant messages carry both stamps. */
    private fun replyDurationMs(message: MessageEntity): Long? {
        val finished = message.finishedAt ?: return null
        if (message.status != MessageStatus.COMPLETE && message.status != MessageStatus.CANCELLED) return null
        return (finished - message.createdAt).takeIf { it > 0 }
    }

    private fun List<Long>.percentile(percent: Int): Long? {
        if (isEmpty()) return null
        val index = ((size - 1) * percent / 100.0).toInt().coerceIn(0, size - 1)
        return this[index]
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_MONTH_BUCKETS = 24
    }
}

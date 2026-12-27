package dev.omma.md3agent.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.conversation.ChatActivity
import dev.omma.md3agent.conversation.ConversationRunner
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.db.ChatSummary
import dev.omma.md3agent.data.db.MemoryEntity
import dev.omma.md3agent.data.db.MemoryTier
import dev.omma.md3agent.data.db.ReminderEntity
import dev.omma.md3agent.data.db.TokenStats
import dev.omma.md3agent.data.memory.MemoryStore
import dev.omma.md3agent.data.reminders.ReminderRepository
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.data.scheduled.ScheduledTaskRepository
import dev.omma.md3agent.data.settings.AppSettings
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.updates.UpdateChecker
import dev.omma.md3agent.feature.settings.UpdateCheck
import dev.omma.md3agent.llm.ProviderUsage
import dev.omma.md3agent.llm.ProviderUsageClient
import dev.omma.md3agent.plugins.InstalledPlugin
import dev.omma.md3agent.plugins.PluginManager
import dev.omma.md3agent.tools.ToolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class DashboardState(
    val agentName: String = "",
    val modelId: String? = null,
    val providerName: String? = null,
    val working: Int = 0,
    val needsInput: Int = 0,
    val chats: Int = 0,
    val tokens: TokenStats = TokenStats(0, 0, 0, 0, 0),
    val recentChats: List<ChatSummary> = emptyList(),
    val scheduled: List<ScheduledTask> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val memories: Int = 0,
    val instantMemories: Int = 0,
    val plugins: List<InstalledPlugin> = emptyList(),
    val toolsEnabled: Int = 0,
    val toolsTotal: Int = 0,
)

/**
 * One read-only snapshot for the dashboard tab, assembled from the same
 * flows the rest of the app already observes — no new storage. The only
 * writes it can trigger are the fail-soft provider-usage refresh (cached
 * first, refetched only when stale) and an explicit update check.
 */
class DashboardViewModel(
    settings: SettingsRepository,
    chats: ChatRepository,
    scheduled: ScheduledTaskRepository,
    reminders: ReminderRepository,
    memories: MemoryStore,
    plugins: PluginManager,
    conversations: ConversationRunner,
    private val tools: ToolRegistry,
    private val providerUsage: ProviderUsageClient,
    private val updates: UpdateChecker,
) : ViewModel() {
    private val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val _usage = MutableStateFlow<ProviderUsage?>(null)
    val usage: StateFlow<ProviderUsage?> = _usage.asStateFlow()

    private val _updateCheck = MutableStateFlow<UpdateCheck>(UpdateCheck.Idle)
    val updateCheck: StateFlow<UpdateCheck> = _updateCheck.asStateFlow()

    val state: StateFlow<DashboardState?> = combine(
        combine(
            settings.settings,
            chats.observeSummaries().catch { emit(emptyList()) },
            chats.observeTokenStats(startOfToday).catch { emit(TokenStats(0, 0, 0, 0, 0)) },
            conversations.activity.catch { emit(emptyMap()) },
        ) { appSettings, summaries, tokens, activity -> Left(appSettings, summaries, tokens, activity) },
        combine(
            scheduled.tasks,
            reminders.observeAll().catch { emit(emptyList()) },
            memories.all.catch { emit(emptyList()) },
            plugins.plugins,
        ) { tasks, reminderList, memoryList, pluginList -> Right(tasks, reminderList, memoryList, pluginList) },
    ) { left, right ->
        val visible = left.summaries.filter { it.trashedAt == null }
        val allTools = runCatching { tools.all }.getOrDefault(emptyList())
        DashboardState(
            agentName = left.settings.agents.active.name,
            modelId = left.settings.activeSelection?.modelId,
            providerName = left.settings.provider(left.settings.activeSelection?.providerId)?.name,
            working = left.activity.values.count { it == ChatActivity.WORKING },
            needsInput = left.activity.values.count { it == ChatActivity.NEEDS_INPUT },
            chats = visible.size,
            tokens = left.tokens,
            recentChats = visible.filter { it.archivedAt == null }.take(RECENT_CHATS),
            scheduled = right.tasks.sortedWith(
                compareBy<ScheduledTask> { !it.enabled }
                    .thenBy { it.nextRunAt ?: Long.MAX_VALUE }
                    .thenBy { it.title.lowercase() },
            ),
            reminders = right.reminders.sortedBy { it.triggerAt },
            memories = right.memories.size,
            instantMemories = right.memories.count { it.tier == MemoryTier.INSTANT },
            plugins = right.plugins,
            toolsEnabled = allTools.count { tools.permission(it, left.settings.tools) != ToolPermission.OFF },
            toolsTotal = allTools.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private data class Left(
        val settings: AppSettings,
        val summaries: List<ChatSummary>,
        val tokens: TokenStats,
        val activity: Map<String, ChatActivity>,
    )

    private data class Right(
        val tasks: List<ScheduledTask>,
        val reminders: List<ReminderEntity>,
        val memories: List<MemoryEntity>,
        val plugins: List<InstalledPlugin>,
    )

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

    fun checkForUpdates() {
        if (_updateCheck.value == UpdateCheck.Running) return
        _updateCheck.value = UpdateCheck.Running
        viewModelScope.launch { _updateCheck.value = UpdateCheck.Done(updates.check()) }
    }

    private companion object {
        const val RECENT_CHATS = 3
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

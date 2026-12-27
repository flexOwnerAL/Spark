package dev.omma.md3agent.data.backup

import dev.omma.md3agent.data.db.ChatEntity
import dev.omma.md3agent.data.db.FolderEntity
import dev.omma.md3agent.data.db.MemoryEntity
import dev.omma.md3agent.data.db.MemoryTier
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.db.ProjectEntity
import dev.omma.md3agent.data.db.ProjectFileEntity
import dev.omma.md3agent.data.db.ReminderEntity
import dev.omma.md3agent.data.db.TitleSource
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.data.settings.AgentSettings
import dev.omma.md3agent.data.settings.AppSettings
import dev.omma.md3agent.data.settings.AssistantSettings
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.HeaderEntry
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.IpRotationSettings
import dev.omma.md3agent.data.settings.JailbreakSettings
import dev.omma.md3agent.data.settings.ModeSettings
import dev.omma.md3agent.data.settings.NetworkSettings
import dev.omma.md3agent.data.settings.NotificationSettings
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.data.settings.RememberedModel
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.data.settings.VoiceSettings
import dev.omma.md3agent.plugins.PluginManifest
import kotlinx.serialization.Serializable

/**
 * One-file full backup (`.sparkbackup`, plain JSON): chats with messages
 * and attachment files, folders, projects, memories, reminders, scheduled
 * tasks, plugins, themes, presets and every settings section.
 *
 * API keys and other secrets are NEVER written: provider/voice/search/
 * fetch/MCP/embedding keys, OAuth tokens and auth headers are blanked by
 * [BackupSecrets.sanitize] before encoding, and the IP-rotation change URL
 * (which can carry a token) is dropped. On import, secrets already on the
 * device are merged back by id, so restoring over an existing install
 * keeps its keys working.
 */
@Serializable
data class BackupData(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long = 0L,
    val settings: BackupSettings = BackupSettings(),
    val folders: List<BackupFolder> = emptyList(),
    val projects: List<BackupProject> = emptyList(),
    val projectFiles: List<BackupProjectFile> = emptyList(),
    val chats: List<BackupChat> = emptyList(),
    val messages: List<BackupMessage> = emptyList(),
    val attachments: List<BackupAttachment> = emptyList(),
    val memories: List<BackupMemory> = emptyList(),
    val reminders: List<BackupReminder> = emptyList(),
    val scheduledTasks: List<ScheduledTask> = emptyList(),
    val plugins: List<BackupPlugin> = emptyList(),
    val builtInPluginStates: Map<String, Boolean> = emptyMap(),
) {
    fun summary(): String =
        "чатов: ${chats.size}, сообщений: ${messages.size}, проектов: ${projects.size}, " +
            "плагинов: ${plugins.size}, задач по расписанию: ${scheduledTasks.size}"

    companion object {
        const val FORMAT = "spark-backup"
        const val VERSION = 1
        const val FILE_EXTENSION = ".sparkbackup"
    }
}

@Serializable
data class BackupSettings(
    val providers: List<ProviderProfile> = emptyList(),
    val activeProviderId: String? = null,
    val activeModelId: String? = null,
    val activeReasoningEffort: String? = null,
    val rememberedModels: Map<String, RememberedModel> = emptyMap(),
    val agents: AgentSettings = AgentSettings(),
    val network: NetworkSettings = NetworkSettings(),
    val tools: ToolSettings = ToolSettings(),
    val chat: ChatSettings = ChatSettings(),
    val voice: VoiceSettings = VoiceSettings(),
    val ui: InterfaceSettings = InterfaceSettings(),
    val notifications: NotificationSettings = NotificationSettings(),
    val assistant: AssistantSettings = AssistantSettings(),
    val mode: ModeSettings = ModeSettings(),
    val jailbreaks: JailbreakSettings = JailbreakSettings(),
    val ipRotation: IpRotationSettings = IpRotationSettings(),
)

@Serializable
data class BackupFolder(
    val id: String,
    val name: String,
    val createdAt: Long,
    val iconKey: String? = null,
    val colorKey: String? = null,
) {
    fun toEntity() = FolderEntity(id, name, createdAt, iconKey, colorKey)

    companion object {
        fun of(entity: FolderEntity) = BackupFolder(entity.id, entity.name, entity.createdAt, entity.iconKey, entity.colorKey)
    }
}

@Serializable
data class BackupProject(
    val id: String,
    val name: String,
    val instructions: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val iconKey: String? = null,
    val colorKey: String? = null,
) {
    fun toEntity() = ProjectEntity(id, name, instructions, createdAt, updatedAt, iconKey, colorKey)

    companion object {
        fun of(entity: ProjectEntity) =
            BackupProject(entity.id, entity.name, entity.instructions, entity.createdAt, entity.updatedAt, entity.iconKey, entity.colorKey)
    }
}

@Serializable
data class BackupProjectFile(
    val id: String,
    val projectId: String,
    val name: String,
    val content: String,
    val createdAt: Long,
) {
    fun toEntity() = ProjectFileEntity(id, projectId, name, content, createdAt)

    companion object {
        fun of(entity: ProjectFileEntity) =
            BackupProjectFile(entity.id, entity.projectId, entity.name, entity.content, entity.createdAt)
    }
}

@Serializable
data class BackupChat(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val providerId: String? = null,
    val modelId: String? = null,
    val reasoningEffort: String? = null,
    val folderId: String? = null,
    val iconKey: String? = null,
    val colorKey: String? = null,
    val shapeKey: String? = null,
    val titleSource: String = TitleSource.FIRST_MESSAGE.name,
    val archivedAt: Long? = null,
    val trashedAt: Long? = null,
    val agentId: String? = null,
    val leafId: String? = null,
    val projectId: String? = null,
    val pinnedAt: Long? = null,
) {
    fun toEntity() = ChatEntity(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        providerId = providerId,
        modelId = modelId,
        reasoningEffort = reasoningEffort,
        folderId = folderId,
        iconKey = iconKey,
        colorKey = colorKey,
        shapeKey = shapeKey,
        titleSource = runCatching { TitleSource.valueOf(titleSource) }.getOrDefault(TitleSource.FIRST_MESSAGE),
        archivedAt = archivedAt,
        trashedAt = trashedAt,
        agentId = agentId,
        leafId = leafId,
        projectId = projectId,
        pinnedAt = pinnedAt,
    )

    companion object {
        fun of(entity: ChatEntity) = BackupChat(
            id = entity.id,
            title = entity.title,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            providerId = entity.providerId,
            modelId = entity.modelId,
            reasoningEffort = entity.reasoningEffort,
            folderId = entity.folderId,
            iconKey = entity.iconKey,
            colorKey = entity.colorKey,
            shapeKey = entity.shapeKey,
            titleSource = entity.titleSource.name,
            archivedAt = entity.archivedAt,
            trashedAt = entity.trashedAt,
            agentId = entity.agentId,
            leafId = entity.leafId,
            projectId = entity.projectId,
            pinnedAt = entity.pinnedAt,
        )
    }
}

@Serializable
data class BackupMessage(
    val id: String,
    val chatId: String,
    val role: String,
    val content: String,
    val reasoning: String? = null,
    val status: String = MessageStatus.COMPLETE.name,
    val errorText: String? = null,
    val createdAt: Long,
    val modelId: String? = null,
    val toolCallsJson: String? = null,
    val toolCallId: String? = null,
    val attachmentsJson: String? = null,
    val finishedAt: Long? = null,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val cachedTokens: Int? = null,
    val contextNote: String? = null,
    val reasoningTraceJson: String? = null,
    val parentId: String? = null,
) {
    fun toEntity() = MessageEntity(
        id = id,
        chatId = chatId,
        role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
        content = content,
        reasoning = reasoning,
        // A reply that was streaming when the backup was made will never
        // finish on the restoring device.
        status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.COMPLETE)
            .let { if (it == MessageStatus.STREAMING) MessageStatus.CANCELLED else it },
        errorText = errorText,
        createdAt = createdAt,
        modelId = modelId,
        toolCallsJson = toolCallsJson,
        toolCallId = toolCallId,
        attachmentsJson = attachmentsJson,
        finishedAt = finishedAt,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        cachedTokens = cachedTokens,
        contextNote = contextNote,
        reasoningTraceJson = reasoningTraceJson,
        parentId = parentId,
    )

    companion object {
        fun of(entity: MessageEntity) = BackupMessage(
            id = entity.id,
            chatId = entity.chatId,
            role = entity.role.name,
            content = entity.content,
            reasoning = entity.reasoning,
            status = entity.status.name,
            errorText = entity.errorText,
            createdAt = entity.createdAt,
            modelId = entity.modelId,
            toolCallsJson = entity.toolCallsJson,
            toolCallId = entity.toolCallId,
            attachmentsJson = entity.attachmentsJson,
            finishedAt = entity.finishedAt,
            promptTokens = entity.promptTokens,
            completionTokens = entity.completionTokens,
            cachedTokens = entity.cachedTokens,
            contextNote = entity.contextNote,
            reasoningTraceJson = entity.reasoningTraceJson,
            parentId = entity.parentId,
        )
    }
}

/** Attachment file bytes, base64. [id] is the on-disk attachment file name. */
@Serializable
data class BackupAttachment(
    val id: String,
    val base64: String,
)

@Serializable
data class BackupMemory(
    val id: String,
    val tier: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long,
    val embedding: String? = null,
    val embeddingModel: String? = null,
) {
    fun toEntity() = MemoryEntity(
        id = id,
        tier = runCatching { MemoryTier.valueOf(tier) }.getOrDefault(MemoryTier.LONG_TERM),
        title = title,
        content = content,
        createdAt = createdAt,
        updatedAt = updatedAt,
        embedding = embedding,
        embeddingModel = embeddingModel,
    )

    companion object {
        fun of(entity: MemoryEntity) = BackupMemory(
            entity.id, entity.tier.name, entity.title, entity.content,
            entity.createdAt, entity.updatedAt, entity.embedding, entity.embeddingModel,
        )
    }
}

@Serializable
data class BackupReminder(
    val id: String,
    val text: String,
    val triggerAt: Long,
    val chatId: String? = null,
    val createdAt: Long,
) {
    fun toEntity() = ReminderEntity(id, text, triggerAt, chatId, createdAt)

    companion object {
        fun of(entity: ReminderEntity) =
            BackupReminder(entity.id, entity.text, entity.triggerAt, entity.chatId, entity.createdAt)
    }
}

@Serializable
data class BackupPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean = true,
    val source: String = "backup",
)

/** Blanking and restoring secrets around a backup. Pure; unit-tested. */
object BackupSecrets {
    private val AUTH_HEADER_NAMES = setOf(
        "authorization", "x-api-key", "api-key", "x-goog-api-key", "xi-api-key",
        "cookie", "x-auth-token", "proxy-authorization",
    )

    fun isAuthHeader(name: String): Boolean = name.trim().lowercase() in AUTH_HEADER_NAMES

    private fun List<HeaderEntry>.withoutAuth(): List<HeaderEntry> = filterNot { isAuthHeader(it.name) }

    /** Settings as they may be written to a backup file: no keys, no tokens. */
    fun sanitize(settings: AppSettings): BackupSettings = BackupSettings(
        providers = settings.providers.map { provider ->
            provider.copy(apiKey = "", apiKeys = emptyList(), extraHeaders = provider.extraHeaders.withoutAuth(), chatGptAuth = null)
        },
        activeProviderId = settings.activeSelection?.providerId,
        activeModelId = settings.activeSelection?.modelId,
        activeReasoningEffort = settings.activeSelection?.reasoningEffort?.wireName,
        rememberedModels = settings.rememberedModels,
        agents = settings.agents,
        network = settings.network,
        tools = sanitizeTools(settings.tools),
        chat = settings.chat,
        voice = settings.voice.copy(
            providers = settings.voice.providers.map { provider ->
                provider.copy(apiKey = "", extraHeaders = provider.extraHeaders.withoutAuth())
            },
        ),
        ui = settings.ui,
        notifications = settings.notifications,
        assistant = settings.assistant,
        mode = settings.mode,
        jailbreaks = settings.jailbreaks,
        // The change URL can embed a token; the rest of the section is safe.
        ipRotation = settings.ipRotation.copy(changeUrl = "", currentIp = "", lastError = ""),
    )

    private fun sanitizeTools(tools: ToolSettings): ToolSettings = tools.copy(
        search = tools.search.copy(
            apiKey = "",
            custom = tools.search.custom.copy(apiKey = "", headers = tools.search.custom.headers.withoutAuth()),
        ),
        fetch = tools.fetch.copy(jinaApiKey = "", customApiKey = ""),
        mcpServers = tools.mcpServers.map { server ->
            server.copy(apiKey = "", headers = server.headers.withoutAuth()).withoutTokenValues()
                .let { cleaned ->
                    cleaned.copy(oauth = cleaned.oauth?.copy(clientSecret = null))
                }
        },
        memory = tools.memory.copy(embeddingApiKey = ""),
        integrations = tools.integrations.withoutSecrets(),
    )

    /** Plugin manifests can carry auth headers; they do not go into backups. */
    fun sanitizePlugin(manifest: PluginManifest): PluginManifest = manifest.copy(
        tools = manifest.tools.map { tool ->
            tool.copy(headers = tool.headers.filterKeys { !isAuthHeader(it) })
        },
    )

    /**
     * Puts the device's existing secrets back into imported settings,
     * matched by provider/server id (then by base URL for providers), so
     * restoring a keyless backup over a working install keeps it working.
     * Secrets present in the backup file itself are ignored on purpose:
     * backups are defined to carry none.
     */
    fun restoreSecrets(imported: BackupSettings, current: AppSettings): BackupSettings {
        val currentProviders = current.providers.associateBy { it.id }
        val currentByUrl = current.providers.associateBy { it.baseUrl.trim().lowercase() }
        val currentVoice = current.voice.providers.associateBy { it.id }
        val currentMcp = current.tools.mcpServers.associateBy { it.id }
        return imported.copy(
            providers = imported.providers.map { provider ->
                val existing = currentProviders[provider.id]
                    ?: currentByUrl[provider.baseUrl.trim().lowercase()]
                if (existing == null) {
                    provider.copy(apiKey = "", apiKeys = emptyList(), extraHeaders = provider.extraHeaders.withoutAuth(), chatGptAuth = null)
                } else {
                    provider.copy(
                        apiKey = existing.apiKey,
                        apiKeys = existing.apiKeys,
                        chatGptAuth = existing.chatGptAuth,
                        extraHeaders = provider.extraHeaders.withoutAuth() +
                            existing.extraHeaders.filter { isAuthHeader(it.name) },
                    )
                }
            },
            voice = imported.voice.copy(
                providers = imported.voice.providers.map { provider ->
                    val existing = currentVoice[provider.id]
                    provider.copy(
                        apiKey = existing?.apiKey.orEmpty(),
                        extraHeaders = provider.extraHeaders.withoutAuth() +
                            existing?.extraHeaders.orEmpty().filter { isAuthHeader(it.name) },
                    )
                },
            ),
            tools = imported.tools.copy(
                search = imported.tools.search.copy(
                    apiKey = current.tools.search.apiKey,
                    custom = imported.tools.search.custom.copy(
                        apiKey = current.tools.search.custom.apiKey,
                        headers = imported.tools.search.custom.headers.withoutAuth() +
                            current.tools.search.custom.headers.filter { isAuthHeader(it.name) },
                    ),
                ),
                fetch = imported.tools.fetch.copy(
                    jinaApiKey = current.tools.fetch.jinaApiKey,
                    customApiKey = current.tools.fetch.customApiKey,
                ),
                mcpServers = imported.tools.mcpServers.map { server ->
                    val existing = currentMcp[server.id]
                    server.copy(
                        apiKey = existing?.apiKey.orEmpty(),
                        headers = server.headers.withoutAuth() +
                            existing?.headers.orEmpty().filter { isAuthHeader(it.name) },
                        oauth = existing?.oauth,
                    )
                },
                memory = imported.tools.memory.copy(embeddingApiKey = current.tools.memory.embeddingApiKey),
                integrations = current.tools.integrations,
            ),
            ipRotation = imported.ipRotation.copy(
                changeUrl = current.ipRotation.changeUrl,
                currentIp = current.ipRotation.currentIp,
            ),
        )
    }
}

package dev.omma.md3agent.data.backup

import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.db.ChatDao
import dev.omma.md3agent.data.db.FolderDao
import dev.omma.md3agent.data.db.MemoryDao
import dev.omma.md3agent.data.db.MessageDao
import dev.omma.md3agent.data.db.ProjectDao
import dev.omma.md3agent.data.db.ReminderDao
import dev.omma.md3agent.data.reminders.ReminderRepository
import dev.omma.md3agent.data.scheduled.ScheduledTaskRepository
import dev.omma.md3agent.data.settings.ModelSelection
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.models.ReasoningEffort
import dev.omma.md3agent.plugins.PluginManager
import dev.omma.md3agent.plugins.PluginManifests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64

class BackupException(message: String) : IllegalArgumentException(message)

data class BackupImportReport(
    val chats: Int,
    val messages: Int,
    val projects: Int,
    val plugins: Int,
    val scheduledTasks: Int,
    val skippedAttachments: Int,
) {
    fun describe(): String =
        "Импортировано: чатов $chats, сообщений $messages, проектов $projects, " +
            "плагинов $plugins, задач $scheduledTasks" +
            if (skippedAttachments > 0) "; вложений пропущено: $skippedAttachments" else ""
}

/**
 * Full one-file backup: export gathers chats/messages/attachments,
 * folders, projects, memories, reminders, scheduled tasks, plugins and
 * all settings (secrets blanked, see [BackupSecrets]); import merges the
 * file back in by id — existing rows with the same id are overwritten,
 * unrelated local data is kept, and the device's API keys are preserved.
 */
class BackupManager(
    private val settings: SettingsRepository,
    private val chatDao: ChatDao,
    private val messageDao: MessageDao,
    private val folderDao: FolderDao,
    private val projectDao: ProjectDao,
    private val memoryDao: MemoryDao,
    private val reminderDao: ReminderDao,
    private val reminders: ReminderRepository,
    private val attachments: AttachmentStore,
    private val plugins: PluginManager,
    private val scheduled: ScheduledTaskRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun export(): ByteArray = withContext(Dispatchers.IO) {
        val messages = messageDao.listAll()
        val attachmentIds = messages
            .flatMap { Attachment.decode(it.attachmentsJson) }
            .map { it.id }
            .distinct()
        val files = attachmentIds.mapNotNull { id ->
            val file = File(attachments.directory, id)
            if (!file.isFile) return@mapNotNull null
            BackupAttachment(id, Base64.getEncoder().encodeToString(file.readBytes()))
        }
        val (userPlugins, builtInStates) = plugins.exportForBackup()
        val data = BackupData(
            exportedAt = clock(),
            settings = BackupSecrets.sanitize(settings.current()),
            folders = folderDao.listAll().map(BackupFolder::of),
            projects = projectDao.listAll().map(BackupProject::of),
            projectFiles = projectDao.listAllFiles().map(BackupProjectFile::of),
            chats = chatDao.listAll().map(BackupChat::of),
            messages = messages.map(BackupMessage::of),
            attachments = files,
            memories = memoryDao.listAll().map(BackupMemory::of),
            reminders = reminderDao.listAll().map(BackupReminder::of),
            scheduledTasks = scheduled.tasks.value,
            plugins = userPlugins.map { plugin ->
                BackupPlugin(
                    manifest = BackupSecrets.sanitizePlugin(plugin.manifest),
                    enabled = plugin.enabled,
                    source = plugin.source,
                )
            },
            builtInPluginStates = builtInStates,
        )
        json.encodeToString(BackupData.serializer(), data).encodeToByteArray()
    }

    /** Parses and validates a backup file without applying it (for the confirm dialog). */
    fun parse(bytes: ByteArray): BackupData {
        if (bytes.size > MAX_BACKUP_BYTES) {
            throw BackupException("Файл бэкапа слишком большой (${bytes.size / 1024 / 1024} МБ)")
        }
        val data = try {
            json.decodeFromString(BackupData.serializer(), bytes.decodeToString())
        } catch (e: SerializationException) {
            throw BackupException("Это не файл бэкапа Spark (.sparkbackup): ${e.message?.take(160)}")
        } catch (e: IllegalArgumentException) {
            throw BackupException("Это не файл бэкапа Spark (.sparkbackup)")
        }
        if (data.format != BackupData.FORMAT) {
            throw BackupException("Это не файл бэкапа Spark (.sparkbackup)")
        }
        if (data.version > BackupData.VERSION) {
            throw BackupException(
                "Бэкап сделан более новой версией Spark (формат ${data.version}), обнови приложение",
            )
        }
        return data
    }

    suspend fun import(data: BackupData): BackupImportReport = withContext(Dispatchers.IO) {
        // Attachments first: messages reference them by file name.
        var skipped = 0
        val directory = attachments.directory
        data.attachments.forEach { attachment ->
            val safeName = File(attachment.id).name
            if (safeName != attachment.id || safeName.isBlank()) {
                skipped++
                return@forEach
            }
            val bytes = runCatching { Base64.getDecoder().decode(attachment.base64) }.getOrNull()
            if (bytes == null) {
                skipped++
                return@forEach
            }
            File(directory, safeName).writeBytes(bytes)
        }

        folderDao.upsertAll(data.folders.map { it.toEntity() })
        projectDao.upsertAll(data.projects.map { it.toEntity() })
        val projectIds = data.projects.mapTo(HashSet()) { it.id }
        projectDao.upsertAllFiles(
            data.projectFiles.filter { it.projectId in projectIds }.map { it.toEntity() },
        )
        val folderIds = data.folders.mapTo(HashSet()) { it.id } +
            folderDao.listAll().map { it.id }
        val knownProjectIds = projectIds + projectDao.listAll().map { it.id }
        chatDao.upsertAll(
            data.chats.map { chat ->
                chat.copy(
                    folderId = chat.folderId?.takeIf { it in folderIds },
                    projectId = chat.projectId?.takeIf { it in knownProjectIds },
                ).toEntity()
            },
        )
        val chatIds = data.chats.mapTo(HashSet()) { it.id }
        val messages = data.messages.filter { it.chatId in chatIds }
        // Chunked: a huge history in one upsert can exceed SQLite limits.
        messages.chunked(IMPORT_CHUNK).forEach { chunk ->
            messageDao.upsertAll(chunk.map { it.toEntity() })
        }
        memoryDao.upsertAll(data.memories.map { it.toEntity() })
        // Only future reminders come back; overdue ones would fire in a
        // burst on restore and are stale by definition.
        reminderDao.upsertAll(
            data.reminders.filter { it.triggerAt > clock() }.map { it.toEntity() },
        )
        reminders.restore()

        scheduled.replaceAll(data.scheduledTasks)

        var importedPlugins = 0
        data.plugins.forEach { plugin ->
            val installed = runCatching {
                plugins.install(
                    PluginManifests.encode(plugin.manifest).encodeToByteArray(),
                    source = "backup",
                )
            }.getOrNull() ?: return@forEach
            plugins.setEnabled(installed.manifest.id, plugin.enabled)
            importedPlugins++
        }
        data.builtInPluginStates.forEach { (id, enabled) ->
            runCatching { plugins.setEnabled(id, enabled) }
        }

        applySettings(data.settings)

        BackupImportReport(
            chats = data.chats.size,
            messages = messages.size,
            projects = data.projects.size,
            plugins = importedPlugins,
            scheduledTasks = data.scheduledTasks.size,
            skippedAttachments = skipped,
        )
    }

    private suspend fun applySettings(imported: BackupSettings) {
        val restored = BackupSecrets.restoreSecrets(imported, settings.current())
        val selection = if (restored.activeProviderId != null && !restored.activeModelId.isNullOrBlank()) {
            ModelSelection(
                restored.activeProviderId,
                restored.activeModelId,
                restored.activeReasoningEffort?.let(ReasoningEffort::fromWire),
            )
        } else {
            null
        }
        settings.replaceProviders(restored.providers, selection, restored.rememberedModels)
        settings.updateAgents { restored.agents }
        settings.updateNetwork(restored.network)
        settings.updateTools { restored.tools }
        settings.updateChat { restored.chat }
        settings.updateInterface { restored.ui }
        settings.updateVoice { restored.voice }
        settings.updateNotifications { restored.notifications }
        settings.updateAssistant { restored.assistant }
        settings.updateMode { restored.mode }
        settings.updateJailbreaks { restored.jailbreaks }
        settings.updateIpRotation { restored.ipRotation }
    }

    private companion object {
        const val MAX_BACKUP_BYTES = 512 * 1024 * 1024
        const val IMPORT_CHUNK = 400
    }
}

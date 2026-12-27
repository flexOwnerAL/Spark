package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.db.ChatDao
import dev.omma.md3agent.data.db.ChatEntity
import dev.omma.md3agent.data.db.ChatSummary
import dev.omma.md3agent.data.db.FolderDao
import dev.omma.md3agent.data.db.FolderEntity
import dev.omma.md3agent.data.db.MessageDao
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageHit
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.db.ProjectDao
import dev.omma.md3agent.data.db.ProjectEntity
import dev.omma.md3agent.data.db.ProjectFileEntity
import dev.omma.md3agent.data.db.TokenStats
import dev.omma.md3agent.data.db.SubagentRow
import dev.omma.md3agent.data.db.TitleSource
import dev.omma.md3agent.data.settings.ModelSelection
import dev.omma.md3agent.data.usage.UsageRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import java.util.UUID

data class ChatBranch(val messages: List<MessageEntity>, val versions: Map<String, MessageVersions>)

/** Everything needed to undo one message/reply deletion exactly. */
data class DeletedMessages(
    val chatId: String,
    val rows: List<MessageEntity>,
    val childParents: Map<String, String?>,
    val previousLeafId: String?,
)

/** Undo snapshot for a deleted folder: the folder plus the chats that were in it. */
data class DeletedFolder(val folder: FolderEntity, val chatIds: List<String>)

/** Undo snapshot for a deleted project: project, its files and its chats. */
data class DeletedProject(val project: ProjectEntity, val files: List<ProjectFileEntity>, val chatIds: List<String>)

class ChatRepository(
    private val chatDao: ChatDao,
    private val messageDao: MessageDao,
    private val folderDao: FolderDao,
    private val projectDao: ProjectDao,
    private val attachments: AttachmentStore,
    private val drafts: ChatDrafts,
    private val forgetChanges: suspend (String) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeSummaries(): Flow<List<ChatSummary>> = chatDao.observeSummaries()

    /** Token/reply totals since [since] (start of today) plus all-time, for the dashboard. */
    fun observeTokenStats(since: Long): Flow<TokenStats> = messageDao.observeTokenStats(since)

    /** Per-reply token rows for the usage statistics screen. */
    fun observeUsage(): Flow<List<UsageRow>> = messageDao.observeUsage()

    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeProjects(): Flow<List<ProjectEntity>> = projectDao.observeAll()

    fun observeProjectFiles(projectId: String): Flow<List<ProjectFileEntity>> = projectDao.observeFiles(projectId)

    suspend fun project(projectId: String): ProjectEntity? = projectDao.get(projectId)

    suspend fun searchChatIds(query: String): Set<String> = chatDao.search(CaseBlindPattern.containing(query)).toSet()

    suspend fun searchMessages(query: String, limit: Int, offset: Int = 0): List<MessageHit> =
        chatDao.searchMessages(CaseBlindPattern.containing(query), limit, offset)

    suspend fun pin(chatIds: Collection<String>) = chatDao.setPinned(chatIds.toList(), clock())

    suspend fun unpin(chatIds: Collection<String>) = chatDao.setPinned(chatIds.toList(), null)

    val trashEvents: SharedFlow<Set<String>> get() = _trashEvents

    private val _trashEvents = MutableSharedFlow<Set<String>>(extraBufferCapacity = 1)

    fun observeChat(chatId: String): Flow<ChatEntity?> = chatDao.observe(chatId)

    fun observeBranch(chatId: String): Flow<ChatBranch> =
        combine(messageDao.observePath(chatId), messageDao.observeUserNodes(chatId)) { messages, userNodes ->
            ChatBranch(messages, MessageBranches.versions(userNodes))
        }

    suspend fun chat(chatId: String): ChatEntity? = chatDao.get(chatId)

    suspend fun history(chatId: String): List<MessageEntity> = messageDao.path(chatId)

    suspend fun createChat(title: String, selection: ModelSelection, agentId: String, projectId: String? = null, folderId: String? = null): ChatEntity {
        val now = clock()
        val pending = consumePendingDestination(now)
        val chat = ChatEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            providerId = selection.providerId,
            modelId = selection.modelId,
            reasoningEffort = selection.reasoningEffort?.wireName,
            agentId = agentId,
            folderId = folderId ?: pending?.folderId,
            projectId = projectId ?: pending?.projectId,
        )
        chatDao.insert(chat)
        return chat
    }

    suspend fun createSubagent(title: String, selection: ModelSelection, agentId: String, tint: ChatTint, parentChatId: String, parentCallId: String?, toolLimits: String? = null): ChatEntity {
        val now = clock()
        val chat = ChatEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            providerId = selection.providerId,
            modelId = selection.modelId,
            reasoningEffort = selection.reasoningEffort?.wireName,
            colorKey = tint.key,
            titleSource = TitleSource.USER,
            agentId = agentId,
            parentChatId = parentChatId,
            parentCallId = parentCallId,
            toolLimits = toolLimits,
        )
        chatDao.insert(chat)
        return chat
    }

    suspend fun subagentTints(chatId: String): List<ChatTint> = chatDao.subagentColors(chatId).mapNotNull(ChatTint::of)

    suspend fun setParentCall(chatId: String, callId: String?) = chatDao.setParentCall(chatId, callId)

    fun observeSubagents(chatId: String): Flow<List<SubagentRow>> = chatDao.observeSubagents(chatId)

    suspend fun appendUserMessage(chatId: String, text: String, attached: List<Attachment>, contextNote: String? = null): MessageEntity =
        append(
            newMessage(chatId, MessageRole.USER, text, MessageStatus.COMPLETE, modelId = null)
                .copy(attachmentsJson = Attachment.encode(attached), contextNote = contextNote),
        )

    suspend fun appendToolResult(chatId: String, toolCallId: String, content: String, status: MessageStatus, attached: List<Attachment>): MessageEntity =
        append(
            newMessage(chatId, MessageRole.TOOL, content, status, modelId = null)
                .copy(toolCallId = toolCallId, attachmentsJson = Attachment.encode(attached)),
        )

    suspend fun startAssistantMessage(chatId: String, modelId: String): MessageEntity =
        append(newMessage(chatId, MessageRole.ASSISTANT, content = "", MessageStatus.STREAMING, modelId))

    suspend fun editUserMessage(messageId: String, text: String, added: List<Attachment>): MessageEntity? {
        val original = messageDao.get(messageId) ?: return null
        val content = text.trim()
        val attached = Attachment.decode(original.attachmentsJson) + added
        if (added.isEmpty() && content == original.content) return null
        if (content.isEmpty() && attached.isEmpty()) return null
        val edited = original.copy(
            id = UUID.randomUUID().toString(),
            content = content,
            attachmentsJson = Attachment.encode(attached),
            createdAt = monotonicNow(),
        )
        messageDao.add(edited, clock())
        return edited
    }

    /**
     * Deletes one message, or every row of one reply when [messageIds] holds
     * them all. Children are re-linked to the deleted rows' parent; attachment
     * files are kept so [restoreMessages] (undo) brings the message back whole.
     * Returns the undo snapshot, or null when nothing matched.
     */
    suspend fun deleteMessages(chatId: String, messageIds: Collection<String>): DeletedMessages? {
        val nodes = messageDao.nodes(chatId)
        val leafId = messageDao.leafOf(chatId)
        val plan = MessageDeletion.plan(nodes, messageIds, leafId) ?: return null
        val rows = messageIds.mapNotNull { messageDao.get(it) }.sortedBy { it.createdAt }
        if (rows.isEmpty()) return null
        messageDao.deleteAndReparent(
            chatId = chatId,
            ids = rows.map { it.id },
            childIds = plan.childParents.keys.toList(),
            parentId = plan.parentId,
            leafWasDeleted = plan.leafWasDeleted,
            at = clock(),
        )
        return DeletedMessages(chatId, rows, plan.childParents, leafId)
    }

    suspend fun restoreMessages(deleted: DeletedMessages) {
        messageDao.restoreDeleted(deleted.chatId, deleted.rows, deleted.childParents, deleted.previousLeafId, clock())
    }

    suspend fun selectVersion(chatId: String, messageId: String) {
        chatDao.setLeaf(chatId, MessageBranches.newestLeaf(messageDao.nodes(chatId), messageId))
    }

    suspend fun fork(chatId: String, replyId: String, title: String): ChatEntity? {
        val source = chatDao.get(chatId) ?: return null
        val kept = MessageBranches.upToReply(messageDao.path(chatId), replyId) ?: return null
        val forkId = UUID.randomUUID().toString()
        val copies = MessageBranches.copyTo(forkId, kept)
        val now = clock()
        val fork = source.copy(
            id = forkId,
            title = title.trim(),
            createdAt = now,
            updatedAt = now,
            titleSource = TitleSource.USER,
            archivedAt = null,
            trashedAt = null,
            pinnedAt = null,
            leafId = copies.last().id,
        )
        messageDao.fork(fork, copies)
        return fork
    }

    suspend fun reopen(failed: MessageEntity, modelId: String): MessageEntity =
        failed.copy(
            status = MessageStatus.STREAMING,
            errorText = null,
            modelId = modelId,
            toolCallsJson = null,
            reasoningTraceJson = null,
            finishedAt = null,
            promptTokens = null,
            completionTokens = null,
            cachedTokens = null,
        ).also { save(it) }

    suspend fun save(message: MessageEntity) {
        messageDao.upsert(message)
        chatDao.touch(message.chatId, clock())
    }

    suspend fun truncateAfter(message: MessageEntity) {
        val dropped = messageDao.path(message.chatId).dropWhile { it.id != message.id }.drop(1)
        if (dropped.isEmpty()) return
        messageDao.cut(message.chatId, message.id, dropped.map { it.id }, clock())
        releaseUnused(dropped.flatMap { Attachment.decode(it.attachmentsJson) })
    }

    suspend fun rename(chatId: String, title: String) = chatDao.rename(chatId, title)

    suspend fun renameByUser(chatId: String, title: String) = chatDao.renameByUser(chatId, title.trim())

    suspend fun applyGeneratedLabel(chatId: String, title: String, look: ChatLook) =
        chatDao.applyGeneratedLabel(chatId, title.trim(), look.glyph.key, look.tint.key, look.shape.key)

    suspend fun setLook(chatId: String, look: ChatLook) = chatDao.setLook(chatId, look.glyph.key, look.tint.key, look.shape.key)

    suspend fun moveToFolder(chatIds: Collection<String>, folderId: String?) = chatDao.moveToFolder(chatIds.toList(), folderId)

    suspend fun createFolder(name: String, look: FolderLook): FolderEntity {
        val folder = FolderEntity(id = UUID.randomUUID().toString(), name = name.trim(), createdAt = clock(), iconKey = look.glyph?.key, colorKey = look.tint.key)
        folderDao.insert(folder)
        return folder
    }

    suspend fun updateFolder(folderId: String, name: String, look: FolderLook) =
        folderDao.update(folderId, name.trim(), look.glyph?.key, look.tint.key)

    /** Deletes the folder (its chats just leave it) and returns the undo snapshot, if it existed. */
    suspend fun deleteFolder(folderId: String): DeletedFolder? {
        val folder = folderDao.get(folderId) ?: return null
        val chatIds = chatDao.idsInFolder(folderId)
        folderDao.delete(folderId)
        return DeletedFolder(folder, chatIds)
    }

    suspend fun restoreFolder(deleted: DeletedFolder) {
        folderDao.insert(deleted.folder)
        if (deleted.chatIds.isNotEmpty()) chatDao.moveToFolder(deleted.chatIds, deleted.folder.id)
    }

    suspend fun moveToProject(chatIds: Collection<String>, projectId: String?) = chatDao.moveToProject(chatIds.toList(), projectId)

    suspend fun createProject(name: String, instructions: String, look: FolderLook): ProjectEntity {
        val now = clock()
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            instructions = instructions.trim(),
            createdAt = now,
            updatedAt = now,
            iconKey = look.glyph?.key,
            colorKey = look.tint.key,
        )
        projectDao.insert(project)
        return project
    }

    suspend fun updateProject(projectId: String, name: String, instructions: String, look: FolderLook) =
        projectDao.update(projectId, name.trim(), instructions.trim(), look.glyph?.key, look.tint.key, clock())

    /**
     * Chats of the project stay and just leave it (FK SET_NULL); its files are
     * dropped (CASCADE). Returns the undo snapshot, if the project existed.
     */
    suspend fun deleteProject(projectId: String): DeletedProject? {
        val project = projectDao.get(projectId) ?: return null
        val files = projectDao.files(projectId)
        val chatIds = chatDao.idsInProject(projectId)
        projectDao.delete(projectId)
        return DeletedProject(project, files, chatIds)
    }

    suspend fun restoreProject(deleted: DeletedProject) {
        projectDao.insert(deleted.project)
        deleted.files.forEach { projectDao.insertFile(it) }
        if (deleted.chatIds.isNotEmpty()) chatDao.moveToProject(deleted.chatIds, deleted.project.id)
    }

    suspend fun addProjectFile(projectId: String, name: String, content: String): ProjectFileEntity {
        val file = ProjectFileEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = name.trim().ifEmpty { "note" },
            content = content.take(MAX_PROJECT_FILE_CHARS),
            createdAt = clock(),
        )
        projectDao.insertFile(file)
        return file
    }

    suspend fun deleteProjectFile(fileId: String) = projectDao.deleteFile(fileId)

    /** Undo for [deleteProjectFile]: the same row goes back in. */
    suspend fun restoreProjectFile(file: ProjectFileEntity) = projectDao.insertFile(file)

    /**
     * The next chat created from the composer belongs to this project. The chat row
     * only appears on the first message, so the project screen leaves this note
     * behind instead of threading an id through the chat screen. It expires so a
     * forgotten note cannot adopt an unrelated chat later.
     */
    fun expectNewChatInProject(projectId: String?) = expectNewChatIn(projectId = projectId)

    /** The next chat belongs to this project and/or folder (null = general list). */
    fun expectNewChatIn(projectId: String? = null, folderId: String? = null) {
        pendingDestination =
            if (projectId == null && folderId == null) null
            else PendingDestination(projectId, folderId, clock())
    }

    private fun consumePendingDestination(now: Long): PendingDestination? {
        val pending = pendingDestination ?: return null
        pendingDestination = null
        return pending.takeIf { now - it.at <= PENDING_PROJECT_TTL_MS }
    }

    private data class PendingDestination(val projectId: String?, val folderId: String?, val at: Long)

    private var pendingDestination: PendingDestination? = null

    /**
     * Project instructions and files as one system-prompt block for a chat, or null
     * when the chat is not in a project (or the project has nothing to add). The
     * total is capped so a huge file cannot eat the whole context window.
     */
    suspend fun projectContextForChat(chatId: String): String? {
        val projectId = chatDao.get(chatId)?.projectId ?: return null
        val project = projectDao.get(projectId) ?: return null
        val files = projectDao.files(projectId)
        if (project.instructions.isBlank() && files.isEmpty()) return null
        return buildString {
            append("Project: ").append(project.name)
            append("\nThis chat belongs to that project. Follow the project instructions and use the project files as reference material.")
            if (project.instructions.isNotBlank()) {
                append("\n\nProject instructions:\n").append(project.instructions)
            }
            var budget = MAX_PROJECT_CONTEXT_CHARS - length
            for (file in files) {
                if (budget <= 0) break
                val header = "\n\n--- Project file: ${file.name} ---\n"
                val body = file.content.take((budget - header.length).coerceAtLeast(0))
                if (body.isEmpty()) continue
                append(header).append(body)
                if (body.length < file.content.length) append("\n[file truncated]")
                budget -= header.length + body.length
            }
        }
    }

    suspend fun setModel(chatId: String, selection: ModelSelection) =
        chatDao.setModel(chatId, selection.providerId, selection.modelId, selection.reasoningEffort?.wireName)

    suspend fun setAgent(chatId: String, agentId: String) = chatDao.setAgent(chatId, agentId)

    suspend fun trash(chatIds: Collection<String>) {
        chatDao.setTrashed(chatIds.toList(), clock())
        _trashEvents.tryEmit(chatIds.toSet())
    }

    suspend fun restore(chatIds: Collection<String>) = chatDao.setTrashed(chatIds.toList(), null)

    suspend fun archive(chatIds: Collection<String>) = chatDao.setArchived(chatIds.toList(), clock())

    suspend fun unarchive(chatIds: Collection<String>) = chatDao.setArchived(chatIds.toList(), null)

    suspend fun deleteForever(chatIds: Collection<String>) = chatIds.forEach { delete(it) }

    suspend fun emptyTrash() = deleteForever(chatDao.trashed())

    suspend fun purgeExpiredTrash() = deleteForever(chatDao.trashedBefore(clock() - TRASH_RETENTION_MS))

    private suspend fun delete(chatId: String) {
        chatDao.children(chatId).forEach { delete(it) }
        val attached = messageDao.all(chatId).flatMap { Attachment.decode(it.attachmentsJson) } + drafts.read(chatId).attachments
        forgetChanges(chatId)
        chatDao.delete(chatId)
        drafts.forget(chatId)
        releaseUnused(attached)
    }

    private suspend fun releaseUnused(candidates: List<Attachment>) {
        if (candidates.isEmpty()) return
        val inUse = messageDao.attachmentLists().flatMapTo(HashSet()) { json -> Attachment.decode(json).map(Attachment::id) }
        attachments.delete(candidates.filter { it.id !in inUse })
    }

    private suspend fun append(message: MessageEntity): MessageEntity {
        val linked = message.copy(parentId = messageDao.leafOf(message.chatId))
        messageDao.add(linked, clock())
        return linked
    }

    fun observeDrafts(): StateFlow<Map<String, ChatDraft>> = drafts.all

    fun draft(chatId: String?): ChatDraft = drafts.read(chatId)

    fun saveDraft(chatId: String?, text: String, attached: List<Attachment>) = drafts.write(chatId, text, attached)

    suspend fun forgetReasoning(chatId: String) = messageDao.clearReasoningTraces(chatId)

    suspend fun recoverInterruptedStreams() = messageDao.markInterruptedStreams()

    private fun newMessage(
        chatId: String,
        role: MessageRole,
        content: String,
        status: MessageStatus,
        modelId: String?,
    ) = MessageEntity(
        id = UUID.randomUUID().toString(),
        chatId = chatId,
        role = role,
        content = content,
        reasoning = null,
        status = status,
        errorText = null,
        createdAt = monotonicNow(),
        modelId = modelId,
        toolCallsJson = null,
        toolCallId = null,
    )

    private var lastTimestamp = 0L

    companion object {
        const val TRASH_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_PROJECT_FILE_CHARS = 256 * 1024
        const val MAX_PROJECT_CONTEXT_CHARS = 120_000
        private const val PENDING_PROJECT_TTL_MS = 15L * 60 * 1000
    }

    @Synchronized
    private fun monotonicNow(): Long {
        lastTimestamp = maxOf(clock(), lastTimestamp + 1)
        return lastTimestamp
    }
}

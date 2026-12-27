package dev.omma.md3agent.system.scheduled

import android.util.Log
import dev.omma.md3agent.conversation.ConversationRunner
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.db.MessageStatus
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.data.scheduled.ScheduledTaskRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs one scheduled task: a fresh chat with the task prompt, wait for the
 * reply to settle, then notify with a preview. The reply itself streams
 * through the normal conversation machinery, so the background-work
 * foreground service keeps the process alive while it runs; tool approvals
 * still apply, and a task stuck waiting for approval simply times out
 * here and notifies with whatever is in the chat.
 */
class ScheduledTaskExecutor(
    private val tasks: ScheduledTaskRepository,
    private val alarms: ScheduledAlarms,
    private val conversations: ConversationRunner,
    private val chats: ChatRepository,
) {
    suspend fun run(taskId: String) {
        val task = tasks.get(taskId) ?: return
        if (!task.enabled) return
        runTask(task)
    }

    /** Manual «run now» from the UI; works for disabled tasks too. */
    suspend fun runNow(taskId: String) {
        val task = tasks.get(taskId) ?: return
        runTask(task)
    }

    private suspend fun runTask(task: ScheduledTask) {
        val chatId = try {
            conversations.startChat(task.prompt, attached = emptyList()).id
        } catch (e: Exception) {
            Log.w(TAG, "Scheduled task ${task.id} could not start", e)
            tasks.markRun(task.id, chatId = null)
            alarms.notifyDone(task, chatId = null, replyPreview = e.message)
            return
        }
        awaitReply(chatId)
        val preview = runCatching {
            chats.history(chatId)
                .lastOrNull { it.role == MessageRole.ASSISTANT && it.content.isNotBlank() }
                ?.content
                ?.trim()
                ?.take(PREVIEW_CHARS)
        }.getOrNull()
        tasks.markRun(task.id, chatId)
        alarms.notifyDone(task, chatId, preview)
    }

    private suspend fun awaitReply(chatId: String) {
        withTimeoutOrNull(RUN_TIMEOUT_MS) {
            // The streaming draft appears a moment after startChat returns;
            // wait for it, then for it to go away, with the stored message
            // status as the backstop for very fast replies.
            var sawDraft = false
            while (true) {
                val streaming = chatId in conversations.drafts.value
                if (streaming) sawDraft = true
                if (sawDraft && !streaming) break
                if (!sawDraft) {
                    val settled = chats.history(chatId).any {
                        it.role == MessageRole.ASSISTANT && it.status != MessageStatus.STREAMING
                    }
                    if (settled) break
                }
                delay(POLL_MS)
            }
        }
    }

    private companion object {
        const val TAG = "ScheduledTasks"
        const val POLL_MS = 500L
        const val RUN_TIMEOUT_MS = 10L * 60 * 1000
        const val PREVIEW_CHARS = 500
    }
}

package dev.omma.md3agent.conversation

import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.chat.ChatRepository

class ChatSpace(
    val chats: ChatRepository,
    val runner: ConversationRunner,
    val attachments: AttachmentStore,
)

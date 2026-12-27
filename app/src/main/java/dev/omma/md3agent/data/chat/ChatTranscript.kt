package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageRole
import dev.omma.md3agent.data.settings.ChatExportFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ChatTranscript {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun markdown(title: String, messages: List<MessageEntity>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("# ").append(title).append("\n\n")
        spoken(messages).forEach { message ->
            append("## ").append(speaker(message.role)).append(" · ").append(format(message.createdAt, zone)).append("\n\n")
            append(message.content.trim()).append("\n")
            attachmentNames(message).takeIf { it.isNotEmpty() }?.let { append("\n_Attachments: ").append(it.joinToString()).append("_\n") }
            append("\n")
        }
    }.trimEnd() + "\n"

    /** The chat in the user's chosen export format (settings › Export chats). */
    fun render(format: ChatExportFormat, title: String, messages: List<MessageEntity>, zone: ZoneId = ZoneId.systemDefault()): String =
        when (format) {
            ChatExportFormat.MARKDOWN -> markdown(title, messages, zone)
            ChatExportFormat.PLAIN_TEXT -> plainText(title, messages, zone)
            ChatExportFormat.JSON -> json(title, messages, zone)
        }

    fun plainText(title: String, messages: List<MessageEntity>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append(title).append("\n\n")
        spoken(messages).forEach { message ->
            append(speaker(message.role)).append(" · ").append(format(message.createdAt, zone)).append("\n")
            append(message.content.trim()).append("\n")
            attachmentNames(message).takeIf { it.isNotEmpty() }?.let { append("[Attachments: ").append(it.joinToString()).append("]\n") }
            append("\n")
        }
    }.trimEnd() + "\n"

    fun json(title: String, messages: List<MessageEntity>, zone: ZoneId = ZoneId.systemDefault()): String {
        val root = buildJsonObject {
            put("title", title)
            putJsonArray("messages") {
                spoken(messages).forEach { message ->
                    add(buildJsonObject {
                        put("role", if (message.role == MessageRole.USER) "user" else "assistant")
                        put("at", format(message.createdAt, zone))
                        put("content", message.content.trim())
                        val names = attachmentNames(message)
                        if (names.isNotEmpty()) putJsonArray("attachments") { names.forEach { add(JsonPrimitive(it)) } }
                    })
                }
            }
        }
        return EXPORT_JSON.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), root) + "\n"
    }

    fun excerpt(messages: List<MessageEntity>, maxCharsPerMessage: Int, zone: ZoneId = ZoneId.systemDefault()): String =
        spoken(messages).joinToString("\n\n") { message ->
            val text = message.content.trim()
            val clipped = if (text.length > maxCharsPerMessage) text.take(maxCharsPerMessage) + " [...]" else text
            val files = attachmentNames(message).takeIf { it.isNotEmpty() }?.joinToString(prefix = " [files: ", postfix = "]").orEmpty()
            "[${format(message.createdAt, zone)}] ${speaker(message.role)}: $clipped$files"
        }

    fun spoken(messages: List<MessageEntity>): List<MessageEntity> =
        messages.filter { (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT) && (it.content.isNotBlank() || it.attachmentsJson != null) }

    private fun attachmentNames(message: MessageEntity) = Attachment.decode(message.attachmentsJson).map { it.name }

    private fun speaker(role: MessageRole) = if (role == MessageRole.USER) "User" else "Assistant"

    private fun format(epochMillis: Long, zone: ZoneId) = stamp.format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    private val EXPORT_JSON = Json { prettyPrint = true }
}

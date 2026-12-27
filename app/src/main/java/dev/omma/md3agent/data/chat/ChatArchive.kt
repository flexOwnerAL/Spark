package dev.omma.md3agent.data.chat

import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.db.ChatEntity
import dev.omma.md3agent.data.db.MessageEntity
import dev.omma.md3agent.data.db.MessageStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class ArchivedChat(val chat: ChatEntity, val messages: List<MessageEntity>)

@Serializable
private data class Manifest(val format: Int, val chats: List<ArchivedChat>)

object ChatArchive {
    private const val MANIFEST = "chats.json"
    private const val FILES = "files/"
    private const val FORMAT = 1
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun write(output: OutputStream, chats: List<ArchivedChat>, fileOf: (Attachment) -> File) {
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.encodeToString(Manifest(FORMAT, chats)).toByteArray())
            zip.closeEntry()
            attachmentsOf(chats.flatMap { it.messages }).distinctBy { it.id }.forEach { attachment ->
                val file = fileOf(attachment).takeIf { it.exists() } ?: return@forEach
                zip.putNextEntry(ZipEntry(FILES + attachment.id))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    suspend fun read(input: InputStream, store: AttachmentStore): List<ArchivedChat> {
        val restored = HashMap<String, Attachment>()
        try {
            val zip = ZipInputStream(input)
            var manifest: Manifest? = null
            var wanted = emptyMap<String, Attachment>()
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == MANIFEST) {
                    manifest = json.decodeFromString<Manifest>(zip.readBytes().decodeToString())
                    wanted = attachmentsOf(manifest.chats.flatMap { it.messages }).associateBy { it.id }
                } else if (manifest != null && entry.name.startsWith(FILES)) {
                    val original = wanted[entry.name.removePrefix(FILES)] ?: continue
                    restored[original.id] = restoreAttachment(store, original, zip)
                }
            }
            val parsed = manifest?.takeIf { it.format <= FORMAT } ?: throw IOException("Not a chat export")
            return parsed.chats.map { rebase(it, restored) }
        } catch (e: Exception) {
            store.delete(restored.values.toList())
            throw e
        }
    }

    internal fun rebase(
        archived: ArchivedChat,
        files: Map<String, Attachment>,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): ArchivedChat {
        val chatId = newId()
        val ids = archived.messages.associate { it.id to newId() }
        val messages = archived.messages.map { message ->
            message.copy(
                id = ids.getValue(message.id),
                chatId = chatId,
                parentId = message.parentId?.let(ids::get),
                status = if (message.status == MessageStatus.STREAMING) MessageStatus.CANCELLED else message.status,
                attachmentsJson = Attachment.encode(Attachment.decode(message.attachmentsJson).mapNotNull { files[it.id] }),
            )
        }
        val chat = archived.chat.copy(
            id = chatId,
            providerId = null,
            modelId = null,
            reasoningEffort = null,
            folderId = null,
            archivedAt = null,
            trashedAt = null,
            leafId = archived.chat.leafId?.let(ids::get),
        )
        return ArchivedChat(chat, messages)
    }

    private fun attachmentsOf(messages: List<MessageEntity>) = messages.flatMap { Attachment.decode(it.attachmentsJson) }

    /**
     * Writes an archived attachment back into the store under a fresh id
     * (AttachmentStore.restore did not survive the upstream merge). Bytes
     * are stored raw, without the image downscale importBytes would do,
     * capped at the same per-file limit as a normal import.
     */
    private fun restoreAttachment(store: AttachmentStore, original: Attachment, input: InputStream): Attachment {
        val extension = original.id.substringAfterLast('.', "").lowercase()
        val id = UUID.randomUUID().toString() + if (extension.matches(SAFE_EXTENSION)) ".$extension" else ""
        val target = File(store.directory, id)
        try {
            target.outputStream().use { output ->
                val chunk = ByteArray(COPY_BUFFER_BYTES)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > MAX_FILE_BYTES) throw IOException("Archived attachment is larger than ${MAX_FILE_BYTES / BYTES_PER_MB} MB")
                    output.write(chunk, 0, read)
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return original.copy(id = id, sizeBytes = target.length())
    }

    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val BYTES_PER_MB = 1024L * 1024
    private const val MAX_FILE_BYTES = 64 * BYTES_PER_MB
    private val SAFE_EXTENSION = Regex("[a-z0-9]{1,8}")
}

package dev.omma.md3agent.tools.notes

import dev.omma.md3agent.data.settings.FileScope
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.system.files.DeviceFiles
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolArgumentException
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.booleanProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalBoolean
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Notes are plain Markdown files under `notes/` in the app workspace, so the
 * user can also open them from the Files tab or with the file tools. Titles
 * are slugged into file names; nothing can escape the notes folder.
 */
internal class NoteStore(private val files: DeviceFiles) {
    private val folder: File get() = File(files.workspace, NOTES_FOLDER)

    fun fileFor(title: String): File = File(folder, slugOf(title) + EXTENSION)

    suspend fun save(title: String, content: String, append: Boolean): File {
        val file = fileFor(title)
        val exists = withContext(Dispatchers.IO) { file.isFile }
        val body = if (append && exists) {
            "\n\n" + content.trim() + "\n"
        } else {
            "# ${title.trim()}\n\n" + content.trim() + "\n"
        }
        files.write(file, FileScope.APP, body.toByteArray(), append = append && exists)
        return file
    }

    suspend fun list(): List<File> = withContext(Dispatchers.IO) {
        folder.listFiles()
            ?.filter { it.isFile && it.name.endsWith(EXTENSION) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    suspend fun read(title: String): String? {
        val file = fileFor(title)
        if (!withContext(Dispatchers.IO) { file.isFile }) return null
        return files.withLocalCopy(file, FileScope.APP, MAX_NOTE_BYTES) { it.readText() }
    }

    suspend fun delete(title: String): Boolean = withContext(Dispatchers.IO) {
        val file = fileFor(title)
        file.isFile && file.delete()
    }

    fun titleOf(file: File): String = file.name.removeSuffix(EXTENSION).replace('-', ' ')

    companion object {
        const val NOTES_FOLDER = "notes"
        private const val EXTENSION = ".md"
        private const val MAX_NOTE_BYTES = 1024L * 1024
        private const val MAX_SLUG_CHARS = 64

        fun slugOf(title: String): String {
            val slug = title.trim().lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
                .trim('-')
                .take(MAX_SLUG_CHARS)
                .trim('-')
            if (slug.isEmpty()) throw ToolArgumentException("Give the note a title with letters or digits")
            return slug
        }
    }
}

class SaveNoteTool(files: DeviceFiles) : Tool {
    private val notes = NoteStore(files)

    override val defaultPermission = ToolPermission.ASK

    override val spec = ToolSpec(
        name = NAME,
        description = "Saves a note as a Markdown file in the app workspace (notes folder), where the user can " +
            "open it later. Use it for lists, drafts and anything the user asks to write down; for facts about " +
            "the user use memory instead. Saving over an existing title replaces it unless append is true.",
        parameters = objectSchema(required = listOf("title", "content")) {
            stringProperty("title", "Short note title, also its file name")
            stringProperty("content", "Note text, Markdown is fine")
            booleanProperty("append", "Add to the end of an existing note instead of replacing it")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val title = arguments.requireString("title")
        val content = arguments.requireString("content")
        val append = arguments.optionalBoolean("append") ?: false
        val file = notes.save(title, content, append)
        return ToolOutcome("${if (append) "Added to" else "Saved"} note \"$title\" (${file.path})")
    }

    companion object {
        const val NAME = "save_note"
    }
}

class ReadNotesTool(files: DeviceFiles) : Tool {
    override val parallelSafe = true
    private val notes = NoteStore(files)

    override val spec = ToolSpec(
        name = NAME,
        description = "Lists the user's saved notes, reads one by title, or searches note titles and text " +
            "with a query. Notes are the Markdown files saved with ${SaveNoteTool.NAME}.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("title", "Read this note in full")
            stringProperty("query", "Search words in note titles and text")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val title = arguments.optionalString("title")
        if (title != null) {
            val content = runCatching { notes.read(title) }.getOrNull()
                ?: return ToolOutcome.error("No note titled \"$title\"; call $NAME without arguments to list notes")
            if (content.length <= MAX_READ_CHARS) return ToolOutcome(content)
            return ToolOutcome(
                content.take(MAX_READ_CHARS) +
                    "\n…[note truncated: showing first $MAX_READ_CHARS of ${content.length} characters; " +
                    "the rest of the note was not shown. Read it in parts with read_file if you need the end.]",
            )
        }
        val all = notes.list()
        if (all.isEmpty()) return ToolOutcome("There are no saved notes yet")
        val query = arguments.optionalString("query")?.lowercase()
        val dates = SimpleDateFormat(DATE_PATTERN, Locale.ROOT)
        val lines = mutableListOf<String>()
        for (file in all) {
            val name = notes.titleOf(file)
            if (query != null) {
                val text = runCatching {
                    withContext(Dispatchers.IO) { file.readText() }
                }.getOrDefault("")
                if (query !in name.lowercase() && query !in text.lowercase()) continue
                val flat = text.replace(WHITESPACE, " ").trim()
                val snippet = flat.take(SNIPPET_CHARS) + if (flat.length > SNIPPET_CHARS) " …[snippet truncated]" else "" 
                lines += "$name | ${dates.format(Date(file.lastModified()))} | $snippet"
            } else {
                lines += "$name | ${dates.format(Date(file.lastModified()))} | ${file.length()} bytes"
            }
            if (lines.size >= MAX_LISTED) break
        }
        if (lines.isEmpty()) return ToolOutcome("No notes match \"$query\"")
        val capped = lines.size >= MAX_LISTED && all.size > lines.size
        val header = if (capped) {
            "Notes (showing first ${lines.size} matches; the list was truncated at $MAX_LISTED, more may exist):"
        } else {
            "Notes (${lines.size}):"
        }
        return ToolOutcome(header + "\n" + lines.joinToString("\n"))
    }

    companion object {
        const val NAME = "read_notes"
        private const val DATE_PATTERN = "yyyy-MM-dd HH:mm"
        private const val MAX_LISTED = 50
        private const val MAX_READ_CHARS = 16_000
        private const val SNIPPET_CHARS = 140
        private val WHITESPACE = Regex("\\s+")
    }
}

class DeleteNoteTool(files: DeviceFiles) : Tool {
    private val notes = NoteStore(files)

    override val defaultPermission = ToolPermission.ASK

    override val spec = ToolSpec(
        name = NAME,
        description = "Deletes a saved note by title. Only when the user asks to remove it.",
        parameters = objectSchema(required = listOf("title")) {
            stringProperty("title", "Title of the note to delete")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val title = arguments.requireString("title")
        return if (notes.delete(title)) {
            ToolOutcome("Deleted note \"$title\"")
        } else {
            ToolOutcome.error("No note titled \"$title\"")
        }
    }

    companion object {
        const val NAME = "delete_note"
    }
}

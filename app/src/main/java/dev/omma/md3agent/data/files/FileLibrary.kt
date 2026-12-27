package dev.omma.md3agent.data.files

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import dev.omma.md3agent.data.attachments.TextFormats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

enum class LibraryRoot { MINE, AGENT }

data class LibraryLocation(val root: LibraryRoot, val segments: List<String> = emptyList(), val fromChats: Boolean = false) {
    val isTop: Boolean get() = segments.isEmpty() && !fromChats

    fun child(name: String) = copy(segments = segments + name)
}

enum class EntryKind { FOLDER, FILE, CHAT_FILES }

data class LibraryEntry(
    val kind: EntryKind,
    val name: String,
    val file: ViewableFile?,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val isReadOnly: Boolean,
) {
    val key: String get() = file?.file?.path ?: "$kind:$name"
}

class InvalidFileNameException(name: String) : IllegalArgumentException("\"$name\" is not a valid file name")

/** Undo token for a library deletion: where each item went in the trash. */
data class DeletedFiles(val moves: List<Pair<File, File>>) {
    val count: Int get() = moves.size
}

data class FileSearchHit(
    val location: LibraryLocation,
    val entry: LibraryEntry,
    /** Text around the match when the file content matched, null for name matches. */
    val snippet: String?,
)

class FileLibrary(
    private val resolver: ContentResolver,
    uploads: File,
    workspace: File,
    private val sentFiles: SentFiles,
    private val removalFallback: RemovalFallback = RemovalFallback.None,
    /** When set, deletions move items here first so they can be undone. */
    private val trashDir: File? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val mimeTypeOf: (fileName: String) -> String = TextFormats::guessMimeType,
) {
    val uploads: File by lazy { uploads.apply { mkdirs() }.canonicalFile }
    private val workspace: File by lazy { workspace.apply { mkdirs() }.canonicalFile }
    private val hashes = ConcurrentHashMap<String, String>()

    suspend fun list(location: LibraryLocation): List<LibraryEntry> = withContext(Dispatchers.IO) {
        if (location.fromChats) return@withContext chatFiles(location.root)
        val folder = folderOf(location)
        val children = folder.listFiles().orEmpty()
            .filterNot { it.name.startsWith(HIDDEN_PREFIX) }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { it.toEntry() }
        val chatFolder = if (location.isTop && chatFiles(location.root).isNotEmpty()) {
            listOf(LibraryEntry(EntryKind.CHAT_FILES, "", null, 0, 0, isReadOnly = true))
        } else {
            emptyList()
        }
        chatFolder + children
    }

    suspend fun media(): List<ViewableFile> = withContext(Dispatchers.IO) {
        mediaCandidates()
            .sortedByDescending { it.modifiedAt }
            .distinctBy { contentHash(it.file.file) ?: it.file.file.path }
            .map { it.file }
    }

    suspend fun deleteMedia(targets: Collection<ViewableFile>): DeletedFiles? = withContext(Dispatchers.IO) {
        purgeTrash()
        val paths = targets.map { it.file.path }.toSet()
        val hashes = targets.mapNotNull { contentHash(it.file) }.toSet()
        val doomed = mediaCandidates()
            .map { it.file.file }
            .filter { file -> file.path in paths || contentHash(file) in hashes }
            .distinctBy { it.path }
        trashOrDelete(doomed)
    }

    suspend fun upload(uri: Uri, into: LibraryLocation): File = withContext(Dispatchers.IO) {
        val folder = folderOf(into)
        val name = displayName(uri) ?: uri.lastPathSegment ?: FALLBACK_NAME
        val target = freeName(folder, sanitized(name))
        val input = resolver.openInputStream(uri) ?: throw IOException("Could not open the file")
        input.use { source -> target.outputStream().use { source.copyTo(it) } }
        target
    }

    suspend fun createFolder(inside: LibraryLocation, name: String): File = withContext(Dispatchers.IO) {
        val folder = File(folderOf(inside), validName(name))
        if (folder.exists()) throw IOException("${folder.name} already exists")
        if (!folder.mkdirs()) throw IOException("Could not create ${folder.name}")
        folder
    }

    suspend fun rename(location: LibraryLocation, entry: LibraryEntry, name: String) = withContext(Dispatchers.IO) {
        val source = File(folderOf(location), entry.name)
        val target = File(source.parentFile, validName(name))
        if (target.exists()) throw IOException("${target.name} already exists")
        if (!source.renameTo(target)) throw IOException("Could not rename ${source.name}")
    }

    suspend fun delete(location: LibraryLocation, entries: Collection<LibraryEntry>): DeletedFiles? = withContext(Dispatchers.IO) {
        purgeTrash()
        val folder = folderOf(location)
        trashOrDelete(entries.filterNot { it.isReadOnly }.map { File(folder, it.name) })
    }

    /** Undo of [delete]/[deleteMedia]: moves everything back where it was. */
    suspend fun restore(deleted: DeletedFiles) = withContext(Dispatchers.IO) {
        deleted.moves.forEach { (original, trashed) ->
            if (!trashed.exists()) return@forEach
            original.parentFile?.mkdirs()
            val target = if (original.exists()) freeName(original.parentFile ?: original, original.name) else original
            moveTree(trashed, target)
        }
    }

    /**
     * Search both roots by file/folder name and by text content of small text
     * files. Name matches come first, then newest first.
     */
    suspend fun search(query: String, limit: Int = SEARCH_LIMIT): List<FileSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty()) return@withContext emptyList()
        val hits = mutableListOf<Pair<Boolean, FileSearchHit>>()
        for (root in LibraryRoot.entries) {
            val base = folderOf(LibraryLocation(root))
            base.walkTopDown().maxDepth(MAX_SEARCH_DEPTH)
                .onEnter { it == base || !it.name.startsWith(HIDDEN_PREFIX) }
                .filter { it != base }
                .forEach { file ->
                    if (hits.size >= limit * SEARCH_SCAN_FACTOR) return@forEach
                    val segments = file.parentFile?.relativeTo(base)?.path
                        ?.split(File.separator)?.filter { it.isNotEmpty() }.orEmpty()
                    val location = LibraryLocation(root, segments)
                    when {
                        file.name.contains(needle, ignoreCase = true) ->
                            hits += true to FileSearchHit(location, file.toEntry(), snippet = null)
                        file.isFile && file.length() in 1..MAX_SEARCH_TEXT_BYTES &&
                            TextFormats.isText(mimeTypeOf(file.name), file.name) -> {
                            val text = runCatching { file.readText() }.getOrNull()
                            val at = text?.indexOf(needle, ignoreCase = true) ?: -1
                            if (text != null && at >= 0) {
                                hits += false to FileSearchHit(location, file.toEntry(), snippetAround(text, at, needle.length))
                            }
                        }
                    }
                }
        }
        hits.sortedWith(compareByDescending<Pair<Boolean, FileSearchHit>> { it.first }.thenByDescending { it.second.entry.modifiedAt })
            .take(limit)
            .map { it.second }
    }

    private fun snippetAround(text: String, at: Int, needleLength: Int): String {
        val start = (at - SNIPPET_RADIUS).coerceAtLeast(0)
        val end = (at + needleLength + SNIPPET_RADIUS).coerceAtMost(text.length)
        val body = text.substring(start, end).replace(WHITESPACE, " ").trim()
        return (if (start > 0) "…" else "") + body + if (end < text.length) "…" else ""
    }

    /**
     * Moves [targets] into a fresh trash batch when a trash dir is configured
     * (returning the undo token), otherwise deletes them for good. Items that
     * cannot be moved fall back to deletion; a hard failure throws like before.
     */
    private suspend fun trashOrDelete(targets: List<File>): DeletedFiles? {
        val existing = targets.filter { it.exists() }
        // A path through a regular file can never exist, but deleting it is
        // an error the caller must hear about (unlike an already-gone item).
        val impossible = targets.filter { target ->
            !target.exists() &&
                generateSequence(target.parentFile) { it.parentFile }.any { it.isFile }
        }
        if (existing.isEmpty() && impossible.isEmpty()) return null
        val trash = trashDir
        if (trash == null) {
            val failures = (existing + impossible).mapNotNull { removeTree(it) }
            failures.firstOrNull()?.let { throw it }
            return null
        }
        val batch = File(trash, "${clock()}-${existing.size}").apply { mkdirs() }
        val moves = mutableListOf<Pair<File, File>>()
        var failure: DeleteFailedException? = null
        existing.forEachIndexed { index, file ->
            val destination = File(batch, "$index-${file.name}")
            val moved = runCatching { moveTree(file, destination) }.isSuccess && destination.exists() && !file.exists()
            if (moved) {
                moves += file to destination
            } else {
                // Cross-device or locked: fall back to the old delete path.
                destination.deleteRecursively()
                failure = failure ?: removeTree(file)
            }
        }
        impossible.forEach { failure = failure ?: removeTree(it) }
        failure?.let { if (moves.isEmpty()) throw it }
        return moves.takeIf { it.isNotEmpty() }?.let(::DeletedFiles)
    }

    private fun moveTree(source: File, destination: File) {
        destination.parentFile?.mkdirs()
        if (source.renameTo(destination)) return
        if (source.isDirectory) {
            destination.mkdirs()
            source.listFiles().orEmpty().forEach { moveTree(it, File(destination, it.name)) }
            if (!source.delete()) throw IOException("Could not move ${source.path}")
        } else {
            source.inputStream().use { input -> destination.outputStream().use { input.copyTo(it) } }
            if (!source.delete()) throw IOException("Could not move ${source.path}")
        }
    }

    /** Trash batches older than the retention window are deleted for good. */
    private fun purgeTrash() {
        val trash = trashDir ?: return
        val cutoff = clock() - TRASH_RETENTION_MS
        trash.listFiles().orEmpty()
            .filter { batch ->
                if (!batch.isDirectory) return@filter false
                // Batch names start with the deletion timestamp; fall back to
                // mtime for anything not created by trashOrDelete.
                val createdAt = batch.name.substringBefore('-').toLongOrNull() ?: batch.lastModified()
                createdAt < cutoff
            }
            .forEach { it.deleteRecursively() }
    }

    private suspend fun removeTree(target: File): DeleteFailedException? =
        try {
            target.deleteTree()
            null
        } catch (failure: IOException) {
            if (removalFallback.remove(target)) null else target.describeFailure(failure)
        }

    private suspend fun mediaCandidates(): List<MediaCandidate> {
        val folders = listOf(uploads, workspace).flatMap { root ->
            root.walkTopDown().maxDepth(MAX_MEDIA_DEPTH).onEnter { !it.name.startsWith(HIDDEN_PREFIX) || it == root }
                .filter { it.isFile && mimeTypeOf(it.name).startsWith(IMAGE_PREFIX) }
                .map { MediaCandidate(ViewableFile(it, it.name, mimeTypeOf(it.name)), it.lastModified()) }
                .toList()
        }
        val chats = sentFiles.all().distinctBy { it.id }.filter { it.file.isImage && it.file.file.isFile }.map { MediaCandidate(it.file, it.sentAt) }
        return folders + chats
    }

    private suspend fun chatFiles(root: LibraryRoot): List<LibraryEntry> = sentFiles.all()
        .filter { it.sentByUser == (root == LibraryRoot.MINE) && it.file.file.isFile }
        .distinctBy { it.id }
        .map { sent -> LibraryEntry(EntryKind.FILE, sent.file.name, sent.file, sent.file.file.length(), sent.sentAt, isReadOnly = true) }

    private fun folderOf(location: LibraryLocation): File {
        val root = when (location.root) {
            LibraryRoot.MINE -> uploads
            LibraryRoot.AGENT -> workspace
        }
        val folder = location.segments.fold(root) { parent, segment -> File(parent, segment) }.canonicalFile
        if (folder != root && !folder.path.startsWith(root.path + File.separator)) throw IOException("${folder.path} is outside the library")
        return folder
    }

    private fun File.toEntry() = LibraryEntry(
        kind = if (isDirectory) EntryKind.FOLDER else EntryKind.FILE,
        name = name,
        file = if (isDirectory) null else ViewableFile(this, name, mimeTypeOf(name)),
        sizeBytes = if (isDirectory) 0 else length(),
        modifiedAt = lastModified(),
        isReadOnly = false,
    )

    private fun contentHash(file: File): String? {
        if (!file.isFile) return null
        val key = "${file.path}|${file.length()}|${file.lastModified()}"
        hashes[key]?.let { return it }
        val digest = MessageDigest.getInstance(HASH_ALGORITHM)
        val opened = runCatching { file.inputStream() }.getOrNull() ?: return null
        opened.use { input ->
            val buffer = ByteArray(HASH_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.also { hashes[key] = it }
    }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun freeName(folder: File, name: String): File {
        val candidate = File(folder, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(2) { it + 1 }.map { File(folder, "$base ($it)$extension") }.first { !it.exists() }
    }

    private fun sanitized(name: String) = name.replace(File.separatorChar, '_').trim().ifEmpty { FALLBACK_NAME }

    private fun validName(name: String): String {
        val clean = name.trim()
        if (clean.isEmpty() || clean == "." || clean == ".." || File.separatorChar in clean) throw InvalidFileNameException(name)
        return clean
    }

    private data class MediaCandidate(val file: ViewableFile, val modifiedAt: Long)

    private companion object {
        const val HIDDEN_PREFIX = "."
        const val IMAGE_PREFIX = "image/"
        const val MAX_MEDIA_DEPTH = 6
        const val MAX_SEARCH_DEPTH = 8
        const val SEARCH_LIMIT = 100
        const val SEARCH_SCAN_FACTOR = 4
        const val MAX_SEARCH_TEXT_BYTES = 512L * 1024
        const val SNIPPET_RADIUS = 60
        const val TRASH_RETENTION_MS = 7L * 24 * 60 * 60 * 1000
        val WHITESPACE = Regex("\\s+")
        const val FALLBACK_NAME = "file"
        const val HASH_ALGORITHM = "SHA-256"
        const val HASH_BUFFER_BYTES = 64 * 1024
    }
}

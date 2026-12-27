package dev.omma.md3agent.data.settings

import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.net.fetchText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.net.URLEncoder

/** One prompt file in a preset repository. Only this index entry is cached, never the prompt text. */
@Serializable
data class RemotePresetRef(
    val path: String,
    val name: String,
    val provider: String = "",
    val sizeBytes: Long = 0,
)

/**
 * A GitHub repository used as an extra preset source, e.g.
 * "All My Jailbreaks" (github.com/togg53192-cmd/jailbreaks): one prompt per
 * .md file, grouped in folders by provider. Nothing is bundled into the APK;
 * the file list and prompt texts are fetched only when the user asks.
 */
object PresetRepo {
    const val DEFAULT_URL = "https://github.com/togg53192-cmd/jailbreaks"
    const val MIN_FILE_BYTES = 32L
    const val MAX_FILE_BYTES = 512L * 1024
    const val MAX_PROMPT_CHARS = 200_000
    const val MAX_ENTRIES = 3000

    data class Ref(val owner: String, val repo: String, val branch: String = "main")

    private val SEGMENT = Regex("[A-Za-z0-9_.-]+")
    private val OWNER = Regex("[A-Za-z0-9-]+")
    private val NON_PROMPT_FILES = setOf(
        "readme", "agents", "license", "licence", "contributing", "code_of_conduct",
        "security", "changelog", "authors", "notice", "copying",
    )
    private val PROMPT_EXTENSIONS = setOf("md", "markdown", "txt")

    /**
     * Accepts "https://github.com/owner/repo", the same with ".git" or
     * "/tree/<branch>", "github.com/owner/repo" and the "owner/repo" shorthand.
     * Returns null for anything else so the UI can flag it instead of fetching.
     */
    fun parse(url: String): Ref? {
        var rest = url.trim().removeSuffix("/")
        if (rest.isEmpty()) return null
        rest = rest.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        if (rest.startsWith("github.com/")) rest = rest.removePrefix("github.com/")
        val parts = rest.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        if (!OWNER.matches(owner) || !SEGMENT.matches(repo)) return null
        val branch = if (parts.size >= 4 && parts[2] == "tree") parts.drop(3).joinToString("/") else "main"
        if (branch.isBlank() || branch.split('/').any { !SEGMENT.matches(it) }) return null
        return Ref(owner, repo, branch)
    }

    /** Canonical stored form of a repository URL, so the same repo added twice is one source. */
    fun canonicalUrl(ref: Ref): String =
        "https://github.com/${ref.owner}/${ref.repo}" + if (ref.branch == "main") "" else "/tree/${ref.branch}"

    /** Case-insensitive identity of a repository (GitHub names are), used for source dedup. */
    fun sourceKey(ref: Ref): String = "${ref.owner}/${ref.repo}@${ref.branch}".lowercase()

    val defaultSourceKey: String get() = sourceKey(parse(DEFAULT_URL)!!)

    fun isDefaultRepo(url: String): Boolean = parse(url)?.let { sourceKey(it) == defaultSourceKey } == true

    /** Stable source id derived from the repository identity, never from list position. */
    fun sourceId(ref: Ref): String {
        val key = sourceKey(ref)
        val slug = key.map { if (it.isLetterOrDigit()) it else '-' }.joinToString("").trim('-').take(48).trim('-')
        return "src-$slug-${key.hashCode().toUInt().toString(16)}"
    }

    fun treeApiUrl(ref: Ref): String =
        "https://api.github.com/repos/${ref.owner}/${ref.repo}/git/trees/${encodePath(ref.branch)}?recursive=1"

    fun rawUrl(ref: Ref, path: String): String =
        "https://raw.githubusercontent.com/${ref.owner}/${ref.repo}/${encodePath(ref.branch)}/${encodePath(path)}"

    /** Parses a GitHub git/trees response into prompt files, skipping repo meta files. */
    fun parseTree(jsonText: String): List<RemotePresetRef> {
        val root = runCatching { Json.parseToJsonElement(jsonText) }.getOrNull() as? JsonObject ?: return emptyList()
        val tree = root["tree"]?.jsonArray ?: return emptyList()
        return tree.mapNotNull { element ->
            val entry = element as? JsonObject ?: return@mapNotNull null
            if (entry["type"]?.jsonPrimitive?.contentOrNull != "blob") return@mapNotNull null
            val path = entry["path"]?.jsonPrimitive?.contentOrNull?.trim('/') ?: return@mapNotNull null
            val size = entry["size"]?.jsonPrimitive?.longOrNull ?: 0L
            if (path.isBlank() || size < MIN_FILE_BYTES || size > MAX_FILE_BYTES) return@mapNotNull null
            val fileName = path.substringAfterLast('/')
            val stem = fileName.substringBeforeLast('.', fileName)
            val extension = if ('.' in fileName) fileName.substringAfterLast('.').lowercase() else ""
            if (extension.isNotEmpty() && extension !in PROMPT_EXTENSIONS) return@mapNotNull null
            if (stem.lowercase() in NON_PROMPT_FILES) return@mapNotNull null
            RemotePresetRef(
                path = path,
                name = stem.replace('_', ' ').trim().ifBlank { fileName },
                provider = path.substringBefore('/', "").takeIf { '/' in path }.orEmpty(),
                sizeBytes = size,
            )
        }.distinctBy { it.path }
            .sortedWith(compareBy({ it.provider.lowercase() }, { it.name.lowercase() }))
            // The index is cached per source in DataStore; cap it so a huge
            // repository cannot bloat settings without bound.
            .take(MAX_ENTRIES)
    }

    /**
     * Stable id so importing the same file again updates the preset instead
     * of duplicating it. The built-in repository keeps the legacy id format
     * (presets imported before multi-source support already carry it); other
     * sources are scoped by [sourceKey] so the same file path in two
     * repositories imports as two presets instead of overwriting each other.
     */
    fun presetId(ref: RemotePresetRef): String = presetId(null, ref)

    fun presetId(sourceKey: String?, ref: RemotePresetRef): String {
        val slug = ref.path.lowercase().map { if (it.isLetterOrDigit()) it else '-' }
            .joinToString("").trim('-').take(72).trim('-')
        if (sourceKey.isNullOrBlank() || sourceKey == defaultSourceKey) {
            return "repo-$slug-${ref.path.hashCode().toUInt().toString(16)}"
        }
        val sourceSlug = sourceKey.map { if (it.isLetterOrDigit()) it else '-' }
            .joinToString("").trim('-').take(32).trim('-')
        val hash = "$sourceKey\n${ref.path}".hashCode().toUInt().toString(16)
        return "repo-$sourceSlug-$slug-$hash"
    }

    fun toPreset(
        ref: RemotePresetRef,
        markdown: String,
        sourceName: String = "",
        sourceKey: String? = null,
    ): JailbreakPreset = JailbreakPreset(
        id = presetId(sourceKey, ref),
        name = ref.name,
        prompt = markdown.trim().take(MAX_PROMPT_CHARS),
        description = listOf(sourceName, ref.provider, ref.path)
            .filter { it.isNotBlank() }.distinct().joinToString(" / "),
        tags = setOfNotNull(ref.provider.lowercase().takeIf { it.isNotBlank() }),
        builtIn = false,
    )

    private fun encodePath(path: String): String = path.split('/').joinToString("/") { segment ->
        URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
    }
}

/** Network side of [PresetRepo]. Callers wrap in runCatching: no network must never crash the tab. */
class PresetRepoClient(private val http: HttpClientProvider) {

    suspend fun fetchIndex(repoUrl: String): List<RemotePresetRef> {
        val ref = PresetRepo.parse(repoUrl) ?: throw IllegalArgumentException("Not a GitHub repository URL")
        return try {
            fetchTree(ref)
        } catch (e: HttpStatusException) {
            // Many repos still default to master; retry once before giving up.
            if (e.code == HTTP_NOT_FOUND && ref.branch == "main") fetchTree(ref.copy(branch = "master")) else throw e
        }
    }

    suspend fun fetchPrompt(repoUrl: String, entry: RemotePresetRef): String {
        val ref = PresetRepo.parse(repoUrl) ?: throw IllegalArgumentException("Not a GitHub repository URL")
        return try {
            fetchRaw(ref, entry)
        } catch (e: HttpStatusException) {
            if (e.code == HTTP_NOT_FOUND && ref.branch == "main") fetchRaw(ref.copy(branch = "master"), entry) else throw e
        }
    }

    private suspend fun fetchTree(ref: PresetRepo.Ref): List<RemotePresetRef> {
        val request = Request.Builder()
            .url(PresetRepo.treeApiUrl(ref))
            .header("Accept", "application/vnd.github+json")
            .build()
        return PresetRepo.parseTree(http.current().fetchText(request, maxChars = MAX_TREE_CHARS))
    }

    private suspend fun fetchRaw(ref: PresetRepo.Ref, entry: RemotePresetRef): String {
        val request = Request.Builder().url(PresetRepo.rawUrl(ref, entry.path)).build()
        return http.current().fetchText(request, maxChars = PresetRepo.MAX_PROMPT_CHARS)
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
        const val MAX_TREE_CHARS = 2_000_000
    }
}

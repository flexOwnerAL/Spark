package dev.omma.md3agent.plugins

import android.content.Context
import android.util.Log
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.fetchText
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File

data class InstalledPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean,
    val builtIn: Boolean,
    /** Where it came from: a file name, a URL, or "built-in". */
    val source: String,
)

/**
 * Installed plugins live as `<id>.plugin` manifests in `filesDir/plugins/`,
 * with enable/disable state in `plugins/state.json`. The legacy
 * `.sparkplugin` extension is still read (and accepted on install) so old
 * plugin files keep working; new installs are stored as `.plugin`.
 * Enabled plugins expose their tools to the model through [ToolSource],
 * exactly like MCP servers; disabling one unregisters its tools at once.
 */
class PluginManager(
    context: Context,
    private val httpClients: HttpClientProvider,
    private val scope: CoroutineScope,
) : ToolSource {
    private val directory = File(context.filesDir, PLUGINS_DIR)
    private val stateFile = File(directory, STATE_FILE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _plugins = MutableStateFlow<List<InstalledPlugin>>(emptyList())
    val plugins: StateFlow<List<InstalledPlugin>> = _plugins.asStateFlow()

    /** Manifest files on disk that failed validation, "file: reason" — shown in settings instead of silently vanishing. */
    private val _loadErrors = MutableStateFlow<List<String>>(emptyList())
    val loadErrors: StateFlow<List<String>> = _loadErrors.asStateFlow()

    private val stateSerializer = MapSerializer(String.serializer(), PluginState.serializer())

    private val loadJob: Job = scope.launch { runCatching { load() }.onFailure { Log.w(TAG, "Plugin load failed", it) } }

    override fun tools(): List<Tool> {
        val seen = mutableSetOf<String>()
        return _plugins.value.filter { it.enabled }.flatMap { plugin ->
            plugin.manifest.tools
                .filter { seen.add(it.name) }
                .map { tool -> PluginTool(plugin.manifest, tool, httpClients) }
        }
    }

    override suspend fun awaitReady() {
        loadJob.join()
    }

    /**
     * Installs (or updates) a plugin from manifest bytes, e.g. a picked
     * file. When [source] carries a file extension it must be `.plugin`
     * (or legacy `.sparkplugin`); extensionless sources (backup import)
     * are validated by content alone.
     */
    suspend fun install(bytes: ByteArray, source: String): InstalledPlugin {
        PluginFiles.requireSupportedName(source)
        val manifest = PluginManifests.parse(bytes)
        if (BuiltInPlugins.byId(manifest.id) != null) {
            throw PluginException("\"${manifest.id}\" is a built-in plugin id")
        }
        return withContext(Dispatchers.IO) {
            directory.mkdirs()
            File(directory, "${manifest.id}$LEGACY_EXTENSION").delete()
            val target = File(directory, "${manifest.id}$EXTENSION")
            val temp = File(directory, "${manifest.id}.tmp")
            temp.writeBytes(bytes)
            if (!temp.renameTo(target)) {
                target.writeBytes(bytes)
                temp.delete()
            }
            val state = readState().toMutableMap()
            val previous = state[manifest.id]
            state[manifest.id] = PluginState(enabled = previous?.enabled ?: true, source = source)
            writeState(state)
            val installed = InstalledPlugin(manifest, enabled = state.getValue(manifest.id).enabled, builtIn = false, source = source)
            _plugins.update { current -> (current.filter { it.manifest.id != manifest.id } + installed).sorted() }
            installed
        }
    }

    /** Downloads a manifest over https (size-capped) and installs it. */
    suspend fun installFromUrl(rawUrl: String): InstalledPlugin {
        val url = rawUrl.trim().toHttpUrlOrNull()
            ?: throw PluginException("That is not a valid address")
        if (url.scheme != "https" || !PluginManifests.isPublicHost(url.host)) {
            throw PluginException("Plugin address must be https on a public host")
        }
        PluginFiles.requireSupportedName(url.encodedPath)
        val text = httpClients.fast(DOWNLOAD_TIMEOUT_MS).fetchText(
            Request.Builder().url(url).header("User-Agent", USER_AGENT).build(),
            maxChars = PluginManifest.MAX_MANIFEST_BYTES,
            maxBytes = PluginManifest.MAX_MANIFEST_BYTES.toLong(),
        )
        return install(text.encodeToByteArray(), source = url.toString())
    }

    /**
     * Everything a full backup needs: user plugin manifests (re-encoded,
     * so the backup does not depend on the on-disk extension) plus the
     * enabled state of built-in plugins.
     */
    suspend fun exportForBackup(): Pair<List<InstalledPlugin>, Map<String, Boolean>> {
        awaitReady()
        val all = _plugins.value
        return all.filter { !it.builtIn } to all.filter { it.builtIn }.associate { it.manifest.id to it.enabled }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val state = readState().toMutableMap()
        val previous = state[id]
        state[id] = PluginState(enabled = enabled, source = previous?.source ?: "")
        writeState(state)
        _plugins.update { current ->
            current.map { if (it.manifest.id == id) it.copy(enabled = enabled) else it }
        }
    }

    suspend fun uninstall(id: String) = withContext(Dispatchers.IO) {
        if (BuiltInPlugins.byId(id) != null) throw PluginException("Built-in plugins can be disabled, not removed")
        File(directory, "$id$EXTENSION").delete()
        File(directory, "$id$LEGACY_EXTENSION").delete()
        val state = readState().toMutableMap()
        state.remove(id)
        writeState(state)
        _plugins.update { current -> current.filter { it.manifest.id != id } }
    }

    private suspend fun load() = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val state = readState()
        val errors = mutableListOf<String>()
        val installed = directory.listFiles { file -> PluginFiles.isPluginFileName(file.name) }
            .orEmpty()
            // A .plugin and a legacy .sparkplugin for the same id: the new
            // extension wins, the legacy copy is ignored.
            .sortedByDescending { !PluginFiles.isLegacyFileName(it.name) }
            .distinctBy { it.name.removeSuffix(LEGACY_EXTENSION).removeSuffix(EXTENSION) }
            .mapNotNull { file ->
                runCatching {
                    val manifest = PluginManifests.parse(file.readBytes())
                    val saved = state[manifest.id]
                    InstalledPlugin(
                        manifest = manifest,
                        enabled = saved?.enabled ?: true,
                        builtIn = false,
                        source = saved?.source?.takeIf { it.isNotBlank() } ?: file.name,
                    )
                }.onFailure { failure ->
                    Log.w(TAG, "Skipping broken plugin ${file.name}", failure)
                    errors += "${file.name}: ${failure.message ?: failure.javaClass.simpleName}"
                }.getOrNull()
            }
        _loadErrors.value = errors
        val builtIns = BuiltInPlugins.all.map { manifest ->
            InstalledPlugin(
                manifest = manifest,
                enabled = state[manifest.id]?.enabled ?: BuiltInPlugins.enabledByDefault(manifest.id),
                builtIn = true,
                source = "built-in",
            )
        }
        _plugins.value = (builtIns + installed.filter { plugin -> builtIns.none { it.manifest.id == plugin.manifest.id } }).sorted()
    }

    private fun List<InstalledPlugin>.sorted(): List<InstalledPlugin> =
        sortedWith(compareByDescending<InstalledPlugin> { it.builtIn }.thenBy { it.manifest.name.lowercase() })

    @Serializable
    private data class PluginState(val enabled: Boolean = true, val source: String = "")

    private fun readState(): Map<String, PluginState> {
        if (!stateFile.exists()) return emptyMap()
        return runCatching {
            json.decodeFromString(stateSerializer, stateFile.readText())
        }.getOrDefault(emptyMap())
    }

    private fun writeState(state: Map<String, PluginState>) {
        directory.mkdirs()
        val text = json.encodeToString(stateSerializer, state)
        val temp = File(directory, "$STATE_FILE.tmp")
        temp.writeText(text)
        if (!temp.renameTo(stateFile)) {
            stateFile.writeText(text)
            temp.delete()
        }
    }

    private companion object {
        const val TAG = "PluginManager"
        const val PLUGINS_DIR = "plugins"
        const val STATE_FILE = "state.json"
        const val EXTENSION = ".plugin"
        const val LEGACY_EXTENSION = ".sparkplugin"
        const val DOWNLOAD_TIMEOUT_MS = 15_000L
        const val USER_AGENT = "SparkAndroid/0.9.9 (plugin install)"
    }
}

/** Examples that ship with the app: http and prompt plugins, all keyless. */
object BuiltInPlugins {
    private fun stringParams(vararg fields: Pair<String, String>) = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            fields.forEach { (name, description) ->
                putJsonObject(name) {
                    put("type", "string")
                    put("description", description)
                }
            }
        }
        putJsonArray("required") { fields.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.first)) } }
    }

    val github = PluginManifest(
        id = "spark.github",
        name = "GitHub",
        version = "1.0.0",
        description = "Repository and user facts from the GitHub API",
        author = "Spark",
        permissions = listOf(PluginManifest.PERMISSION_NETWORK),
        tools = listOf(
            PluginToolSpec(
                name = "github_repo",
                description = "Stars, forks, language, description and last update of a GitHub repository",
                type = PluginToolSpec.TYPE_HTTP,
                method = "GET",
                url = "https://api.github.com/repos/{owner}/{repo}",
                headers = mapOf("Accept" to "application/vnd.github+json"),
                responseFields = listOf(
                    "full_name", "description", "stargazers_count", "forks_count",
                    "open_issues_count", "language", "license", "pushed_at", "html_url",
                ),
                cacheTtlSeconds = 600,
                parameters = stringParams("owner" to "Repository owner, for example JetBrains", "repo" to "Repository name, for example kotlin"),
            ),
            PluginToolSpec(
                name = "github_user",
                description = "Public profile of a GitHub user: name, bio, followers, public repositories",
                type = PluginToolSpec.TYPE_HTTP,
                method = "GET",
                url = "https://api.github.com/users/{username}",
                headers = mapOf("Accept" to "application/vnd.github+json"),
                responseFields = listOf(
                    "login", "name", "bio", "company", "location",
                    "followers", "following", "public_repos", "created_at", "html_url",
                ),
                cacheTtlSeconds = 600,
                parameters = stringParams("username" to "GitHub username"),
            ),
        ),
    )

    val writing = PluginManifest(
        id = "spark.writing",
        name = "Writing helper",
        version = "1.0.0",
        description = "Prompt actions for rewriting text",
        author = "Spark",
        permissions = emptyList(),
        tools = listOf(
            PluginToolSpec(
                name = "rewrite_polite",
                description = "Rewrite a message politely, keeping the meaning and language",
                type = PluginToolSpec.TYPE_PROMPT,
                prompt = "Rewrite the following message politely and friendly. Keep the language, " +
                    "the meaning and all facts; do not add apologies that were not there. " +
                    "Reply with only the rewritten message.\n\n{text}",
                parameters = stringParams("text" to "Message to rewrite"),
            ),
            PluginToolSpec(
                name = "explain_simple",
                description = "Explain something in very simple words, step by step",
                type = PluginToolSpec.TYPE_PROMPT,
                prompt = "Explain the following in very simple words, in short steps, " +
                    "as if to a smart 12-year-old. No jargon without explaining it. " +
                    "Answer in the language of the question.\n\n{topic}",
                parameters = stringParams("topic" to "What to explain"),
            ),
        ),
    )

    val hackerNews = PluginManifest(
        id = "spark.hackernews",
        name = "Hacker News",
        version = "1.0.0",
        description = "Search Hacker News stories (Algolia index, no key)",
        author = "Spark",
        permissions = listOf(PluginManifest.PERMISSION_NETWORK),
        tools = listOf(
            PluginToolSpec(
                name = "hacker_news_search",
                description = "Searches Hacker News stories by words; returns title, link, points and comment count",
                type = PluginToolSpec.TYPE_HTTP,
                method = "GET",
                url = "https://hn.algolia.com/api/v1/search?query={query}&tags=story&hitsPerPage=8",
                responsePath = "hits",
                responseFields = listOf("title", "url", "points", "num_comments", "author", "created_at"),
                cacheTtlSeconds = 900,
                parameters = stringParams("query" to "Words to search for, for example kotlin multiplatform"),
            ),
        ),
    )

    val study = PluginManifest(
        id = "spark.study",
        name = "Study helper",
        version = "1.0.0",
        description = "Flashcards and a quick quiz from any topic or text",
        author = "Spark",
        permissions = emptyList(),
        tools = listOf(
            PluginToolSpec(
                name = "make_flashcards",
                description = "Turn a topic or text into question/answer flashcards for memorising",
                type = PluginToolSpec.TYPE_PROMPT,
                prompt = "Make 10 flashcards from the material below. Format each as " +
                    "\"Q: …\" on one line and \"A: …\" on the next, blank line between cards. " +
                    "Short questions, one fact per card, same language as the material. " +
                    "Reply with only the cards.\n\n{material}",
                parameters = stringParams("material" to "Topic or text to turn into flashcards"),
            ),
            PluginToolSpec(
                name = "quiz_me",
                description = "Ask one quiz question at a time about a topic and check the answer",
                type = PluginToolSpec.TYPE_PROMPT,
                prompt = "Quiz the user about the topic below: ask exactly ONE question, " +
                    "wait for their answer, say whether it is right and briefly why, " +
                    "then ask the next, a little harder. Start now with question 1. " +
                    "Use the language of the topic.\n\n{topic}",
                parameters = stringParams("topic" to "Topic to quiz about, for example chess openings"),
            ),
        ),
    )

    val pokemon = PluginManifest(
        id = "spark.pokemon",
        name = "Pokémon",
        version = "1.0.0",
        description = "Pokémon facts from PokéAPI (no key)",
        author = "Spark",
        permissions = listOf(PluginManifest.PERMISSION_NETWORK),
        tools = listOf(
            PluginToolSpec(
                name = "pokemon_lookup",
                description = "Height, weight, base experience and abilities of a Pokémon by English name or number",
                type = PluginToolSpec.TYPE_HTTP,
                method = "GET",
                url = "https://pokeapi.co/api/v2/pokemon/{name}",
                responseFields = listOf("id", "name", "height", "weight", "base_experience", "abilities"),
                cacheTtlSeconds = 86_400,
                parameters = stringParams("name" to "English Pokémon name in lowercase, for example pikachu, or its number"),
            ),
        ),
    )

    val all: List<PluginManifest> = listOf(github, writing, hackerNews, study, pokemon)

    fun byId(id: String): PluginManifest? = all.firstOrNull { it.id == id }

    /** The http example is on so it can be tried right away; prompt actions are opt-in. */
    fun enabledByDefault(id: String): Boolean = id == github.id
}

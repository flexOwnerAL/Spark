package dev.omma.md3agent.plugins

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A Spark plugin is one JSON manifest in a `.plugin` file
 * (the legacy `.sparkplugin` extension is accepted too):
 *
 * ```json
 * {
 *   "id": "dev.example.github",
 *   "name": "GitHub lookup",
 *   "version": "1.0.0",
 *   "description": "Repository facts for the model",
 *   "author": "Example",
 *   "permissions": ["network"],
 *   "tools": [
 *     {
 *       "name": "github_repo",
 *       "description": "Stars, language and description of a GitHub repository",
 *       "type": "http",
 *       "method": "GET",
 *       "url": "https://api.github.com/repos/{owner}/{repo}",
 *       "headers": {"Accept": "application/vnd.github+json"},
 *       "responseFields": ["full_name", "stargazers_count", "language"],
 *       "cacheTtlSeconds": 600,
 *       "parameters": {
 *         "type": "object",
 *         "properties": {
 *           "owner": {"type": "string", "description": "Repository owner"},
 *           "repo": {"type": "string", "description": "Repository name"}
 *         },
 *         "required": ["owner", "repo"]
 *       }
 *     },
 *     {
 *       "name": "rewrite_polite",
 *       "description": "Rewrite text politely",
 *       "type": "prompt",
 *       "prompt": "Rewrite this politely, keep the meaning: {text}",
 *       "parameters": {"type": "object", "properties": {"text": {"type": "string"}}, "required": ["text"]}
 *     }
 *   ]
 * }
 * ```
 *
 * A plugin never runs code. An `http` tool is a request template: `{arg}`
 * placeholders are filled from the model's arguments (URL-encoded in the
 * address, JSON-escaped in the body) and the response comes back as the tool
 * result, optionally narrowed by `responsePath` (dot path into JSON) or
 * `responseFields` (top-level keys to keep). A `prompt` tool returns its
 * filled template as an instruction for the model to follow.
 *
 * Sandbox rules enforced at install and again at run time:
 * - only declared permissions; `http` tools require `"network"`;
 * - https only, literal public host (no placeholders in the host, no
 *   localhost / private / link-local addresses), redirects re-checked;
 * - manifest ≤ 256 KB, ≤ 20 tools, response ≤ 256 KB, 10 s call timeout;
 * - placeholders must be declared parameters; no Host/Content-Length headers.
 */
@Serializable
data class PluginManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val author: String = "",
    val permissions: List<String> = emptyList(),
    val tools: List<PluginToolSpec> = emptyList(),
) {
    val needsNetwork: Boolean get() = PERMISSION_NETWORK in permissions

    companion object {
        const val PERMISSION_NETWORK = "network"
        val KNOWN_PERMISSIONS = setOf(PERMISSION_NETWORK)
        const val MAX_MANIFEST_BYTES = 256 * 1024
        const val MAX_TOOLS = 20
    }
}

@Serializable
data class PluginToolSpec(
    val name: String,
    val description: String,
    val type: String = TYPE_HTTP,
    val parameters: JsonObject = JsonObject(emptyMap()),
    // http tools
    val method: String = "GET",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val responsePath: String = "",
    val responseFields: List<String> = emptyList(),
    val cacheTtlSeconds: Long = 0,
    // prompt tools
    val prompt: String = "",
) {
    val isHttp: Boolean get() = type == TYPE_HTTP
    val isPrompt: Boolean get() = type == TYPE_PROMPT

    companion object {
        const val TYPE_HTTP = "http"
        const val TYPE_PROMPT = "prompt"
    }
}

class PluginException(message: String) : IllegalArgumentException(message)

object PluginManifests {
    private val json = Json { ignoreUnknownKeys = true }
    private val idPattern = Regex("[a-z0-9]+(\\.[a-z0-9-]+)+")
    private val toolNamePattern = Regex("[a-z][a-z0-9_]{2,63}")
    private val placeholder = Regex("\\{([a-zA-Z_][a-zA-Z0-9_]*)}")
    private val forbiddenHeaders = setOf("host", "content-length", "connection", "transfer-encoding")

    fun parse(bytes: ByteArray): PluginManifest {
        if (bytes.size > PluginManifest.MAX_MANIFEST_BYTES) {
            throw PluginException("Plugin file is larger than ${PluginManifest.MAX_MANIFEST_BYTES / 1024} KB")
        }
        val manifest = runCatching {
            json.decodeFromString(PluginManifest.serializer(), bytes.decodeToString())
        }.getOrElse { throw PluginException("Not a valid .plugin manifest: ${it.message}") }
        validate(manifest)
        return manifest
    }

    fun encode(manifest: PluginManifest): String = json.encodeToString(PluginManifest.serializer(), manifest)

    fun validate(manifest: PluginManifest) {
        if (!manifest.id.matches(idPattern) || manifest.id.length > 80) {
            throw PluginException("Plugin id \"${manifest.id}\" must look like dev.example.plugin")
        }
        if (manifest.name.isBlank() || manifest.name.length > 80) throw PluginException("Plugin name is missing or too long")
        if (!manifest.version.matches(versionPattern)) {
            throw PluginException("Plugin version \"${manifest.version}\" must look like 1.0.0")
        }
        if (manifest.description.length > 500) throw PluginException("Plugin description is too long")
        if (manifest.author.length > 80) throw PluginException("Plugin author is too long")
        if (manifest.permissions.distinct().size != manifest.permissions.size) {
            throw PluginException("Plugin permissions must not repeat")
        }
        val unknown = manifest.permissions.filter { it !in PluginManifest.KNOWN_PERMISSIONS }
        if (unknown.isNotEmpty()) throw PluginException("Unknown permissions: ${unknown.joinToString(", ")}")
        if (manifest.tools.isEmpty()) throw PluginException("Plugin declares no tools")
        if (manifest.tools.size > PluginManifest.MAX_TOOLS) {
            throw PluginException("Plugin declares more than ${PluginManifest.MAX_TOOLS} tools")
        }
        val names = manifest.tools.map { it.name }
        if (names.distinct().size != names.size) throw PluginException("Plugin tool names must be unique")
        manifest.tools.forEach { tool -> validateTool(manifest, tool) }
    }

    private fun validateTool(manifest: PluginManifest, tool: PluginToolSpec) {
        if (!tool.name.matches(toolNamePattern)) {
            throw PluginException("Tool name \"${tool.name}\" must be lowercase letters, digits and underscores")
        }
        if (tool.description.isBlank() || tool.description.length > 500) {
            throw PluginException("Tool \"${tool.name}\" needs a short description")
        }
        val declared = declaredParameters(tool)
        validateResponseShaping(tool)
        when {
            tool.isHttp -> {
                if (!manifest.needsNetwork) {
                    throw PluginException("Tool \"${tool.name}\" uses http but the plugin does not declare the \"network\" permission")
                }
                if (tool.method.uppercase() !in setOf("GET", "POST")) {
                    throw PluginException("Tool \"${tool.name}\": only GET and POST are allowed")
                }
                validateUrlTemplate(tool)
                if (tool.headers.size > MAX_HEADERS) {
                    throw PluginException("Tool \"${tool.name}\" declares more than $MAX_HEADERS headers")
                }
                tool.headers.forEach { (header, value) ->
                    if (!header.matches(headerNamePattern)) {
                        throw PluginException("Tool \"${tool.name}\": \"$header\" is not a valid header name")
                    }
                    if (header.lowercase() in forbiddenHeaders) {
                        throw PluginException("Tool \"${tool.name}\": header \"$header\" is not allowed")
                    }
                    if (value.length > MAX_HEADER_VALUE_CHARS || value.any { it == '\r' || it == '\n' }) {
                        throw PluginException("Tool \"${tool.name}\": header \"$header\" value is too long or contains a line break")
                    }
                }
                if (tool.body.length > MAX_BODY_CHARS) {
                    throw PluginException("Tool \"${tool.name}\" body template is longer than $MAX_BODY_CHARS characters")
                }
                if (tool.cacheTtlSeconds !in 0..MAX_CACHE_TTL_SECONDS) {
                    throw PluginException("Tool \"${tool.name}\": cacheTtlSeconds is out of range")
                }
                checkPlaceholders(
                    tool,
                    tool.url + "\n" + tool.body + "\n" + tool.headers.values.joinToString("\n"),
                    declared,
                )
            }
            tool.isPrompt -> {
                if (tool.prompt.isBlank() || tool.prompt.length > MAX_PROMPT_CHARS) {
                    throw PluginException("Tool \"${tool.name}\" needs a prompt template up to $MAX_PROMPT_CHARS characters")
                }
                checkPlaceholders(tool, tool.prompt, declared)
            }
            else -> throw PluginException("Tool \"${tool.name}\" has unknown type \"${tool.type}\" (http or prompt)")
        }
    }

    private fun declaredParameters(tool: PluginToolSpec): Set<String> {
        val schemaType = (tool.parameters["type"] as? JsonPrimitive)?.contentOrNull
        if (schemaType != null && schemaType != "object") {
            throw PluginException("Tool \"${tool.name}\" parameters type must be \"object\", not \"$schemaType\"")
        }
        val properties = tool.parameters["properties"] as? JsonObject
            ?: throw PluginException("Tool \"${tool.name}\" parameters must be a JSON schema with \"properties\"")
        properties.forEach { (name, schema) ->
            val property = schema as? JsonObject
                ?: throw PluginException("Tool \"${tool.name}\" parameter \"$name\" must be a schema object like {\"type\": \"string\"}")
            val type = (property["type"] as? JsonPrimitive)?.contentOrNull
            if (type != null && type !in KNOWN_PARAMETER_TYPES) {
                throw PluginException(
                    "Tool \"${tool.name}\" parameter \"$name\" has unknown type \"$type\" " +
                        "(use ${KNOWN_PARAMETER_TYPES.joinToString(", ")})",
                )
            }
        }
        val required = (tool.parameters["required"] as? JsonArray)
            ?.map { (it as? JsonPrimitive)?.contentOrNull }
        if (tool.parameters.containsKey("required") && (required == null || required.any { it == null })) {
            throw PluginException("Tool \"${tool.name}\" required must be a list of parameter names")
        }
        val requiredNames = required.orEmpty().filterNotNull()
        if (requiredNames.distinct().size != requiredNames.size) {
            throw PluginException("Tool \"${tool.name}\" required lists a parameter twice")
        }
        val missing = requiredNames.filter { it !in properties.keys }
        if (missing.isNotEmpty()) {
            throw PluginException(
                "Tool \"${tool.name}\" requires undeclared parameters: ${missing.joinToString(", ")}",
            )
        }
        return properties.keys
    }

    private fun validateResponseShaping(tool: PluginToolSpec) {
        if (tool.responsePath.isNotBlank() &&
            !tool.responsePath.split('.').all { it.matches(fieldNamePattern) }
        ) {
            throw PluginException(
                "Tool \"${tool.name}\" responsePath \"${tool.responsePath}\" must be a dot path like \"data.items\"",
            )
        }
        if (tool.responseFields.size > MAX_RESPONSE_FIELDS) {
            throw PluginException("Tool \"${tool.name}\" keeps more than $MAX_RESPONSE_FIELDS response fields")
        }
        if (tool.responseFields.distinct().size != tool.responseFields.size) {
            throw PluginException("Tool \"${tool.name}\" responseFields must not repeat")
        }
        tool.responseFields.firstOrNull { !it.matches(fieldNamePattern) }?.let { field ->
            throw PluginException("Tool \"${tool.name}\" response field \"$field\" is not a plain field name")
        }
    }

    private fun checkPlaceholders(tool: PluginToolSpec, template: String, declared: Set<String>) {
        val used = placeholder.findAll(template).map { it.groupValues[1] }.toSet()
        val undeclared = used - declared
        if (undeclared.isNotEmpty()) {
            throw PluginException("Tool \"${tool.name}\" uses undeclared parameters: ${undeclared.joinToString(", ")}")
        }
    }

    private fun validateUrlTemplate(tool: PluginToolSpec) {
        if (tool.url.isBlank()) throw PluginException("Tool \"${tool.name}\" has no url")
        // The host must be literal: a placeholder there would let the model
        // point the request at any server, not the one the user approved.
        val afterScheme = tool.url.substringAfter("://", missingDelimiterValue = "")
        val hostPart = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if ('{' in hostPart || '}' in hostPart) {
            throw PluginException("Tool \"${tool.name}\": placeholders are not allowed in the host")
        }
        val probe = placeholder.replace(tool.url, "x").toHttpUrlOrNull()
            ?: throw PluginException("Tool \"${tool.name}\" url is not a valid address")
        if (probe.scheme != "https") throw PluginException("Tool \"${tool.name}\" url must be https")
        if (probe.username.isNotEmpty() || probe.password.isNotEmpty()) {
            throw PluginException("Tool \"${tool.name}\" url must not embed a username or password")
        }
        if ('#' in tool.url) throw PluginException("Tool \"${tool.name}\" url must not contain a #fragment")
        if (!isPublicHost(probe.host)) {
            throw PluginException("Tool \"${tool.name}\" points at a local or private address (${probe.host})")
        }
    }

    /**
     * Literal-host check: names are allowed (DNS rebinding to a private
     * address is not fully preventable here), IP literals must be public.
     */
    fun isPublicHost(host: String): Boolean {
        val lower = host.lowercase().trim('[', ']')
        if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".internal") || lower.endsWith(".home")) return false
        if (':' in lower) {
            // IPv6 literal: reject loopback, link-local and unique-local.
            return !(lower == "::1" || lower.startsWith("fe8") || lower.startsWith("fe9") ||
                lower.startsWith("fea") || lower.startsWith("feb") ||
                lower.startsWith("fc") || lower.startsWith("fd"))
        }
        val parts = lower.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return !(a == 0 || a == 10 || a == 127 || (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) || (a == 169 && b == 254) || a >= 224)
        }
        return lower.contains('.')
    }

    private val versionPattern = Regex("[0-9]+(\\.[0-9]+)*(-[0-9A-Za-z.]+)?")
    private val headerNamePattern = Regex("[A-Za-z0-9-]+")
    private val fieldNamePattern = Regex("[A-Za-z0-9_-]+")
    private val KNOWN_PARAMETER_TYPES = setOf("string", "number", "integer", "boolean", "array", "object")
    private const val MAX_PROMPT_CHARS = 4_000
    private const val MAX_BODY_CHARS = 8_000
    private const val MAX_HEADERS = 10
    private const val MAX_HEADER_VALUE_CHARS = 500
    private const val MAX_RESPONSE_FIELDS = 30
    private const val MAX_CACHE_TTL_SECONDS = 24 * 60 * 60L
}

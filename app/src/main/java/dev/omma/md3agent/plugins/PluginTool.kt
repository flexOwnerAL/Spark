package dev.omma.md3agent.plugins

import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolOutcome
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * One tool from an installed plugin. Installing + enabling the plugin is the
 * user's consent for GET/prompt tools; POST tools ask first by default
 * because they can change something on the server.
 */
class PluginTool(
    private val plugin: PluginManifest,
    private val tool: PluginToolSpec,
    private val httpClients: HttpClientProvider,
) : Tool {
    override val spec = ToolSpec(
        name = tool.name,
        description = tool.description + " (plugin \"${plugin.name}\")",
        parameters = tool.parameters,
    )

    override val defaultPermission: ToolPermission
        get() = if (tool.isHttp && tool.method.equals("POST", ignoreCase = true)) ToolPermission.ASK else ToolPermission.AUTO

    override val parallelSafe: Boolean
        get() = tool.isPrompt || tool.method.equals("GET", ignoreCase = true)

    override val cacheTtlMs: Long
        get() = if (tool.isHttp && tool.method.equals("GET", ignoreCase = true)) tool.cacheTtlSeconds * 1_000 else 0

    override val timeoutMs: Long = TOOL_TIMEOUT_MS

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        // Fail before any request/prompt with a message the model can act on,
        // instead of silently filling a missing {placeholder} with "".
        val missing = requiredParameters(tool).filter { name ->
            val value = arguments[name]
            value == null || (value is JsonPrimitive && value.contentOrNull.isNullOrBlank())
        }
        if (missing.isNotEmpty()) {
            return ToolOutcome.error(
                "Plugin tool \"${tool.name}\" needs ${missing.joinToString(", ") { "'$it'" }}",
            )
        }
        return if (tool.isPrompt) {
            ToolOutcome(fillTemplate(tool.prompt, arguments, ::plainValue))
        } else {
            executeHttp(arguments)
        }
    }

    private suspend fun executeHttp(arguments: JsonObject): ToolOutcome {
        if (!plugin.needsNetwork) return ToolOutcome.error("Plugin \"${plugin.name}\" has no network permission")
        val address = fillTemplate(tool.url, arguments, ::urlValue)
        var url = address.toHttpUrlOrNull()
            ?: return ToolOutcome.error("Plugin tool \"${tool.name}\" built an invalid address")
        if (url.scheme != "https" || !PluginManifests.isPublicHost(url.host)) {
            return ToolOutcome.error("Plugin tool \"${tool.name}\" tried to reach a non-https or private address")
        }
        val method = tool.method.uppercase()
        var redirects = 0
        while (true) {
            val request = buildRequest(url, method, arguments)
            val response = httpClients.fast(CALL_TIMEOUT_MS).executeCapped(request)
            val location = response.location
            if (location == null) {
                if (response.code !in 200..299) {
                    throw HttpStatusException(response.code, response.body.take(ERROR_EXCERPT_CHARS))
                }
                return ToolOutcome(narrow(response.body))
            }
            // Redirects are followed by hand so every hop is re-checked
            // against the sandbox (https + public host) instead of trusting
            // the first address only.
            if (++redirects > MAX_REDIRECTS) return ToolOutcome.error("Plugin tool \"${tool.name}\": too many redirects")
            val next = url.resolve(location)
                ?: return ToolOutcome.error("Plugin tool \"${tool.name}\": bad redirect")
            if (next.scheme != "https" || !PluginManifests.isPublicHost(next.host)) {
                return ToolOutcome.error("Plugin tool \"${tool.name}\" tried to redirect to a non-https or private address")
            }
            url = next
        }
    }

    private fun buildRequest(url: HttpUrl, method: String, arguments: JsonObject): Request {
        val builder = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain;q=0.9, */*;q=0.5")
        tool.headers.forEach { (name, value) -> builder.header(name, fillTemplate(value, arguments, ::plainValue)) }
        if (method == "POST") {
            val contentType = tool.headers.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
                ?: "application/json; charset=utf-8"
            val body = fillTemplate(tool.body.ifBlank { "{}" }, arguments, ::bodyValue)
            builder.post(body.toRequestBody(contentType.toMediaType()))
        }
        return builder.build()
    }

    private fun narrow(body: String): String = narrowPluginResponse(tool, body)

    private fun fillTemplate(template: String, arguments: JsonObject, render: (JsonElement?) -> String): String =
        PLACEHOLDER.replace(template) { match -> render(arguments[match.groupValues[1]]) }

    private fun plainValue(element: JsonElement?): String = when (element) {
        null -> ""
        is JsonPrimitive -> element.contentOrNull ?: ""
        else -> element.toString()
    }

    private fun urlValue(element: JsonElement?): String =
        URLEncoder.encode(plainValue(element), Charsets.UTF_8.name()).replace("+", "%20")

    /** Inside a JSON body template a string value must not break out of its quotes. */
    private fun bodyValue(element: JsonElement?): String = when (element) {
        null -> ""
        is JsonPrimitive -> if (element.isString) jsonEscape(element.content) else element.content
        else -> element.toString()
    }

    private fun jsonEscape(text: String): String = buildString {
        text.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char < ' ') append("\\u%04x".format(char.code)) else append(char)
            }
        }
    }

    private companion object {
        val PLACEHOLDER = Regex("\\{([a-zA-Z_][a-zA-Z0-9_]*)}")
        const val USER_AGENT = "SparkAndroid/0.9.9 (plugin tool)"
        const val CALL_TIMEOUT_MS = 10_000L
        const val TOOL_TIMEOUT_MS = 15_000L
        const val MAX_REDIRECTS = 3
        const val MAX_RESPONSE_BYTES = 256L * 1024
        const val ERROR_EXCERPT_CHARS = 200
    }

    private data class CappedResponse(val code: Int, val body: String, val location: String?)

    /** One call, no automatic redirects, body capped at [MAX_RESPONSE_BYTES]. */
    private suspend fun okhttp3.OkHttpClient.executeCapped(request: Request): CappedResponse =
        suspendCancellableCoroutine { continuation ->
            val client = newBuilder().followRedirects(false).followSslRedirects(false).build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val outcome = runCatching {
                        response.use {
                            val source = it.body.source()
                            source.request(MAX_RESPONSE_BYTES)
                            val buffer = source.buffer
                            val bytes = minOf(buffer.size, MAX_RESPONSE_BYTES)
                            val text = buffer.readString(bytes, it.body.contentType()?.charset() ?: Charsets.UTF_8)
                            CappedResponse(
                                code = it.code,
                                body = text,
                                location = if (it.code in 300..399) it.header("Location") else null,
                            )
                        }
                    }
                    outcome.fold(
                        onSuccess = { if (continuation.isActive) continuation.resume(it) },
                        onFailure = { if (continuation.isActive) continuation.resumeWithException(it) },
                    )
                }
            })
        }
}


/** Parameter names the tool schema marks required. */
internal fun requiredParameters(tool: PluginToolSpec): List<String> =
    (tool.parameters["required"] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty()

/**
 * Applies responsePath / responseFields and caps the result size.
 * responseFields keeps those keys of an object — or of every object in an
 * array, so a list endpoint (search hits, items…) comes back as clean rows
 * instead of the service's full payload.
 */
internal fun narrowPluginResponse(tool: PluginToolSpec, body: String): String {
    val parsed = runCatching { PLUGIN_JSON.parseToJsonElement(body) }.getOrNull()
        ?: return body.take(MAX_PLUGIN_RESULT_CHARS)
    var element: JsonElement = parsed
    if (tool.responsePath.isNotBlank()) {
        for (segment in tool.responsePath.split('.')) {
            element = when (val current = element) {
                is JsonObject -> current[segment] ?: return "No \"$segment\" in the response"
                is JsonArray -> current.getOrNull(segment.toIntOrNull() ?: -1)
                    ?: return "No index \"$segment\" in the response"
                else -> return pluginElementText(current)
            }
        }
    }
    if (tool.responseFields.isNotEmpty()) {
        element = when (val current = element) {
            is JsonObject -> pickFields(current, tool.responseFields)
            is JsonArray -> JsonArray(
                current.map { item ->
                    if (item is JsonObject) pickFields(item, tool.responseFields) else item
                },
            )
            else -> current
        }
    }
    return pluginElementText(element).take(MAX_PLUGIN_RESULT_CHARS)
}

private fun pickFields(element: JsonObject, fields: List<String>): JsonObject {
    val picked = JsonObject(fields.mapNotNull { field -> element[field]?.let { field to it } }.toMap())
    return if (picked.isNotEmpty()) picked else element
}

private fun pluginElementText(element: JsonElement): String =
    if (element is JsonPrimitive) element.contentOrNull ?: element.toString()
    else PLUGIN_PRETTY_JSON.encodeToString(JsonElement.serializer(), element)

private val PLUGIN_JSON = Json { ignoreUnknownKeys = true }
private val PLUGIN_PRETTY_JSON = Json { prettyPrint = true }
private const val MAX_PLUGIN_RESULT_CHARS = 8_000

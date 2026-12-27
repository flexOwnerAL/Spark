package dev.omma.md3agent.tools

import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

interface Tool {
    val spec: ToolSpec

    val endsTurn: Boolean get() = false

    val defaultPermission: ToolPermission get() = ToolPermission.AUTO

    val timeoutMs: Long get() = DEFAULT_TOOL_TIMEOUT_MS

    /**
     * True when the tool only reads (network lookups, pure computation), so a
     * round of several calls may run it concurrently with the others.
     * Anything that mutates state, drives the phone or waits for the user
     * stays sequential and in the order the model asked for.
     */
    val parallelSafe: Boolean get() = false

    /**
     * True when the tool drives the one physical phone screen. Such tools
     * are serialized across all chats by the registry: two chats tapping
     * the same screen at once would corrupt each other's element numbers.
     */
    val exclusivePhone: Boolean get() = false

    /** How long a successful result may be reused for identical arguments; 0 disables the cache. */
    val cacheTtlMs: Long get() = 0L

    /** Extra cache discriminator for tools whose answer depends on settings, not only arguments. */
    fun cacheKey(arguments: JsonObject, settings: ToolSettings): String = arguments.toString()

    fun promptNote(settings: ToolSettings): String? = null

    suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome

    suspend fun execute(arguments: JsonObject, settings: ToolSettings, context: ToolContext): ToolOutcome = execute(arguments, settings)
}

data class ToolContext(val chatId: String)

interface ContextualTool : Tool {
    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome =
        ToolOutcome.error("This tool only works inside a chat")

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings, context: ToolContext): ToolOutcome
}

const val DEFAULT_TOOL_TIMEOUT_MS = 25_000L

data class ToolOutcome(
    val content: String,
    val isError: Boolean = false,
    val isDenied: Boolean = false,
    val attachments: List<Attachment> = emptyList(),
) {
    companion object {
        fun error(message: String) = ToolOutcome(message, isError = true)

        fun denied() = ToolOutcome("The user declined this action. Do not retry it unless they ask.", isError = true, isDenied = true)
    }
}

class ToolArgumentException(message: String) : IllegalArgumentException(message)

/**
 * Hard cap on one tool result as the model sees it. Anything longer is cut
 * with an explicit marker naming both sizes, so the model knows it is
 * looking at a prefix and can page (offset) or narrow the call instead of
 * treating the cut as the whole truth.
 */
const val MAX_TOOL_RESULT_CHARS = 32_000

fun ToolOutcome.capped(maxChars: Int = MAX_TOOL_RESULT_CHARS): ToolOutcome {
    if (content.length <= maxChars) return this
    val marker = "\n…[tool result truncated: showing first $maxChars of ${content.length} characters; " +
        "the rest was dropped. Narrow the call or page through it if the tool supports offsets.]"
    return copy(content = content.take(maxChars) + marker)
}

/** Marks a value that a tool itself shortened, for results built from pieces. */
fun truncatedNote(shownChars: Int, totalChars: Int, how: String = ""): String =
    "…[truncated: showing $shownChars of $totalChars characters${if (how.isEmpty()) "" else "; $how"}]"

fun JsonObject.requireString(name: String): String =
    optionalString(name) ?: throw ToolArgumentException("A non-empty string parameter '$name' is required")

fun JsonObject.optionalString(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

fun JsonObject.optionalInt(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull

fun JsonObject.optionalBoolean(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

fun JsonObject.optionalArray(name: String): JsonArray = this[name] as? JsonArray ?: JsonArray(emptyList())

fun objectSchema(required: List<String>, properties: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties", properties)
    putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
}

fun JsonObjectBuilder.stringProperty(name: String, description: String, maxLength: Int? = null) = putJsonObject(name) {
    put("type", "string")
    put("description", description)
    maxLength?.let { put("maxLength", it) }
}

fun JsonObjectBuilder.integerProperty(name: String, description: String, minimum: Int, maximum: Int) = putJsonObject(name) {
    put("type", "integer")
    put("description", description)
    put("minimum", minimum)
    put("maximum", maximum)
}

fun JsonObjectBuilder.booleanProperty(name: String, description: String) = putJsonObject(name) {
    put("type", "boolean")
    put("description", description)
}

fun JsonObjectBuilder.stringArrayProperty(name: String, description: String) = putJsonObject(name) {
    put("type", "array")
    put("description", description)
    putJsonObject("items") { put("type", "string") }
}

fun JsonObjectBuilder.numberProperty(name: String, description: String) = putJsonObject(name) {
    put("type", "number")
    put("description", description)
}

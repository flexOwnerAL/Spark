package dev.omma.md3agent.tools

import android.util.Log
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolCall
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.tools.system.RunPythonTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException

interface ToolSource {
    fun tools(): List<Tool>

    suspend fun awaitReady()
}

class ToolRegistry(private val builtIn: List<Tool>, private val sources: List<ToolSource> = emptyList()) {
    private val json = Json { ignoreUnknownKeys = true }
    private val builtInByName = builtIn.associateBy { it.spec.name }
    private val cache = ToolCache()

    /** One physical screen: phone-driving tools never run for two chats at once. */
    private val phoneMutex = Mutex()

    /** Built-in tool count, without MCP/plugin tools. */
    val builtInCount: Int get() = builtIn.size

    init {
        require(builtInByName.size == builtIn.size) { "Tool names must be unique" }
    }

    val all: List<Tool> get() = builtIn + connected().filter { it.spec.name !in builtInByName }

    fun specs(settings: ToolSettings): List<ToolSpec> = all.filter { permission(it, settings) != ToolPermission.OFF }.map { it.spec(settings) }

    fun permission(tool: Tool, settings: ToolSettings): ToolPermission = settings.permission(tool.spec.name, tool.defaultPermission)

    fun permission(toolName: String, settings: ToolSettings): ToolPermission =
        find(toolName)?.let { permission(it, settings) } ?: ToolPermission.OFF

    fun promptNotes(settings: ToolSettings): List<String> =
        all.filter { permission(it, settings) != ToolPermission.OFF }.mapNotNull { it.promptNote(settings) }.distinct()

    fun endsTurn(call: ToolCall): Boolean = find(call.name)?.endsTurn == true

    fun parallelSafe(call: ToolCall): Boolean = find(call.name)?.parallelSafe == true

    suspend fun run(call: ToolCall, settings: ToolSettings, context: ToolContext): ToolOutcome {
        val tool = find(call.name)?.takeIf { permission(it, settings) != ToolPermission.OFF }
            ?: return ToolOutcome.error("Tool \"${call.name}\" is not available")
        val arguments = parseArguments(call.arguments)
            ?: return ToolOutcome.error("Arguments are not a JSON object: ${call.arguments.take(ARGUMENT_PREVIEW_CHARS)}")
        val cacheKey = if (tool.cacheTtlMs > 0) "${call.name}\n${tool.cacheKey(arguments, settings)}" else null
        cacheKey?.let { cache.get(it) }?.let { return it }
        // Queueing for the phone happens outside the tool timeout: waiting
        // for another chat to finish driving is not this call hanging.
        val outcome = if (tool.exclusivePhone || (call.name == RunPythonTool.NAME && RunPythonTool.usesPhone(arguments))) {
            phoneMutex.withLock { executeCatching(tool, call, arguments, settings, context) }
        } else {
            executeCatching(tool, call, arguments, settings, context)
        }
        val capped = outcome.capped()
        cacheKey?.let { cache.put(it, capped, tool.cacheTtlMs) }
        return capped
    }

    private suspend fun executeCatching(
        tool: Tool,
        call: ToolCall,
        arguments: JsonObject,
        settings: ToolSettings,
        context: ToolContext,
    ): ToolOutcome {
        return try {
            withTimeout(tool.timeoutMs) { tool.execute(arguments, settings, context) }
        } catch (e: TimeoutCancellationException) {
            ToolOutcome.error("Tool did not respond within ${tool.timeoutMs / MS_PER_SECOND} s")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ToolArgumentException) {
            ToolOutcome.error(e.message.orEmpty())
        } catch (e: HttpStatusException) {
            ToolOutcome.error("Service responded with an error: ${e.message}")
        } catch (e: IOException) {
            ToolOutcome.error("Network error: ${e.message ?: e.javaClass.simpleName}")
        } catch (e: SerializationException) {
            ToolOutcome.error("Service returned an unexpected response: ${e.message}")
        } catch (e: IllegalStateException) {
            ToolOutcome.error(e.message ?: e.javaClass.simpleName)
        } catch (e: Exception) {
            Log.w(TAG, "Tool ${call.name} failed", e)
            ToolOutcome.error("Tool failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun awaitReady() = sources.forEach { source -> runCatching { source.awaitReady() } }

    private fun connected(): List<Tool> = sources.flatMap { source -> runCatching { source.tools() }.getOrDefault(emptyList()) }

    fun find(name: String): Tool? = builtInByName[name] ?: connected().firstOrNull { it.spec.name == name }

    private fun parseArguments(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw.ifBlank { "{}" }) as? JsonObject }.getOrNull()

    private companion object {
        const val TAG = "ToolRegistry"
        const val MS_PER_SECOND = 1_000L
        const val ARGUMENT_PREVIEW_CHARS = 200
    }
}

/** Hard cap on one tool result, so a single call cannot flood the context. */
private const val MAX_TOOL_RESULT_CHARS = 20_000

/**
 * Truncates an oversized tool result (ToolOutcome.capped did not survive
 * the upstream merge). Attachments and error/denied flags are kept; the
 * marker tells the model the output was cut and by how much.
 */
fun ToolOutcome.capped(maxChars: Int = MAX_TOOL_RESULT_CHARS): ToolOutcome =
    if (content.length <= maxChars) {
        this
    } else {
        copy(content = content.take(maxChars) + "\n…[output truncated at $maxChars of ${content.length} characters]")
    }

/** JSON-schema number property; sibling of stringProperty/integerProperty in Tool.kt. */
fun JsonObjectBuilder.numberProperty(name: String, description: String) = putJsonObject(name) {
    put("type", "number")
    put("description", description)
}

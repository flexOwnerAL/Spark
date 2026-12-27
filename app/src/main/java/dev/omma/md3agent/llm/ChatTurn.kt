package dev.omma.md3agent.llm

import dev.omma.md3agent.llm.models.ModelOutput
import dev.omma.md3agent.llm.models.ReasoningControl
import dev.omma.md3agent.llm.models.ReasoningEffort
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

data class ChatTurn(
    val role: Role,
    val content: String,
    val imageUrls: List<String> = emptyList(),
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
    val cacheBreakpoint: Boolean = false,
    val reasoning: ReasoningTrace? = null,
) {
    enum class Role(val wireName: String) { SYSTEM("system"), USER("user"), ASSISTANT("assistant"), TOOL("tool") }
}

@Serializable
data class ToolCall(val id: String, val name: String, val arguments: String, val signature: String? = null)

data class CompletionOptions(
    val reasoningEffort: ReasoningEffort? = null,
    val reasoningControl: ReasoningControl = ReasoningControl.EFFORT_FIELD,
    val output: ModelOutput = ModelOutput.TEXT,
    val explicitCaching: Boolean = false,
    val nativeImageTool: Boolean = false,
    val sessionId: String? = null,
    val longLivedPrompt: Boolean = false,
    /** Output token cap; null keeps the provider default (Anthropic still needs a number, see its wire). */
    val maxTokens: Int? = null,
    /** Sampling temperature 0..2; null keeps the provider default. */
    val temperature: Float? = null,
) {
    val clampedMaxTokens: Int? get() = maxTokens?.coerceIn(1, MAX_OUTPUT_TOKENS)
    val clampedTemperature: Float? get() = temperature?.takeIf { it.isFinite() }?.coerceIn(0f, 2f)

    companion object {
        const val MAX_OUTPUT_TOKENS = 200_000
    }
}

data class ToolSpec(val name: String, val description: String, val parameters: JsonObject)

sealed interface CompletionEvent {
    data class ContentDelta(val text: String) : CompletionEvent
    data class ReasoningDelta(val text: String) : CompletionEvent
    data class ImageOutput(val url: String) : CompletionEvent
    data class ReasoningBlockDone(val block: ReasoningBlock) : CompletionEvent
    data class ToolCallDelta(val index: Int, val id: String?, val name: String?, val arguments: String?, val signature: String? = null) : CompletionEvent
    data class Finished(val reason: String?) : CompletionEvent
    data class Usage(val usage: TokenUsage) : CompletionEvent
}

data class TokenUsage(val promptTokens: Int, val completionTokens: Int, val cachedTokens: Int = 0, val costUsd: Double? = null) {
    operator fun plus(other: TokenUsage) = TokenUsage(
        promptTokens + other.promptTokens,
        completionTokens + other.completionTokens,
        cachedTokens + other.cachedTokens,
        if (costUsd == null && other.costUsd == null) null else (costUsd ?: 0.0) + (other.costUsd ?: 0.0),
    )

    fun pricedWith(price: ModelPrice?): TokenUsage =
        if (costUsd != null || price == null) this else copy(costUsd = price.costOf(promptTokens, completionTokens, cachedTokens))
}

/**
 * Per-model price for the usage statistics, USD per million tokens.
 * Upstream 1.0.0 dropped the catalog pricing this used to come from
 * (llm.models.ModelPrice / ModelInfo.pricing), so the type lives here
 * until a price source is wired back into the model catalog; token
 * counts are stored regardless, cost stays null while unpriced.
 */
data class ModelPrice(
    val inputPerMillionUsd: Double,
    val outputPerMillionUsd: Double,
    val cachedInputPerMillionUsd: Double = inputPerMillionUsd,
) {
    fun costOf(promptTokens: Int, completionTokens: Int, cachedTokens: Int): Double {
        val cached = cachedTokens.coerceIn(0, promptTokens)
        val fresh = promptTokens - cached
        return (fresh * inputPerMillionUsd + cached * cachedInputPerMillionUsd +
            completionTokens * outputPerMillionUsd) / TOKENS_PER_MILLION
    }

    private companion object {
        const val TOKENS_PER_MILLION = 1_000_000.0
    }
}

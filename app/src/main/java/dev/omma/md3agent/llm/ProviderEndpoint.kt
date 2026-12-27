package dev.omma.md3agent.llm

import dev.omma.md3agent.data.models.ZenCatalog
import dev.omma.md3agent.data.settings.ApiFormat
import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.net.ApiKeyRotation
import dev.omma.md3agent.net.NetworkFailureKind
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

class ProviderEndpoint(private val provider: ProviderProfile) {
    private val base: HttpUrl = normalizeBase(provider.baseUrl)
        ?: throw ProviderException.InvalidConfiguration("Invalid provider address: ${provider.baseUrl}")

    fun url(path: String): HttpUrl = base.newBuilder().addPathSegments(path).build()

    fun authorizedRequest(path: String): Request.Builder = authorizedRequest(url(path))

    fun authorizedRequest(url: HttpUrl): Request.Builder {
        val builder = Request.Builder().url(url)
        val keys = provider.allApiKeys
        val auth = authHeader(provider.format)
        when {
            keys.isNotEmpty() && auth != null -> builder.header(auth.first, auth.second + keys.first())
            // OpenCode Zen free models (big-pickle, *-free) work with no key:
            // the gateway treats the literal token "public" as the anonymous
            // free-pool credential. Without any header some routes reject.
            provider.format == ApiFormat.OPENAI && isKeylessZen() ->
                builder.header("Authorization", "Bearer public")
        }
        if (provider.format == ApiFormat.ANTHROPIC) builder.header("anthropic-version", ANTHROPIC_VERSION)
        // PublicAI / Bynara sit behind Cloudflare bot checks that
        // answer 403 (error 1010) to the default OkHttp User-Agent.
        if (PresetProviders.needsBrowserUserAgent(provider.baseUrl)) {
            builder.header("User-Agent", PresetProviders.BROWSER_USER_AGENT)
        }
        provider.extraHeaders.filter { it.name.isNotBlank() }.forEach { builder.header(it.name.trim(), it.value) }
        // Multi-key providers (Agnes): hand every key to the HTTP layer,
        // which repeats the request with the next key on 401/429. A custom
        // auth header in extraHeaders wins over rotation, so skip the tag then.
        if (keys.size > 1 && auth != null &&
            provider.extraHeaders.none { it.name.trim().equals(auth.first, ignoreCase = true) }
        ) {
            builder.tag(ApiKeyRotation::class.java, ApiKeyRotation(auth.first, auth.second, keys))
        }
        return builder
    }

    private fun isKeylessZen(): Boolean =
        provider.id == ZenCatalog.PROVIDER_ID || base.host == "opencode.ai"

    private companion object {
        const val ANTHROPIC_VERSION = "2023-06-01"
        val KNOWN_ENDPOINT_SUFFIXES = listOf("/chat/completions", "/messages", "/models", "/")

        /** Auth header name to value prefix, per wire format. */
        fun authHeader(format: ApiFormat): Pair<String, String>? = when (format) {
            ApiFormat.OPENAI -> "Authorization" to "Bearer "
            ApiFormat.ANTHROPIC -> "x-api-key" to ""
            ApiFormat.GEMINI -> "x-goog-api-key" to ""
            ApiFormat.ELEVENLABS -> "xi-api-key" to ""
        }

        fun normalizeBase(raw: String): HttpUrl? {
            var trimmed = raw.trim()
            KNOWN_ENDPOINT_SUFFIXES.forEach { suffix -> trimmed = trimmed.removeSuffix(suffix) }
            return trimmed.toHttpUrlOrNull()
        }
    }
}

sealed class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidConfiguration(message: String) : ProviderException(message)

    /**
     * An HTTP (or in-stream, code 0) provider error. [retryAfterMs] carries
     * the provider's Retry-After hint when it sent one; [providerCode] is
     * the machine-readable error code/type from the body, when present.
     */
    class Http(
        val code: Int,
        message: String,
        val retryAfterMs: Long? = null,
        val providerCode: String? = null,
    ) : ProviderException(message)

    class Network(cause: Throwable, val kind: NetworkFailureKind = NetworkFailureKind.of(cause)) : ProviderException(cause.message ?: "Network error", cause)
    class MalformedResponse(message: String) : ProviderException(message)

    /** The stream ended early (dropped connection, output cap) with a partial answer. */
    class Truncated(message: String) : ProviderException(message)

    /** The provider's content filter stopped the answer; retrying as-is is pointless. */
    class Filtered(val reason: String?) : ProviderException("Blocked by the provider's content filter${reason?.let { ": $it" }.orEmpty()}")

    /** The model finished without producing any visible answer or tool call. */
    class EmptyResponse : ProviderException("The model returned an empty response")
}

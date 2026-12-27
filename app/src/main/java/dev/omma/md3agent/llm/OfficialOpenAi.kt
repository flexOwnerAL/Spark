package dev.omma.md3agent.llm

import dev.omma.md3agent.data.settings.ProviderProfile
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val OFFICIAL_OPENAI_HOST = "api.openai.com"
private const val OFFICIAL_ANTHROPIC_HOST = "api.anthropic.com"
private const val OPENROUTER_HOST = "openrouter.ai"

val ProviderProfile.isOfficialOpenAi: Boolean
    // ProviderProfile.chatGptAuth did not survive the upstream 1.0.0 merge;
    // a ChatGPT-signed-in profile points at the official host, so the host
    // check alone keeps this true for it. Re-add the auth check if the
    // field comes back.
    get() = host == OFFICIAL_OPENAI_HOST

val ProviderProfile.isOfficialAnthropic: Boolean
    get() = host == OFFICIAL_ANTHROPIC_HOST

val ProviderProfile.isOpenRouter: Boolean
    get() = host == OPENROUTER_HOST

private val ProviderProfile.host: String?
    get() = baseUrl.trim().toHttpUrlOrNull()?.host

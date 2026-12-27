package dev.omma.md3agent.data.settings

import java.net.URI

/**
 * Providers preinstalled without API keys; add your own key in the app. They are seeded once, on first launch or by a one-time migration for
 * an install that already has providers (see SettingsRepository); after that
 * they are ordinary profiles the user can edit or delete for good.
 *
 * Model lists are never hardcoded here: they always come from each provider's
 * GET /models. The only model ids below are a preference order used to pick
 * the default model out of the list the API actually returned.
 */
object PresetProviders {
    const val AGNES_ID = "preset-agnes"
    const val BYNARA_ID = "preset-bynara"
    const val PUBLIC_AI_ID = "preset-publicai"
    /** Removed preset; kept only so the migration can delete the seeded copy. */
    const val REMOVED_OPEN_ZAKO_ID = "preset-openzako"

    /** Hosts behind Cloudflare bot checks: they 403 (error 1010) without a browser User-Agent. */
    val BROWSER_USER_AGENT_HOSTS = setOf("api.publicai.co", "router.bynara.id")

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-A165F) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    /** Seeding order; also the order candidates are tried for the default model. */
    val ALL: List<ProviderProfile> = listOf(
        ProviderProfile(
            id = AGNES_ID,
            name = "Agnes",
            baseUrl = "https://api.agnes-ai.cn/v1",
            apiKey = "",
            apiKeys = emptyList(),
            format = ApiFormat.OPENAI,
        ),
        ProviderProfile(
            id = BYNARA_ID,
            name = "Bynara",
            baseUrl = "https://router.bynara.id/v1",
            apiKey = "",
            format = ApiFormat.OPENAI,
        ),
        ProviderProfile(
            id = PUBLIC_AI_ID,
            name = "PublicAI",
            baseUrl = "https://api.publicai.co/v1",
            apiKey = "",
            format = ApiFormat.OPENAI,
        ),
    )

    val HOSTS: Set<String> = ALL.mapNotNull { hostOf(it.baseUrl) }.toSet()

    fun hostOf(baseUrl: String): String? =
        runCatching { URI(baseUrl.trim()).host?.lowercase() }.getOrNull()

    fun isPresetHost(baseUrl: String): Boolean = hostOf(baseUrl) in HOSTS

    fun needsBrowserUserAgent(baseUrl: String): Boolean = hostOf(baseUrl) in BROWSER_USER_AGENT_HOSTS

    /**
     * The preset providers as they exist in [providers], in default-model
     * priority order. A provider the user added by hand for the same host
     * counts as that preset, so seeding never duplicates it and the default
     * can still be picked from it.
     */
    fun candidates(providers: List<ProviderProfile>): List<ProviderProfile> =
        ALL.mapNotNull { preset ->
            providers.firstOrNull { it.id == preset.id }
                ?: providers.firstOrNull { hostOf(it.baseUrl) == hostOf(preset.baseUrl) }
        }.distinctBy { it.id }

    /**
     * Picks the default model out of the ids [provider]'s /models returned:
     * the first preferred id that is actually in the list, otherwise the
     * fastest-looking chat model in it. Null when the list has nothing usable.
     */
    fun pickDefaultModel(provider: ProviderProfile, modelIds: List<String>): String? {
        if (modelIds.isEmpty()) return null
        val byLowercase = modelIds.associateBy { it.lowercase() }
        preferredIds(provider).firstNotNullOfOrNull { byLowercase[it.lowercase()] }?.let { return it }
        val chat = modelIds.filterNot { id -> NON_CHAT_MARKERS.any { it in id.lowercase() } }
        return chat.firstOrNull { "flash" in it.lowercase() }
            ?: chat.firstOrNull { id -> FAST_MARKERS.any { it in id.lowercase() } }
            ?: chat.firstOrNull()
    }

    private fun preferredIds(provider: ProviderProfile): List<String> = when {
        provider.id == AGNES_ID || hostOf(provider.baseUrl) == "api.agnes-ai.cn" -> listOf(
            "agnes-3.0-flash",
            "agnes-2.5-flash",
            "agnes-3.0-pro",
            "agnes-2.5-pro",
        )
        provider.id == BYNARA_ID || hostOf(provider.baseUrl) == "router.bynara.id" -> listOf(
            // Free first: the paid balance on this key is nearly empty.
            "glm-5.3-flash-free",
            "gpt-6-luna-free",
            "mistral-medium-free",
            "deepseek-v4.1-flash-fast",
            "deepseek-v4.1-flash",
            "qwen3.8-flash",
            "glm-5.3-flash",
        )
        provider.id == PUBLIC_AI_ID || hostOf(provider.baseUrl) == "api.publicai.co" -> listOf(
            "swiss-ai/apertus-8b-instruct",
            "speakleash/Bielik-11B-v3.2-Instruct",
            "aisingapore/Gemma-SEA-LION-v4-27B-IT",
            "swiss-ai/apertus-70b-instruct",
            "BSC-LT/ALIA-40b-instruct",
        )
        else -> emptyList()
    }

    /**
     * Image-generation models in a provider's /models list. They are never
     * filtered out of the catalogue or the model picker — [pickDefaultModel]
     * only skips them when choosing the default *chat* model — and the
     * generate_image tool uses this to find one when the user has not
     * picked a model explicitly.
     */
    fun imageModels(modelIds: List<String>): List<String> =
        modelIds.filter { id -> IMAGE_MARKERS.any { it in id.lowercase() } }

    fun isImageModel(modelId: String): Boolean =
        IMAGE_MARKERS.any { it in modelId.lowercase() }

    private val IMAGE_MARKERS = listOf(
        "image", "dall-e", "flux", "imagen", "seedream", "stable-diffusion",
        "sdxl", "midjourney", "ideogram", "recraft", "nano-banana", "cogview",
    )

    private val NON_CHAT_MARKERS = listOf(
        "image", "video", "embedding", "embed", "whisper", "tts", "stt", "audio",
        "veo", "kling", "seedance", "sora", "dall-e", "flux", "rerank", "moderation",
    )

    private val FAST_MARKERS = listOf("mini", "nano", "lite", "8b", "small", "fast")
}

package dev.omma.md3agent.llm

import dev.omma.md3agent.data.models.ZenCatalog
import dev.omma.md3agent.data.settings.ApiFormat
import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.net.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.security.MessageDigest

enum class ProviderUsageStatus {
    /** Real numbers came back from the provider. */
    OK,

    /** OpenCode Zen free models: no key, shared free pool, nothing to bill. */
    FREE_POOL,

    /** No API key saved for this provider. */
    NO_KEY,

    /** The provider API does not expose balance/usage for a normal key. */
    UNSUPPORTED,

    /** The request was tried and failed; [ProviderUsage.error] says why. */
    ERROR,
}

@Serializable
data class ProviderUsage(
    val status: ProviderUsageStatus,
    val balanceUsd: Double? = null,
    val usedUsd: Double? = null,
    val limitUsd: Double? = null,
    val remainingUsd: Double? = null,
    val usedUnits: Long? = null,
    val limitUnits: Long? = null,
    /** Usage statistics without a balance (Bynara /usage): requests and tokens over [usagePeriodDays]. */
    val requestsUsed: Long? = null,
    val totalTokens: Long? = null,
    val estimatedCostIdr: Double? = null,
    val usagePeriodDays: Int? = null,
    val freeTier: Boolean? = null,
    /** Machine-readable detail for the UI, e.g. "openai_key" or "rate:20/10s". */
    val note: String? = null,
    val error: String? = null,
    val fetchedAt: Long = 0L,
) {
    val isStale: Boolean get() = System.currentTimeMillis() - fetchedAt > STALE_MS

    companion object {
        const val STALE_MS = 15L * 60 * 1000
    }
}

@Serializable
private data class CachedUsage(val fingerprint: String, val usage: ProviderUsage)

/**
 * Balance/usage per provider, fail-soft: every path returns a [ProviderUsage],
 * nothing throws except cancellation, and keys are never logged or cached
 * (the cache fingerprint holds only a truncated hash of the key).
 *
 * What each API actually allows:
 * - OpenRouter: GET /auth/key (usage, limit, remaining, free tier) and
 *   GET /credits (total credits/usage; may need a management key, optional).
 * - OpenAI: GET /dashboard/billing/credit_grants exists but rejects ordinary
 *   API keys, so that becomes an honest UNSUPPORTED, not a fake zero.
 * - Other OpenAI-compatible servers: best-effort GET /usage, then the billing
 *   path; a 404 means the server simply does not expose it.
 * - ElevenLabs: GET /user/subscription (character count/limit).
 * - Anthropic and Gemini expose no balance/usage to a normal key: UNSUPPORTED.
 * - OpenCode Zen free models need no key and bill nothing: FREE_POOL.
 * - Preset providers (checked live): Bynara GET /usage returns request/token
 *   totals and an estimated cost in IDR but no balance; PublicAI, Agnes and
 *   Some providers answer 404 on /usage, /balance and /credits, so UNSUPPORTED.
 */
class ProviderUsageClient(
    private val httpClients: HttpClientProvider,
    private val cacheFile: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val cacheSerializer = MapSerializer(String.serializer(), CachedUsage.serializer())

    fun cached(provider: ProviderProfile): ProviderUsage? {
        val entry = readCache()[provider.id] ?: return null
        return entry.usage.takeIf { entry.fingerprint == fingerprint(provider) }
    }

    suspend fun fetch(provider: ProviderProfile): ProviderUsage {
        val usage = try {
            withContext(Dispatchers.IO) { fetchBlocking(provider) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderUsage(ProviderUsageStatus.ERROR, error = e.message?.take(ERROR_CHARS), fetchedAt = System.currentTimeMillis())
        }
        if (usage.status == ProviderUsageStatus.OK || usage.status == ProviderUsageStatus.ERROR) {
            writeCache(provider, usage)
        }
        return usage
    }

    private fun fetchBlocking(provider: ProviderProfile): ProviderUsage {
        val now = System.currentTimeMillis()
        val host = provider.baseUrl.trim().toHttpUrlOrNull()?.host.orEmpty()
        if (provider.id == ZenCatalog.PROVIDER_ID || host == "opencode.ai") {
            return ProviderUsage(
                ProviderUsageStatus.FREE_POOL,
                note = if (provider.apiKey.isBlank()) null else "zen_key_set",
                fetchedAt = now,
            )
        }
        if (provider.allApiKeys.isEmpty()) return ProviderUsage(ProviderUsageStatus.NO_KEY, fetchedAt = now)
        return when (provider.format) {
            ApiFormat.ANTHROPIC, ApiFormat.GEMINI ->
                ProviderUsage(ProviderUsageStatus.UNSUPPORTED, fetchedAt = now)
            ApiFormat.ELEVENLABS -> elevenLabs(provider, now)
            ApiFormat.OPENAI -> when {
                host == "openrouter.ai" -> openRouter(provider, now)
                host == "api.openai.com" -> openAiBilling(provider, now)
                host in PresetProviders.HOSTS -> presetUsage(provider, now)
                else -> genericOpenAi(provider, now)
            }
        }
    }

    private fun openRouter(provider: ProviderProfile, now: Long): ProviderUsage {
        val key = get(provider, "auth/key")
        if (key !is Reply.Ok) return errorOf(key, now)
        val data = key.body.dataObject()
        var balance: Double? = null
        var used = data?.double("usage")
        // /credits needs a management key on some accounts; treat it as a bonus.
        (get(provider, "credits") as? Reply.Ok)?.body?.dataObject()?.let { credits ->
            val total = credits.double("total_credits")
            val spent = credits.double("total_usage")
            if (total != null && spent != null) balance = total - spent
            if (used == null) used = spent
        }
        val rate = (data?.get("rate_limit") as? JsonObject)?.let { limit ->
            val requests = limit.double("requests")?.toLong()
            val interval = (limit["interval"] as? JsonPrimitive)?.contentOrNull
            if (requests != null && interval != null) "rate:$requests/$interval" else null
        }
        return ProviderUsage(
            status = ProviderUsageStatus.OK,
            balanceUsd = balance,
            usedUsd = used,
            limitUsd = data?.double("limit"),
            remainingUsd = data?.double("limit_remaining"),
            freeTier = (data?.get("is_free_tier") as? JsonPrimitive)?.booleanOrNull,
            note = rate,
            fetchedAt = now,
        )
    }

    private fun openAiBilling(provider: ProviderProfile, now: Long): ProviderUsage =
        when (val reply = get(provider, "dashboard/billing/credit_grants")) {
            is Reply.Ok -> billingUsage(reply.body, now)
                ?: ProviderUsage(ProviderUsageStatus.UNSUPPORTED, note = "openai_key", fetchedAt = now)
            is Reply.Http -> if (reply.code in listOf(401, 403, 404)) {
                ProviderUsage(ProviderUsageStatus.UNSUPPORTED, note = "openai_key", fetchedAt = now)
            } else {
                errorOf(reply, now)
            }
            is Reply.Failed -> errorOf(reply, now)
        }

    /**
     * Preset providers expose at most GET /usage (Bynara: totals, no balance);
     * /balance and /credits are 404 on all of them, so a 404 here is an honest
     * UNSUPPORTED rather than an error. Key rotation on 401/429 happens in the
     * HTTP layer, so Agnes is checked across all its keys automatically.
     */
    private fun presetUsage(provider: ProviderProfile, now: Long): ProviderUsage =
        when (val reply = get(provider, "usage")) {
            is Reply.Ok -> billingUsage(reply.body, now)?.let { usage ->
                if (usage.note == null && usage.balanceUsd == null && usage.remainingUsd == null) {
                    usage.copy(note = "no_balance")
                } else {
                    usage
                }
            } ?: ProviderUsage(ProviderUsageStatus.UNSUPPORTED, fetchedAt = now)
            is Reply.Http -> if (reply.code in listOf(404, 405, 501)) {
                ProviderUsage(ProviderUsageStatus.UNSUPPORTED, fetchedAt = now)
            } else {
                errorOf(reply, now)
            }
            is Reply.Failed -> errorOf(reply, now)
        }

    private fun genericOpenAi(provider: ProviderProfile, now: Long): ProviderUsage {
        for (path in listOf("usage", "dashboard/billing/credit_grants")) {
            when (val reply = get(provider, path)) {
                is Reply.Ok -> billingUsage(reply.body, now)?.let { return it }
                is Reply.Http -> if (reply.code !in listOf(404, 405, 501)) return errorOf(reply, now)
                is Reply.Failed -> return errorOf(reply, now)
            }
        }
        return ProviderUsage(ProviderUsageStatus.UNSUPPORTED, fetchedAt = now)
    }

    private fun elevenLabs(provider: ProviderProfile, now: Long): ProviderUsage =
        when (val reply = get(provider, "user/subscription")) {
            is Reply.Ok -> {
                val root = reply.body
                ProviderUsage(
                    status = ProviderUsageStatus.OK,
                    usedUnits = root.double("character_count")?.toLong(),
                    limitUnits = root.double("character_limit")?.toLong(),
                    note = (root["tier"] as? JsonPrimitive)?.contentOrNull?.let { "tier:$it" },
                    fetchedAt = now,
                )
            }
            else -> errorOf(reply, now)
        }

    /** Parses the common billing shapes; null when no recognisable number is present. */
    private fun billingUsage(body: JsonObject, now: Long): ProviderUsage? {
        // Bynara /usage: {"from":…,"to":…,"totals":{"requests":…,"total_tokens":…,
        // "est_cost_idr":"1084.43",…},"groups":[…]} — statistics, no balance.
        (body["totals"] as? JsonObject)?.let { totals ->
            val requests = totals.number("requests")?.toLong()
            val tokens = totals.number("total_tokens")?.toLong()
            val estimated = totals.number("est_cost_idr")
            if (requests != null || tokens != null || estimated != null) {
                return ProviderUsage(
                    status = ProviderUsageStatus.OK,
                    requestsUsed = requests,
                    totalTokens = tokens,
                    estimatedCostIdr = estimated,
                    usagePeriodDays = usagePeriodDays(body),
                    fetchedAt = now,
                )
            }
        }
        val data = body.dataObject() ?: body
        val granted = data.double("total_granted") ?: data.double("total_credits") ?: data.double("granted")
        val used = data.double("total_used") ?: data.double("total_usage") ?: data.double("usage") ?: data.double("used")
        val available = data.double("total_available") ?: data.double("balance") ?: data.double("remaining") ?: data.double("credit")
        val limit = data.double("limit") ?: data.double("quota") ?: granted
        if (used == null && available == null && limit == null) return null
        return ProviderUsage(
            status = ProviderUsageStatus.OK,
            balanceUsd = available ?: if (granted != null && used != null) granted - used else null,
            usedUsd = used,
            limitUsd = limit,
            remainingUsd = data.double("limit_remaining") ?: available,
            fetchedAt = now,
        )
    }

    private sealed interface Reply {
        data class Ok(val body: JsonObject) : Reply
        data class Http(val code: Int, val excerpt: String) : Reply
        data class Failed(val message: String) : Reply
    }

    private fun get(provider: ProviderProfile, path: String): Reply {
        val request = try {
            ProviderEndpoint(provider).authorizedRequest(path).get().build()
        } catch (e: ProviderException) {
            return Reply.Failed(e.message.orEmpty())
        }
        return try {
            httpClients.current().newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    // Never let an echoed key (any of the rotation keys) reach the UI or the cache.
                    val safe = provider.allApiKeys.fold(body) { text, key -> text.replace(key, "***") }
                    Reply.Http(response.code, safe.take(ERROR_CHARS))
                } else {
                    val parsed = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    if (parsed == null) Reply.Failed("Unexpected response format") else Reply.Ok(parsed)
                }
            }
        } catch (e: Exception) {
            Reply.Failed(e.message?.take(ERROR_CHARS) ?: "Network error")
        }
    }

    private fun errorOf(reply: Reply, now: Long): ProviderUsage = ProviderUsage(
        status = ProviderUsageStatus.ERROR,
        error = when (reply) {
            is Reply.Http -> "HTTP ${reply.code}: ${reply.excerpt}".trim()
            is Reply.Failed -> reply.message
            is Reply.Ok -> null
        },
        fetchedAt = now,
    )

    private fun JsonObject.dataObject(): JsonObject? = (this["data"] as? JsonObject) ?: this

    private fun JsonObject.double(name: String): Double? =
        (this[name] as? JsonPrimitive)?.doubleOrNull

    /** Like [double] but also accepts numbers sent as strings ("1084.43"). */
    private fun JsonObject.number(name: String): Double? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
    }

    /** Whole days between the ISO "from"/"to" instants of a usage report, if present. */
    private fun usagePeriodDays(body: JsonObject): Int? {
        val from = (body["from"] as? JsonPrimitive)?.contentOrNull ?: return null
        val to = (body["to"] as? JsonPrimitive)?.contentOrNull ?: return null
        val seconds = runCatching {
            java.time.Instant.parse(to).epochSecond - java.time.Instant.parse(from).epochSecond
        }.getOrNull() ?: return null
        return (seconds / SECONDS_PER_DAY).toInt().takeIf { it > 0 }
    }

    private fun fingerprint(provider: ProviderProfile): String {
        val keyHash = MessageDigest.getInstance("SHA-256")
            .digest(provider.allApiKeys.joinToString("\n").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "${provider.format}|${provider.baseUrl.trim()}|$keyHash"
    }

    @Synchronized
    private fun readCache(): Map<String, CachedUsage> {
        val file = cacheFile?.takeIf { it.isFile } ?: return emptyMap()
        return runCatching {
            json.decodeFromString(cacheSerializer, file.readText())
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    private fun writeCache(provider: ProviderProfile, usage: ProviderUsage) {
        val file = cacheFile ?: return
        runCatching {
            val updated = readCache() + (provider.id to CachedUsage(fingerprint(provider), usage))
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(cacheSerializer, updated))
        }
    }

    private companion object {
        const val ERROR_CHARS = 200
        const val SECONDS_PER_DAY = 24L * 60 * 60
    }
}

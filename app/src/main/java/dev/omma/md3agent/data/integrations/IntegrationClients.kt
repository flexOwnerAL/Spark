package dev.omma.md3agent.data.integrations

import android.net.Uri
import android.util.Base64
import dev.omma.md3agent.data.settings.IntegrationSettings
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.fetchText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference

private val json = Json { ignoreUnknownKeys = true }

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.objects(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
internal fun parseObject(body: String): JsonObject =
    runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        ?: throw IOException("Service returned an unexpected response")
internal fun parseArray(body: String): List<JsonObject> =
    (runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonArray)
        ?.mapNotNull { it as? JsonObject }.orEmpty()

internal const val INTEGRATION_USER_AGENT =
    "SparkAndroid/0.9.9 (https://github.com/flexOwnerAL/Spark; personal assistant app)"

/**
 * Gmail over the official REST API. Sign-in is OAuth2 + PKCE in the browser
 * with the user's own Google Cloud client id (Spark ships no client id and
 * no secret); a pasted access/refresh token works too. Access tokens are
 * refreshed automatically and the new token is persisted.
 */
class GmailClient(
    private val httpClients: HttpClientProvider,
    private val settings: SettingsRepository,
) {
    suspend fun accessToken(current: IntegrationSettings): String {
        val fresh = settings.current().tools.integrations
        val config = if (fresh.gmailConnected) fresh else current
        if (config.gmailAccessToken.isNotBlank() &&
            (config.gmailExpiresAt == 0L || config.gmailExpiresAt > System.currentTimeMillis() + EXPIRY_SKEW_MS)
        ) return config.gmailAccessToken
        if (config.gmailRefreshToken.isBlank() || config.gmailClientId.isBlank()) {
            if (config.gmailAccessToken.isNotBlank()) return config.gmailAccessToken
            throw IOException("Gmail is not connected. Connect it in Settings > Integrations.")
        }
        val form = FormBody.Builder()
            .add("client_id", config.gmailClientId)
            .add("refresh_token", config.gmailRefreshToken)
            .add("grant_type", "refresh_token")
            .apply { if (config.gmailClientSecret.isNotBlank()) add("client_secret", config.gmailClientSecret) }
            .build()
        val body = httpClients.current().fetchText(
            Request.Builder().url(TOKEN_URL).post(form).header("User-Agent", INTEGRATION_USER_AGENT).build(),
        )
        val root = parseObject(body)
        val token = root.text("access_token") ?: throw IOException("Gmail token refresh returned no access token")
        val expiresIn = (root["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600L
        settings.updateTools { tools ->
            tools.copy(
                integrations = tools.integrations.copy(
                    gmailAccessToken = token,
                    gmailExpiresAt = System.currentTimeMillis() + expiresIn * 1000,
                ),
            )
        }
        return token
    }

    suspend fun get(path: String, current: IntegrationSettings, query: Map<String, String> = emptyMap()): String {
        val url = "$API_BASE/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()
        return httpClients.current().fetchText(
            Request.Builder().url(url)
                .header("Authorization", "Bearer ${accessToken(current)}")
                .header("User-Agent", INTEGRATION_USER_AGENT)
                .build(),
        )
    }

    suspend fun send(to: String, subject: String, text: String, current: IntegrationSettings): String {
        val raw = "To: $to\r\nSubject: ${encodeHeader(subject)}\r\n" +
            "Content-Type: text/plain; charset=UTF-8\r\n\r\n$text"
        val encoded = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
        val payload = buildJsonObject { put("raw", encoded) }.toString()
        return httpClients.current().fetchText(
            Request.Builder().url("$API_BASE/users/me/messages/send")
                .post(payload.toRequestBody(JSON_MEDIA))
                .header("Authorization", "Bearer ${accessToken(current)}")
                .header("User-Agent", INTEGRATION_USER_AGENT)
                .build(),
        )
    }

    suspend fun profileEmail(current: IntegrationSettings): String =
        parseObject(get("users/me/profile", current)).text("emailAddress").orEmpty()

    private fun encodeHeader(value: String): String =
        if (value.all { it.code in 32..126 }) value
        else "=?UTF-8?B?${Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)}?="

    companion object {
        const val API_BASE = "https://gmail.googleapis.com/gmail/v1"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val REDIRECT_URI = "spark://oauth/gmail"
        const val SCOPES = "https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/gmail.send"
        private const val EXPIRY_SKEW_MS = 60_000L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

sealed interface GmailSignInStatus {
    data object Idle : GmailSignInStatus
    data object InProgress : GmailSignInStatus
    data class Failed(val message: String) : GmailSignInStatus
    data class Connected(val email: String) : GmailSignInStatus
}

/** Browser OAuth2 + PKCE for Gmail; the redirect lands in MainActivity. */
class GmailSignIn(
    private val httpClients: HttpClientProvider,
    private val settings: SettingsRepository,
    private val gmail: GmailClient,
) {
    private data class Pending(val verifier: String, val state: String, val clientId: String, val clientSecret: String)

    private val pending = AtomicReference<Pending?>(null)
    private val _status = MutableStateFlow<GmailSignInStatus>(GmailSignInStatus.Idle)
    val status: StateFlow<GmailSignInStatus> = _status.asStateFlow()

    fun begin(clientId: String, clientSecret: String): String {
        require(clientId.isNotBlank()) { "Enter your Google OAuth client id first" }
        val verifier = randomToken(64)
        val state = randomToken(24)
        pending.set(Pending(verifier, state, clientId.trim(), clientSecret.trim()))
        _status.value = GmailSignInStatus.InProgress
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return GmailClient.AUTH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId.trim())
            .addQueryParameter("redirect_uri", GmailClient.REDIRECT_URI)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", GmailClient.SCOPES)
            .addQueryParameter("access_type", "offline")
            .addQueryParameter("prompt", "consent")
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .build().toString()
    }

    fun isCallback(uri: Uri?): Boolean =
        uri?.scheme == "spark" && uri.host == "oauth" && uri.path == "/gmail"

    suspend fun complete(uri: Uri) {
        val signIn = pending.getAndSet(null) ?: return
        val failure = when {
            uri.getQueryParameter("state") != signIn.state -> "The sign-in reply does not match the request, try again"
            uri.getQueryParameter("error") != null -> uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
            uri.getQueryParameter("code") == null -> "The sign-in reply has no code"
            else -> null
        }
        if (failure != null) {
            _status.value = GmailSignInStatus.Failed(failure)
            return
        }
        try {
            val form = FormBody.Builder()
                .add("client_id", signIn.clientId)
                .add("code", uri.getQueryParameter("code").orEmpty())
                .add("code_verifier", signIn.verifier)
                .add("grant_type", "authorization_code")
                .add("redirect_uri", GmailClient.REDIRECT_URI)
                .apply { if (signIn.clientSecret.isNotBlank()) add("client_secret", signIn.clientSecret) }
                .build()
            val body = httpClients.current().fetchText(
                Request.Builder().url(GmailClient.TOKEN_URL).post(form)
                    .header("User-Agent", INTEGRATION_USER_AGENT).build(),
            )
            val root = parseObject(body)
            val access = root.text("access_token") ?: throw IOException("Google returned no access token")
            val refresh = root.text("refresh_token").orEmpty()
            val expiresIn = (root["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600L
            settings.updateTools { tools ->
                tools.copy(
                    integrations = tools.integrations.copy(
                        gmailClientId = signIn.clientId,
                        gmailClientSecret = signIn.clientSecret,
                        gmailAccessToken = access,
                        gmailRefreshToken = refresh.ifBlank { tools.integrations.gmailRefreshToken },
                        gmailExpiresAt = System.currentTimeMillis() + expiresIn * 1000,
                    ),
                )
            }
            val email = runCatching { gmail.profileEmail(settings.current().tools.integrations) }.getOrDefault("")
            if (email.isNotBlank()) {
                settings.updateTools { tools ->
                    tools.copy(integrations = tools.integrations.copy(gmailEmail = email))
                }
            }
            _status.value = GmailSignInStatus.Connected(email)
        } catch (e: Exception) {
            _status.value = GmailSignInStatus.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun randomToken(length: Int): String {
        val bytes = ByteArray(length)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING).take(length)
    }
}

/** GitHub REST API with the user's personal access token. */
class GitHubClient(private val httpClients: HttpClientProvider) {
    suspend fun get(path: String, token: String, query: Map<String, String> = emptyMap()): String {
        val url = "$API_BASE/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()
        return httpClients.current().fetchText(request(url.toString(), token).build())
    }

    suspend fun post(path: String, token: String, payload: String): String =
        httpClients.current().fetchText(
            request("$API_BASE/$path", token).post(payload.toRequestBody(JSON_MEDIA)).build(),
        )

    suspend fun login(token: String): String = parseObject(get("user", token)).text("login").orEmpty()

    private fun request(url: String, token: String): Request.Builder = Request.Builder().url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", INTEGRATION_USER_AGENT)

    companion object {
        const val API_BASE = "https://api.github.com"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

/**
 * Telegram Bot API. This is a bot the user creates with @BotFather, not
 * their personal account: the Bot API cannot read personal chats, and a
 * personal account would need MTProto with api_id/api_hash and a session.
 */
class TelegramClient(private val httpClients: HttpClientProvider) {
    suspend fun call(token: String, method: String, payload: String? = null): JsonObject {
        val request = Request.Builder().url("$API_BASE/bot$token/$method")
            .header("User-Agent", INTEGRATION_USER_AGENT)
            .apply { if (payload != null) post(payload.toRequestBody(JSON_MEDIA)) }
            .build()
        val root = parseObject(httpClients.current().fetchText(request))
        if (root.text("ok") != "true") {
            throw IOException("Telegram: ${root.text("description") ?: "request failed"}")
        }
        return root
    }

    suspend fun botUsername(token: String): String =
        (call(token, "getMe")["result"] as? JsonObject)?.text("username").orEmpty()

    companion object {
        const val API_BASE = "https://api.telegram.org"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

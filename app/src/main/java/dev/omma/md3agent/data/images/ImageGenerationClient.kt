package dev.omma.md3agent.data.images

import android.util.Base64
import dev.omma.md3agent.data.settings.ApiFormat
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.llm.ProviderEndpoint
import dev.omma.md3agent.llm.ProviderException
import dev.omma.md3agent.net.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** One generated picture, ready to store as a chat attachment. */
data class GeneratedPicture(val bytes: ByteArray, val extension: String, val revisedPrompt: String? = null) {
    override fun equals(other: Any?): Boolean =
        other is GeneratedPicture && extension == other.extension && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + extension.hashCode()
}

class ImageGenerationException(message: String) : Exception(message)

/**
 * OpenAI-compatible `POST /images/generations` against the user's current
 * provider. Image models stay in the provider catalogue like any other
 * model (nothing filters them out); this client is what actually calls
 * them. Providers without the endpoint, or without an image model, fail
 * with a plain-language [ImageGenerationException] instead of a raw HTTP
 * dump.
 */
class ImageGenerationClient(private val httpClients: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun generate(
        provider: ProviderProfile,
        modelId: String,
        prompt: String,
        count: Int = 1,
        size: String? = null,
    ): List<GeneratedPicture> = withContext(Dispatchers.IO) {
        if (provider.format != ApiFormat.OPENAI) {
            throw ImageGenerationException(
                "Провайдер «${provider.name}» не OpenAI-совместимый, генерация картинок через него недоступна. " +
                    "Выбери провайдера с форматом OpenAI и image-моделью.",
            )
        }
        val endpoint = try {
            ProviderEndpoint(provider)
        } catch (e: ProviderException) {
            throw ImageGenerationException(e.message ?: "Некорректный адрес провайдера")
        }
        // Ask for base64 first (no second download, works behind CDNs);
        // some gateways reject response_format, so retry once without it.
        var response = post(endpoint, modelId, prompt, count, size, withResponseFormat = true)
        if (response.code == HTTP_BAD_REQUEST && "response_format" in response.body.lowercase()) {
            response = post(endpoint, modelId, prompt, count, size, withResponseFormat = false)
        }
        if (!response.isSuccessful) throw failure(provider, modelId, response)
        parsePictures(response.body)
    }

    private data class RawResponse(val code: Int, val body: String) {
        val isSuccessful: Boolean get() = code in 200..299
    }

    private fun post(
        endpoint: ProviderEndpoint,
        modelId: String,
        prompt: String,
        count: Int,
        size: String?,
        withResponseFormat: Boolean,
    ): RawResponse {
        val payload = buildJsonObject {
            put("model", modelId)
            put("prompt", prompt)
            put("n", count.coerceIn(1, MAX_COUNT))
            size?.takeIf { it.isNotBlank() }?.let { put("size", it.trim()) }
            if (withResponseFormat) put("response_format", "b64_json")
        }
        val request = endpoint.authorizedRequest(IMAGES_PATH)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return try {
            httpClients.fast(CALL_TIMEOUT_MS).newCall(request).execute().use { response ->
                RawResponse(response.code, response.body.string())
            }
        } catch (e: IOException) {
            throw ImageGenerationException("Сеть недоступна или провайдер не отвечает: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun failure(provider: ProviderProfile, modelId: String, response: RawResponse): ImageGenerationException {
        val providerMessage = errorMessageOf(response.body)
        val detail = providerMessage?.let { " Ответ провайдера: $it" }.orEmpty()
        return ImageGenerationException(
            when (response.code) {
                404, 405, 501 ->
                    "Провайдер «${provider.name}» не поддерживает генерацию картинок " +
                        "(нет /images/generations). Выбери другого провайдера или image-модель.$detail"
                401, 403 ->
                    "Провайдер «${provider.name}» отклонил ключ для генерации картинок (HTTP ${response.code}).$detail"
                400, 422 ->
                    "Провайдер «${provider.name}» не принял запрос на картинку моделью «$modelId» " +
                        "(HTTP ${response.code}) — возможно, это не image-модель или размер не поддерживается.$detail"
                429 -> "Провайдер «${provider.name}» ограничил запросы (HTTP 429), попробуй позже.$detail"
                else -> "Генерация картинки не удалась: HTTP ${response.code} от «${provider.name}».$detail"
            },
        )
    }

    private fun errorMessageOf(body: String): String? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val error = root["error"]
        when (error) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
            else -> error?.jsonPrimitive?.contentOrNull ?: root["message"]?.jsonPrimitive?.contentOrNull
        }
    }.getOrNull()?.take(MAX_ERROR_CHARS)

    private fun parsePictures(body: String): List<GeneratedPicture> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrElse {
            throw ImageGenerationException("Провайдер вернул непонятный ответ вместо картинки")
        }
        val data = root["data"]?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty()
        val pictures = data.mapNotNull { entry ->
            val item = runCatching { entry.jsonObject }.getOrNull() ?: return@mapNotNull null
            val revised = item["revised_prompt"]?.jsonPrimitive?.contentOrNull
            val base64 = item["b64_json"]?.jsonPrimitive?.contentOrNull
            val url = item["url"]?.jsonPrimitive?.contentOrNull
            when {
                !base64.isNullOrBlank() -> runCatching {
                    GeneratedPicture(Base64.decode(base64, Base64.DEFAULT), "png", revised)
                }.getOrNull()
                !url.isNullOrBlank() -> download(url, revised)
                else -> null
            }
        }
        if (pictures.isEmpty()) {
            throw ImageGenerationException(
                "Провайдер ответил без картинки (пустой data) — похоже, эта модель не генерирует изображения",
            )
        }
        return pictures
    }

    private fun download(url: String, revisedPrompt: String?): GeneratedPicture? = try {
        httpClients.fast(DOWNLOAD_TIMEOUT_MS).newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val mime = response.header("Content-Type").orEmpty().substringBefore(';').lowercase()
            GeneratedPicture(response.body.bytes(), extensionOf(mime), revisedPrompt)
        }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun extensionOf(mime: String) = when (mime) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "png"
    }

    companion object {
        const val MAX_COUNT = 4
        private const val IMAGES_PATH = "images/generations"
        private const val HTTP_BAD_REQUEST = 400
        private const val CALL_TIMEOUT_MS = 180_000L
        private const val DOWNLOAD_TIMEOUT_MS = 60_000L
        private const val MAX_ERROR_CHARS = 300
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

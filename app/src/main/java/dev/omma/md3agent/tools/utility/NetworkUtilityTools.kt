package dev.omma.md3agent.tools.utility

import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.fetchText
import dev.omma.md3agent.net.fetchToFile
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolArgumentException
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.numberProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File
import java.util.UUID

class ConvertCurrencyTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = CACHE_TTL_MS
    override val timeoutMs = TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Converts money between currencies at the current exchange rate (free rates from " +
            "open.er-api.com, updated daily). Currency codes are ISO 4217: USD, EUR, RUB, GBP, CNY, JPY and so on.",
        parameters = objectSchema(required = listOf("amount", "from", "to")) {
            numberProperty("amount", "Amount to convert")
            stringProperty("from", "Currency code to convert from, for example \"USD\"")
            stringProperty("to", "Currency code to convert to, for example \"RUB\"")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val amount = (arguments["amount"] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
            ?: throw ToolArgumentException("A numeric parameter 'amount' is required")
        val from = currencyCode(arguments.requireString("from"))
        val to = currencyCode(arguments.requireString("to"))
        if (from == to) return ToolOutcome("${UtilityLogic.formatNumber(amount)} $from = ${UtilityLogic.formatNumber(amount)} $to")
        val url = "$RATES_URL/$from".toHttpUrl()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).build())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ToolOutcome.error("Exchange-rate service returned an unexpected response")
        if ((root["result"] as? JsonPrimitive)?.contentOrNull != "success") {
            return ToolOutcome.error("Exchange-rate service could not price $from (unknown currency code?)")
        }
        val rate = (root["rates"] as? JsonObject)?.get(to)?.let { (it as? JsonPrimitive)?.doubleOrNull }
            ?: return ToolOutcome.error("No rate for $to; check the currency code")
        val updated = (root["time_last_update_utc"] as? JsonPrimitive)?.contentOrNull
        val converted = amount * rate
        return ToolOutcome(
            "${UtilityLogic.formatNumber(amount)} $from = ${UtilityLogic.formatNumber(converted)} $to " +
                "(1 $from = ${UtilityLogic.formatNumber(rate)} $to" +
                (updated?.let { ", rates updated $it" } ?: "") + ")",
        )
    }

    private fun currencyCode(raw: String): String {
        val code = raw.trim().uppercase()
        if (!code.matches(Regex("[A-Z]{3}"))) {
            throw ToolArgumentException("\"$raw\" is not a 3-letter currency code like USD or RUB")
        }
        return code
    }

    companion object {
        const val NAME = "convert_currency"
        private const val CACHE_TTL_MS = 30 * 60_000L
        private const val TIMEOUT_MS = 12_000L
        private const val RATES_URL = "https://open.er-api.com/v6/latest"
    }
}

class TranslateTextTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = CACHE_TTL_MS
    override val timeoutMs = TIMEOUT_MS

    override val defaultPermission = ToolPermission.ASK

    override val spec = ToolSpec(
        name = NAME,
        description = "Machine-translates text with the free MyMemory service. The text is sent to that service, " +
            "so do not use it for secrets. Language codes: en, ru, de, fr, es, zh, ja and so on; source defaults " +
            "to auto-detection. For a short phrase you can usually translate yourself; this is for longer text " +
            "or when the user wants a machine translation.",
        parameters = objectSchema(required = listOf("text", "to")) {
            stringProperty("text", "Text to translate")
            stringProperty("to", "Target language code, for example \"ru\" or \"en\"")
            stringProperty("from", "Source language code; omit or \"auto\" to detect")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val text = arguments.requireString("text")
        if (text.length > MAX_CHARS) throw ToolArgumentException("Text is longer than $MAX_CHARS characters; translate it in parts")
        val to = languageCode(arguments.requireString("to"), "to")
        val fromRaw = arguments.optionalString("from")?.lowercase()
        val from = if (fromRaw == null || fromRaw == "auto") "autodetect" else languageCode(fromRaw, "from")
        // Chunks are independent requests; run them concurrently instead of
        // paying one round trip per ~480 characters in sequence.
        val translated = coroutineScope {
            chunksOf(text).map { chunk -> async { translateChunk(chunk, from, to) } }.awaitAll()
        }
        return ToolOutcome(translated.joinToString(" "))
    }

    private suspend fun translateChunk(chunk: String, from: String, to: String): String {
        val url = TRANSLATE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", chunk)
            .addQueryParameter("langpair", "$from|$to")
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).build())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return chunk
        val data = root["responseData"] as? JsonObject
        val translated = (data?.get("translatedText") as? JsonPrimitive)?.contentOrNull
        if (translated.isNullOrBlank() || translated.startsWith(QUOTA_MARKER)) {
            throw ToolArgumentException("Translation service refused (daily free quota may be used up); translate it yourself instead")
        }
        return translated
    }

    /** MyMemory accepts at most ~500 characters per request; split on sentence ends. */
    private fun chunksOf(text: String): List<String> {
        if (text.length <= CHUNK_CHARS) return listOf(text)
        val chunks = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > CHUNK_CHARS) {
            val window = rest.take(CHUNK_CHARS)
            val cut = maxOf(window.lastIndexOf(". "), window.lastIndexOf("! "), window.lastIndexOf("? "), window.lastIndexOf('\n'))
                .takeIf { it > CHUNK_CHARS / 2 } ?: window.lastIndexOf(' ').takeIf { it > 0 } ?: CHUNK_CHARS
            chunks += rest.take(cut + 1).trim()
            rest = rest.drop(cut + 1).trim()
        }
        if (rest.isNotEmpty()) chunks += rest
        return chunks
    }

    private fun languageCode(raw: String, field: String): String {
        val code = raw.trim().lowercase()
        if (!code.matches(Regex("[a-z]{2,3}(-[a-z]{2})?"))) {
            throw ToolArgumentException("\"$raw\" is not a language code for '$field'; use en, ru, de and so on")
        }
        return code
    }

    companion object {
        const val NAME = "translate_text"
        private const val CACHE_TTL_MS = 60 * 60_000L
        private const val TIMEOUT_MS = 30_000L
        private const val TRANSLATE_URL = "https://api.mymemory.translated.net/get"
        private const val MAX_CHARS = 5_000
        private const val CHUNK_CHARS = 480
        private const val QUOTA_MARKER = "MYMEMORY WARNING"
    }
}

class MakeQrCodeTool(
    private val httpClients: HttpClientProvider,
    private val attachments: AttachmentStore,
) : Tool {
    override val defaultPermission = ToolPermission.ASK
    override val parallelSafe = true
    override val timeoutMs = TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Makes a QR code picture for a link, Wi-Fi credentials, contact or any short text and shows " +
            "it to the user in the chat. The content is sent to the api.qrserver.com service to render it, so do " +
            "not put secrets in it.",
        parameters = objectSchema(required = listOf("content")) {
            stringProperty("content", "What the QR code contains, usually a URL")
            integerProperty("size", "Picture size in pixels, default $DEFAULT_SIZE", minimum = MIN_SIZE, maximum = MAX_SIZE)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val content = arguments.requireString("content")
        if (content.length > MAX_CONTENT_CHARS) {
            throw ToolArgumentException("Content is longer than $MAX_CONTENT_CHARS characters for a QR code")
        }
        val size = (arguments.optionalInt("size") ?: DEFAULT_SIZE).coerceIn(MIN_SIZE, MAX_SIZE)
        val url = QR_URL.toHttpUrl().newBuilder()
            .addQueryParameter("size", "${size}x$size")
            .addQueryParameter("margin", MARGIN.toString())
            .addQueryParameter("data", content)
            .build()
        val temp = File(attachments.directory, "qr-${UUID.randomUUID()}.png")
        try {
            httpClients.fast(15_000).fetchToFile(Request.Builder().url(url).build(), temp, MAX_QR_BYTES)
            val header = ByteArray(PNG_MAGIC.size).also { buffer -> temp.inputStream().use { it.read(buffer) } }
            if (!header.contentEquals(PNG_MAGIC)) {
                return ToolOutcome.error("QR service did not return a picture")
            }
            val attachment = attachments.importLocal(temp, forModel = false, name = "qr-code.png", mimeType = "image/png")
            return ToolOutcome(
                "QR code for \"$content\" is shown to the user above.",
                attachments = listOf(attachment.copy(caption = content.take(CAPTION_CHARS))),
            )
        } finally {
            temp.delete()
        }
    }

    companion object {
        const val NAME = "make_qr_code"
        private const val TIMEOUT_MS = 15_000L
        private const val QR_URL = "https://api.qrserver.com/v1/create-qr-code/"
        private const val DEFAULT_SIZE = 512
        private const val MIN_SIZE = 128
        private const val MAX_SIZE = 1024
        private const val MARGIN = 16
        private const val MAX_CONTENT_CHARS = 900
        private const val CAPTION_CHARS = 80
        private const val MAX_QR_BYTES = 4L * 1024 * 1024
        private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    }
}

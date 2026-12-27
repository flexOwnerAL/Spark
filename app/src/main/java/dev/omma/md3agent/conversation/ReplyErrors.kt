package dev.omma.md3agent.conversation

import dev.omma.md3agent.llm.ProviderException
import dev.omma.md3agent.net.NetworkFailureKind
import java.util.Locale

data class StoredNetworkError(val kind: NetworkFailureKind, val detail: String)

/**
 * How a failed reply is stored for display. Network failures keep a machine
 * prefix the UI localizes; provider failures become a human sentence in the
 * user's language (Russian or English) with the provider's own detail kept
 * short at the end, instead of a raw "HTTP 429: {...}" dump.
 */
object ReplyErrors {
    private const val NETWORK_PREFIX = "network."
    private const val SEPARATOR = ": "
    private const val DETAIL_MAX_CHARS = 200

    fun encode(failure: Exception, language: String = Locale.getDefault().language): String = when (failure) {
        is ProviderException.Network -> "$NETWORK_PREFIX${failure.kind.name.lowercase()}$SEPARATOR${detailOf(failure)}"
        is ProviderException.Http -> humanHttp(failure, language)
        is ProviderException.Filtered -> text(
            language,
            "Провайдер остановил ответ своим фильтром контента. Попробуй переформулировать запрос.",
            "The provider stopped this answer with its content filter. Try rephrasing the request.",
        )
        is ProviderException.Truncated -> text(
            language,
            "Ответ оборвался на середине. Нажми «Продолжить», чтобы дописать его.",
            "The answer was cut off mid-stream. Tap Continue to finish it.",
        )
        is ProviderException.EmptyResponse -> text(
            language,
            "Модель вернула пустой ответ. Нажми «Продолжить» или отправь запрос ещё раз.",
            "The model returned an empty response. Tap Continue or send the request again.",
        )
        is ProviderException.MalformedResponse -> text(
            language,
            "Провайдер вернул непонятный ответ. Попробуй ещё раз или смени модель.",
            "The provider returned a response the app could not read. Try again or switch models.",
        ) + detailSuffix(failure.message)
        is ProviderException.InvalidConfiguration -> text(
            language,
            "Провайдер настроен неверно. Проверь адрес и ключ в настройках.",
            "This provider is not configured correctly. Check its address and key in settings.",
        ) + detailSuffix(failure.message)
        else -> failure.message ?: failure.javaClass.simpleName
    }

    fun decodeNetwork(stored: String): StoredNetworkError? {
        if (!stored.startsWith(NETWORK_PREFIX) || SEPARATOR !in stored) return null
        val kindName = stored.removePrefix(NETWORK_PREFIX).substringBefore(SEPARATOR)
        val kind = NetworkFailureKind.entries.firstOrNull { it.name.lowercase() == kindName } ?: return null
        return StoredNetworkError(kind, stored.substringAfter(SEPARATOR))
    }

    /** The prompt no longer fits the model's context window. */
    fun isContextLimit(failure: Throwable): Boolean {
        val http = failure as? ProviderException.Http ?: return false
        val haystack = "${http.providerCode.orEmpty()} ${http.message}".lowercase()
        return CONTEXT_MARKERS.any { it in haystack }
    }

    /** A stored error text that came from a context-limit failure. */
    fun isContextLimitText(stored: String?): Boolean {
        val text = stored?.lowercase() ?: return false
        return CONTEXT_MARKERS.any { it in text } ||
            "контекст" in text && ("не помещ" in text || "слишком длин" in text) ||
            "too long for" in text && "context" in text
    }

    /** Money/quota is spent; waiting and retrying will not help. */
    fun isQuotaSpent(failure: ProviderException.Http): Boolean {
        if (failure.code == 402) return true
        val haystack = "${failure.providerCode.orEmpty()} ${failure.message}".lowercase()
        return QUOTA_MARKERS.any { it in haystack }
    }

    private fun humanHttp(failure: ProviderException.Http, language: String): String {
        val detail = detailSuffix(providerDetail(failure.message))
        val wait = failure.retryAfterMs?.takeIf { it > 0 }?.let { ms ->
            val seconds = (ms + 999) / 1_000
            text(language, " Подожди примерно $seconds с.", " Wait about $seconds s.")
        }.orEmpty()
        val base = when {
            isContextLimit(failure) -> text(
                language,
                "История чата больше не помещается в контекст модели. Сожми контекст или начни новый чат.",
                "This chat's history no longer fits the model's context window. Compact the context or start a new chat.",
            )
            failure.code == 401 -> text(
                language,
                "Провайдер отклонил ключ (401). Проверь API-ключ в настройках провайдера.",
                "The provider rejected the API key (401). Check the key in the provider settings.",
            )
            failure.code == 402 || isQuotaSpent(failure) -> text(
                language,
                "У провайдера закончился баланс или квота. Пополни баланс или смени провайдера/модель.",
                "The provider balance or quota is spent. Top it up or switch provider/model.",
            )
            failure.code == 403 -> text(
                language,
                "Провайдер запретил запрос (403). Возможно, ключ не даёт доступ к этой модели или регион заблокирован.",
                "The provider forbade this request (403). The key may not cover this model, or the region is blocked.",
            )
            failure.code == 404 -> text(
                language,
                "Провайдер не нашёл модель или адрес (404). Проверь имя модели и базовый URL.",
                "The provider could not find the model or address (404). Check the model name and base URL.",
            )
            failure.code == 429 -> text(
                language,
                "Провайдер ограничил частоту запросов (429).",
                "The provider rate-limited this request (429).",
            ) + wait
            failure.code == 408 || failure.code == 425 -> text(
                language,
                "Провайдер не дождался запроса (${failure.code}). Попробуй ещё раз.",
                "The provider timed the request out (${failure.code}). Try again.",
            )
            failure.code in 500..599 -> text(
                language,
                "Ошибка на стороне провайдера (${failure.code}). Обычно помогает повтор через минуту.",
                "The provider hit a server error (${failure.code}). Retrying in a minute usually helps.",
            )
            failure.code == 0 && isQuotaSpent(failure) -> text(
                language,
                "У провайдера закончился баланс или квота. Пополни баланс или смени провайдера/модель.",
                "The provider balance or quota is spent. Top it up or switch provider/model.",
            )
            failure.code == 0 -> text(
                language,
                "Провайдер остановил генерацию с ошибкой.",
                "The provider stopped generation with an error.",
            )
            else -> text(
                language,
                "Провайдер отклонил запрос (${failure.code}).",
                "The provider rejected this request (${failure.code}).",
            )
        }
        return base + detail
    }

    /** The provider's own wording, minus our "HTTP nnn: " framing. */
    private fun providerDetail(message: String?): String? =
        message?.replace(HTTP_PREFIX, "")?.trim()?.takeIf { it.isNotBlank() }

    private fun detailSuffix(detail: String?): String {
        val cleaned = detail?.replace(WHITESPACE, " ")?.trim()?.take(DETAIL_MAX_CHARS)?.trimEnd().orEmpty()
        return if (cleaned.isEmpty()) "" else " ($cleaned)"
    }

    private fun text(language: String, ru: String, en: String): String =
        if (language.startsWith("ru")) ru else en

    private fun detailOf(failure: ProviderException.Network): String {
        val cause = failure.cause ?: failure
        return listOfNotNull(cause.javaClass.simpleName, cause.message?.takeIf { it.isNotBlank() })
            .joinToString(SEPARATOR)
            .take(DETAIL_MAX_CHARS)
    }

    private val HTTP_PREFIX = Regex("""^HTTP \d+:\s*""")
    private val WHITESPACE = Regex("""\s+""")

    private val CONTEXT_MARKERS = listOf(
        "context_length_exceeded",
        "context length",
        "maximum context",
        "max context",
        "prompt is too long",
        "input is too long",
        "too many tokens",
        "token limit exceeded",
        "exceeds the context",
        "context window",
        "request too large",
        "payload too large",
    )

    private val QUOTA_MARKERS = listOf(
        "insufficient_quota",
        "insufficient quota",
        "insufficient balance",
        "insufficient credits",
        "out of credits",
        "billing",
        "quota exceeded",
        "exceeded your current quota",
        "payment required",
    )
}

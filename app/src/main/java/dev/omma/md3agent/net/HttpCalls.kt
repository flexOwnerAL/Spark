package dev.omma.md3agent.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.buffer
import okio.sink
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * An HTTP error whose message is safe to show the user/model: never raw
 * markup. A markup body (captcha pages, firewall HTML…) collapses to just
 * "HTTP 403"; a plain-text/JSON body keeps a short cleaned excerpt.
 */
class HttpStatusException(val code: Int, bodyExcerpt: String) : IOException(describe(code, bodyExcerpt)) {
    private companion object {
        const val MAX_DETAIL_CHARS = 80
        val tagLike = Regex("<[a-zA-Z/!][^>]*>")
        val whitespace = Regex("\\s+")

        fun describe(code: Int, bodyExcerpt: String): String {
            val body = bodyExcerpt.trim { it.isWhitespace() || it == '\uFEFF' }
            // Markup in, nothing out: stripped captcha/firewall text is
            // noise, and the raw HTML must never reach a chat or a prompt.
            if (body.isEmpty() || body.startsWith("<")) return "HTTP $code"
            val cleaned = body.replace(tagLike, " ")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace(whitespace, " ")
                .trim()
                .take(MAX_DETAIL_CHARS)
                .trimEnd()
            return if (cleaned.isEmpty()) "HTTP $code" else "HTTP $code: $cleaned"
        }
    }
}

suspend fun OkHttpClient.fetchText(
    request: Request,
    maxChars: Int = DEFAULT_MAX_CHARS,
    maxBytes: Long = READ_LIMIT_BYTES,
): String =
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val outcome = runCatching { response.use { readCapped(it, maxBytes) } }
                    outcome.fold(
                        onSuccess = { text ->
                            if (!response.isSuccessful) {
                                continuation.resumeWithException(HttpStatusException(response.code, text.take(ERROR_EXCERPT_CHARS)))
                            } else {
                                continuation.resume(text.take(maxChars))
                            }
                        },
                        onFailure = { continuation.resumeWithException(it) },
                    )
                }
            },
        )
    }

private fun readCapped(response: Response, maxBytes: Long = READ_LIMIT_BYTES): String {
    val limit = maxBytes.coerceIn(1, READ_LIMIT_BYTES)
    val source = response.body.source()
    // request() waits for the whole limit or EOF; asking only for what the
    // caller will keep avoids downloading megabytes that get thrown away.
    source.request(limit)
    val buffer = source.buffer
    val bytes = minOf(buffer.size, limit)
    return buffer.readString(bytes, response.body.contentType()?.charset() ?: Charsets.UTF_8)
}

private const val DEFAULT_MAX_CHARS = 200_000
private const val READ_LIMIT_BYTES = 2L * 1024 * 1024
private const val ERROR_EXCERPT_CHARS = 200

suspend fun OkHttpClient.fetchToFile(request: Request, target: File, maxBytes: Long = DEFAULT_MAX_FILE_BYTES): File =
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val outcome = runCatching {
                        response.use {
                            if (!it.isSuccessful) throw HttpStatusException(it.code, readCapped(it).take(ERROR_EXCERPT_CHARS))
                            val length = it.body.contentLength()
                            if (length > maxBytes) throw IOException("Response is larger than $maxBytes bytes")
                            target.sink().buffer().use { sink -> sink.writeAll(it.body.source()) }
                            target
                        }
                    }
                    outcome.fold(continuation::resume) { continuation.resumeWithException(it) }
                }
            },
        )
    }

private const val DEFAULT_MAX_FILE_BYTES = 32L * 1024 * 1024

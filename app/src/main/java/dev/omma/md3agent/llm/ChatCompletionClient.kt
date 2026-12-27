package dev.omma.md3agent.llm

import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.llm.auth.ProviderAuthorizer
import dev.omma.md3agent.llm.wire.ChatRequest
import dev.omma.md3agent.llm.wire.ChatStream
import dev.omma.md3agent.llm.wire.ChatWire
import dev.omma.md3agent.llm.wire.wireJson
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.NetworkFailureKind
import dev.omma.md3agent.net.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ChatCompletionClient(
    private val httpClients: HttpClientProvider,
    private val diagnostics: StreamDiagnostics = NoStreamDiagnostics,
    /** Refreshes expiring provider credentials (ChatGPT sign-in) before each request. */
    private val authorizer: ProviderAuthorizer = ProviderAuthorizer.None,
) {
    fun stream(
        provider: ProviderProfile,
        model: String,
        turns: List<ChatTurn>,
        tools: List<ToolSpec> = emptyList(),
        options: CompletionOptions = CompletionOptions(),
    ): Flow<CompletionEvent> = flow {
        val authorized = authorizer.authorize(provider)
        val wire = ChatWire.of(authorized.format)
        val request = wire.request(ProviderEndpoint(authorized), ChatRequest(model, turns, tools, options))
        val call = httpClients.current().newCall(request)
        val trace = StreamTrace()
        val state = StreamState()
        try {
            coroutineScope {
                // Watchdog: a stream silent for STALL_TIMEOUT_MS (not even an
                // SSE ping) is dead. Cancelling the call unblocks the
                // blocking read. After the finish event only a usage chunk
                // is still owed, so the grace shrinks and that cancel then
                // counts as a clean end instead of hanging on a kept-alive
                // connection that will never send usage.
                val watchdog = launch(Dispatchers.IO) {
                    while (true) {
                        delay(WATCHDOG_TICK_MS)
                        val limit = if (state.finished.get()) FINISH_GRACE_MS else STALL_TIMEOUT_MS
                        if (System.currentTimeMillis() - state.lastByteAt.get() > limit) {
                            state.stalled.set(true)
                            call.cancel()
                            break
                        }
                    }
                }
                try {
                    call.executeCancellable { response ->
                        if (!response.isSuccessful) throw httpError(response)
                        trace.onResponse()
                        state.touch()
                        emitServerSentEvents(response, wire.newStream(), trace, state)
                    }
                } finally {
                    watchdog.cancel()
                }
            }
        } catch (e: IOException) {
            when {
                state.finished.get() && state.stalled.get() -> Unit
                state.stalled.get() -> {
                    diagnostics.failed(trace.failure(e))
                    val kind = if (trace.responseStarted) NetworkFailureKind.STALLED else NetworkFailureKind.UNREACHABLE
                    throw ProviderException.Network(
                        SocketTimeoutException("No data from the provider for ${STALL_TIMEOUT_MS / 1_000} s"),
                        kind,
                    )
                }
                call.isCanceled() -> throw CancellationException("Stream cancelled", e)
                else -> {
                    val failure = trace.failure(e)
                    diagnostics.failed(failure)
                    throw ProviderException.Network(e, failure.kind)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private class StreamState {
        val lastByteAt = AtomicLong(System.currentTimeMillis())
        val finished = AtomicBoolean(false)
        val stalled = AtomicBoolean(false)

        fun touch() = lastByteAt.set(System.currentTimeMillis())
    }

    private suspend fun FlowCollector<CompletionEvent>.emitServerSentEvents(
        response: Response,
        stream: ChatStream,
        trace: StreamTrace,
        state: StreamState,
    ) {
        val source = response.body.source()
        var finished = false
        var usageSeen = false
        var sawDone = false
        while (!(finished && usageSeen)) {
            val line = source.readUtf8Line() ?: break
            trace.onChunk()
            state.touch()
            if (!line.startsWith(SSE_DATA_PREFIX)) continue
            val data = line.removePrefix(SSE_DATA_PREFIX).trim()
            if (data == SSE_DONE) {
                sawDone = true
                break
            }
            if (data.isEmpty()) continue
            for (event in stream.events(parseChunk(data))) {
                emit(event)
                if (event is CompletionEvent.Finished) {
                    finished = true
                    state.finished.set(true)
                    state.touch()
                }
                if (event is CompletionEvent.Usage) usageSeen = true
            }
        }
        when {
            finished -> Unit
            // [DONE] without a finish_reason is a gateway quirk, not a drop:
            // the provider explicitly terminated the stream.
            sawDone -> emit(CompletionEvent.Finished(reason = null))
            // EOF with neither finish nor [DONE] is a cut connection; it
            // must not masquerade as a completed answer.
            else -> {
                diagnostics.endedWithoutFinish(trace.timings())
                throw ProviderException.Truncated("The connection closed before the answer finished")
            }
        }
    }

    private fun parseChunk(data: String): JsonObject {
        val chunk = try {
            wireJson.parseToJsonElement(data).jsonObject
        } catch (e: SerializationException) {
            throw ProviderException.MalformedResponse("Could not parse response chunk: ${data.take(ERROR_PREVIEW_CHARS)}")
        } catch (e: IllegalArgumentException) {
            throw ProviderException.MalformedResponse("Response chunk is not a JSON object: ${data.take(ERROR_PREVIEW_CHARS)}")
        }
        chunk["error"]?.let { throw inStreamError(chunk) }
        return chunk
    }

    private fun inStreamError(chunk: JsonObject): ProviderException.Http {
        val error = chunk["error"] as? JsonObject
        return ProviderException.Http(
            code = 0,
            message = errorMessageOf(chunk.toString()),
            retryAfterMs = error?.let(::retryAfterInBody),
            providerCode = error?.let(::errorCodeOf),
        )
    }

    private fun httpError(response: Response): ProviderException.Http {
        val body = response.body.string()
        val parsed = runCatching { wireJson.parseToJsonElement(body) }.getOrNull()
        val root = (parsed as? JsonObject) ?: ((parsed as? JsonArray)?.firstOrNull() as? JsonObject)
        val error = root?.get("error") as? JsonObject
        return ProviderException.Http(
            code = response.code,
            message = "HTTP ${response.code}: ${errorMessageOf(body)}",
            retryAfterMs = retryAfterHeader(response.header(RETRY_AFTER_HEADER))
                ?: error?.let(::retryAfterInBody)
                ?: root?.let(::retryAfterInBody),
            providerCode = error?.let(::errorCodeOf),
        )
    }

    private fun errorCodeOf(error: JsonObject): String? =
        listOf("code", "type", "status").firstNotNullOfOrNull { key ->
            (error[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }

    /** Seconds (fractional allowed) under the usual retry-after spellings. */
    private fun retryAfterInBody(obj: JsonObject): Long? =
        listOf("retry_after", "retry_after_seconds", "retryAfter", "retryAfterSeconds")
            .firstNotNullOfOrNull { key -> (obj[key] as? JsonPrimitive)?.doubleOrNull }
            ?.let { (it * 1_000).toLong().coerceAtLeast(0) }

    private fun retryAfterHeader(raw: String?): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        value.toLongOrNull()?.let { return (it * 1_000).coerceAtLeast(0) }
        val at = runCatching { ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME) }.getOrNull() ?: return null
        return (at.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0)
    }

    private fun errorMessageOf(body: String): String {
        val parsed = runCatching { wireJson.parseToJsonElement(body) }.getOrNull()
        val root = (parsed as? JsonObject) ?: ((parsed as? JsonArray)?.firstOrNull() as? JsonObject)
        val message = when (val error = root?.get("error")) {
            is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> error.contentOrNull
            else -> (root?.get("message") as? JsonPrimitive)?.contentOrNull
        }
        return message ?: body.take(ERROR_PREVIEW_CHARS).ifBlank { "empty response" }
    }

    private companion object {
        const val SSE_DATA_PREFIX = "data:"
        const val SSE_DONE = "[DONE]"
        const val ERROR_PREVIEW_CHARS = 300
        const val RETRY_AFTER_HEADER = "Retry-After"
        const val STALL_TIMEOUT_MS = 120_000L
        const val FINISH_GRACE_MS = 5_000L
        const val WATCHDOG_TICK_MS = 1_000L
    }
}

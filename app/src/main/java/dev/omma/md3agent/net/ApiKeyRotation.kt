package dev.omma.md3agent.net

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Request tag carrying every key of a multi-key provider (Agnes). Set by
 * ProviderEndpoint; requests without it pass through untouched.
 */
data class ApiKeyRotation(
    val headerName: String,
    val valuePrefix: String,
    val keys: List<String>,
)

/**
 * Key rotation in the HTTP layer: when a tagged request is answered 401
 * (key rejected) or 429 (key rate-limited / out of quota), the same request
 * is repeated with the next key, until the keys run out. The failed response
 * is closed before retrying, so a streamed chat never emits partial events
 * for a key that was swapped. One-shot bodies are never replayed.
 */
class ApiKeyRotationInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val rotation = request.tag(ApiKeyRotation::class.java)
        if (rotation == null || rotation.keys.size < 2 || request.body?.isOneShot() == true) {
            return chain.proceed(request)
        }
        var response = chain.proceed(request)
        var index = 0
        while (shouldRotate(response.code) && index < rotation.keys.lastIndex) {
            index++
            response.close()
            val retry = request.newBuilder()
                .header(rotation.headerName, rotation.valuePrefix + rotation.keys[index])
                .build()
            response = chain.proceed(retry)
        }
        return response
    }

    companion object {
        fun shouldRotate(code: Int): Boolean = code == 401 || code == 429
    }
}

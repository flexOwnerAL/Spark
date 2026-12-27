package dev.omma.md3agent.net

import android.util.Log
import dev.omma.md3agent.data.settings.NetworkSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.util.concurrent.TimeUnit

class HttpClientProvider(networkSettings: Flow<NetworkSettings>, scope: CoroutineScope) {
    // One shared dispatcher + connection pool for every derived client:
    // parallel tool calls reuse warm connections instead of paying a fresh
    // TLS handshake each, and the per-host cap is raised from OkHttp's 5 so
    // a round of independent lookups is not serialised by the dispatcher.
    private val dispatcher = Dispatcher().apply {
        maxRequests = MAX_REQUESTS
        maxRequestsPerHost = MAX_REQUESTS_PER_HOST
    }
    private val connectionPool = ConnectionPool(MAX_IDLE_CONNECTIONS, KEEP_ALIVE_MINUTES, TimeUnit.MINUTES)

    private val systemClient: OkHttpClient = OkHttpClient.Builder()
        // Retries multi-key provider requests (tagged by ProviderEndpoint)
        // with the next key on 401/429; untagged requests pass through.
        .addInterceptor(ApiKeyRotationInterceptor())
        .dispatcher(dispatcher)
        .connectionPool(connectionPool)
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    val client: StateFlow<OkHttpClient> = networkSettings
        .map(::buildClient)
        .stateIn(scope, SharingStarted.Eagerly, systemClient)

    fun current(): OkHttpClient = client.value

    @Volatile
    private var fastCache: Pair<OkHttpClient, Map<Long, OkHttpClient>>? = null

    /**
     * Short-timeout client for tool lookups (search, weather, rates, …).
     * The base client's 180 s read timeout exists for LLM streaming; a tool
     * that hangs that long stalls the whole turn. Derived with newBuilder(),
     * so it shares the pool/dispatcher above and keeps DoH settings.
     * [callTimeoutMs] bounds the whole call, redirects included.
     */
    fun fast(callTimeoutMs: Long = FAST_CALL_TIMEOUT_MS): OkHttpClient {
        val base = current()
        fastCache?.takeIf { it.first === base }?.second?.get(callTimeoutMs)?.let { return it }
        val derived = base.newBuilder()
            .connectTimeout(FAST_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(FAST_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(FAST_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
            .build()
        synchronized(this) {
            val existing = fastCache?.takeIf { it.first === base }?.second.orEmpty()
            fastCache = base to (existing + (callTimeoutMs to derived))
        }
        return derived
    }

    private fun buildClient(settings: NetworkSettings): OkHttpClient {
        val baseClient = proxied(settings)
        if (!settings.dohEnabled) return baseClient
        val dohUrl = DohUrl.parse(settings.dohUrl)
        if (dohUrl == null) {
            Log.w(TAG, "DoH is enabled but '${settings.dohUrl}' is not a valid URL, using system DNS")
            return baseClient
        }
        val dns = DnsOverHttps.Builder()
            .client(baseClient)
            .url(dohUrl)
            .includeIPv6(true)
            .build()
        return baseClient.newBuilder().dns(dns).build()
    }

    private fun proxied(settings: NetworkSettings): OkHttpClient {
        if (!settings.proxyEnabled) return systemClient
        val proxy = SocksAddress.parse(settings.proxyAddress)
        if (proxy == null) {
            Log.w(TAG, "SOCKS proxy is enabled but '${settings.proxyAddress}' is not host:port, connecting directly")
            return systemClient
        }
        return systemClient.newBuilder().proxy(proxy).build()
    }

    private companion object {
        const val TAG = "HttpClientProvider"
        const val CONNECT_TIMEOUT_SECONDS = 20L
        const val READ_TIMEOUT_SECONDS = 180L
        const val WRITE_TIMEOUT_SECONDS = 60L
        const val FAST_CALL_TIMEOUT_MS = 12_000L
        const val FAST_CONNECT_TIMEOUT_SECONDS = 5L
        const val FAST_READ_TIMEOUT_SECONDS = 10L
        const val FAST_WRITE_TIMEOUT_SECONDS = 10L
        const val MAX_REQUESTS = 64
        const val MAX_REQUESTS_PER_HOST = 16
        const val MAX_IDLE_CONNECTIONS = 8
        const val KEEP_ALIVE_MINUTES = 5L
    }
}

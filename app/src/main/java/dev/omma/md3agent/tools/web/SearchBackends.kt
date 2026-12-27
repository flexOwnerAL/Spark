package dev.omma.md3agent.tools.web

import dev.omma.md3agent.data.settings.SearchBackend
import dev.omma.md3agent.data.settings.SearchSettings
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.net.fetchText
import dev.omma.md3agent.tools.ToolArgumentException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.IOException
import java.net.URLDecoder
import java.util.Base64
import java.util.Locale

@Serializable
data class SearchHit(val title: String, val url: String, val snippet: String = "")

@Serializable
data class SearchResults(val query: String, val results: List<SearchHit>)

/**
 * Web search that works without any API key, and keeps working when one
 * engine is having a bad day — or when the phone's IP makes an engine
 * answer captcha / empty / unrelated junk.
 *
 * Re-checked live with curl on 2026-12-27 on «сикс севен что это» and
 * "six seven meme what is it". What actually happened:
 * - Bing RSS/HTML with `mkt=ru-RU&cc=RU` returned 10 *unrelated* results
 *   (MSFT stock, Taiwan, Moscow plumbers) from the test IP, and nothing at
 *   all on the user's IP; `setlang=ru` returned the correct results for
 *   both queries. So Bing is tried in several locale variants
 *   (setlang → mkt/cc → no locale) and every engine answer passes a
 *   relevance filter: hits sharing no significant query token are treated
 *   as "no results" and the chain moves on instead of feeding junk to
 *   the model.
 * - DuckDuckGo HTML POST worked once, Lite answered the "anomaly"
 *   captcha (202); both captcha on the user's IP. Kept, after Bing.
 * - Public SearXNG: 16 of 17 instances captcha/429/dead, but
 *   searxng.world answered clean JSON for both queries. MWMBL's keyless
 *   API (api.mwmbl.org) also answered both. Bing News RSS answered both
 *   with relevant items. These three plus Wikipedia run in parallel.
 * - Wikipedia *opensearch* is prefix-only and returned [] for both
 *   queries — that was the old last resort, hence empty searches. The
 *   REST full-text search (`/w/rest.php/v1/search/page`) returned the
 *   «6-7» article first for both queries, in ru and en. It is the main
 *   encyclopedia fallback now; opensearch (simplified query) stays after.
 * - Wikidata wbsearchentities, HN Algolia, GitHub repo search and
 *   StackExchange search are keyless and answer, but only help some
 *   queries; they sit late in the chain, relevance-filtered.
 * - Last resort, so a search is practically never empty: search
 *   suggestions (Bing osjson / Google suggest / DDG autocomplete all
 *   answered both queries) returned as "related search" hits the model
 *   can re-run.
 * Checked and NOT usable keyless (captcha/403/402/JS shell/dead):
 * Yahoo, Brave HTML, Mojeek (timeout/403), Qwant API (403) and HTML
 * (JS shell), Swisscows (JS shell; API 402), Presearch, Yandex
 * (showcaptcha), Google HTML (429) and Google News RSS (503),
 * Startpage, Ecosia, Marginalia (JS shell; old UI English-only),
 * Wiby (empty), Mail.ru/Rambler (JS shell/captcha), MetaGer, Lycos,
 * Yep, AOL, Reddit JSON (403/429), OpenAlex/Semantic Scholar (429 on
 * shared IPs, scholarly only), arXiv/Crossref (answer, but scholarly
 * junk for general queries), Common Crawl (URL index, no full text).
 *
 * A configured backend (SearXNG / Brave API / custom) is tried first and
 * the keyless chain is the fallback, so search does not die just because
 * a key expired or an instance went down. The whole chain is
 * deadline-bounded and successful answers are cached briefly.
 */
class WebSearcher(private val httpClients: HttpClientProvider, private val locale: () -> Locale = Locale::getDefault) {
    private val json = Json { ignoreUnknownKeys = true }

    private data class CacheEntry(val hits: List<SearchHit>, val expiresAtMs: Long)
    private val cache = LinkedHashMap<String, CacheEntry>()

    suspend fun search(query: String, count: Int, settings: SearchSettings): List<SearchHit> {
        val hits = if (settings.backend == SearchBackend.HTML_SCRAPE) {
            keylessChain(query, count)
        } else {
            val configured = runCatching {
                when (settings.backend) {
                    SearchBackend.SEARXNG -> searxng(query, settings)
                    SearchBackend.BRAVE_API -> braveApi(query, settings)
                    SearchBackend.CUSTOM -> customApi(query, count, settings)
                    SearchBackend.HTML_SCRAPE -> emptyList()
                }
            }
            val configuredHits = configured.getOrElse { failure ->
                if (failure is CancellationException) throw failure
                emptyList()
            }
            if (configuredHits.isNotEmpty()) {
                configuredHits
            } else {
                val fallback = runCatching { keylessChain(query, count) }
                fallback.getOrElse { chainFailure ->
                    if (chainFailure is CancellationException) throw chainFailure
                    // Surface the configured backend's own error: it is the one
                    // the user can fix in settings.
                    configured.exceptionOrNull()?.let { throw it }
                    throw chainFailure
                }
            }
        }
        return hits.distinctBy { it.url }.take(count)
    }


    /**
     * Tries engines in order; first strong (relevant) answer wins. A weak
     * answer (1-2 relevant hits among junk) is remembered and returned
     * only if nothing better shows up, before the suggestions last resort.
     */
    private suspend fun keylessChain(query: String, count: Int): List<SearchHit> {
        val cacheKey = "${locale().toLanguageTag()}\n$count\n${query.trim().lowercase()}"
        synchronized(cache) {
            cache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.hits }
        }
        val deadlineNs = System.nanoTime() + CHAIN_BUDGET_MS * 1_000_000L
        val failures = mutableListOf<String>()
        var weak: List<SearchHit> = emptyList()

        fun remainingMs(): Long = (deadlineNs - System.nanoTime()) / 1_000_000L

        fun evaluate(name: String, hits: List<SearchHit>, relevance: Boolean): List<SearchHit>? {
            if (hits.isEmpty()) {
                failures += "$name: no results"
                return null
            }
            if (!relevance) return hits
            val relevant = SearchRelevance.filter(query, hits)
            return when {
                relevant.isEmpty() -> {
                    failures += "$name: unrelated results"
                    null
                }
                relevant.size == hits.size || relevant.size >= MIN_STRONG_HITS -> relevant
                else -> {
                    if (weak.isEmpty()) weak = relevant
                    failures += "$name: only ${relevant.size} relevant"
                    null
                }
            }
        }

        suspend fun attempt(
            name: String,
            relevance: Boolean = true,
            retry: Boolean = false,
            block: suspend (timeoutMs: Long) -> List<SearchHit>,
        ): List<SearchHit>? {
            if (remainingMs() < MIN_ATTEMPT_MS) {
                failures += "$name: skipped (time budget)"
                return null
            }
            var lastFailure: Exception? = null
            repeat(if (retry) 2 else 1) { round ->
                if (round > 0) delay(RETRY_DELAY_MS)
                try {
                    val timeout = minOf(ATTEMPT_TIMEOUT_MS, remainingMs()).coerceAtLeast(MIN_ATTEMPT_MS)
                    return evaluate(name, block(timeout), relevance)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastFailure = e
                    val retryable = e is IOException && !(e is HttpStatusException && e.code in 400..499)
                    if (!retryable) return@repeat
                }
            }
            failures += "$name: ${shortFailure(lastFailure ?: IllegalStateException("failed"))}"
            return null
        }

        fun finish(hits: List<SearchHit>): List<SearchHit> {
            synchronized(cache) {
                cache[cacheKey] = CacheEntry(hits, System.currentTimeMillis() + CACHE_TTL_MS)
                while (cache.size > CACHE_MAX_ENTRIES) cache.remove(cache.keys.first())
            }
            return hits
        }

        // 1. Bing RSS in locale variants: which variant works depends on
        //    the IP's geography, and a wrong one answers empty or junk
        //    (caught by the relevance filter), so try them all.
        for (variant in BingLocale.entries) {
            attempt("Bing RSS ($variant)") { timeout -> bingRss(query, count, variant, timeout) }
                ?.let { return finish(it) }
        }
        // 2. Bing HTML (desktop UA: mobile markup has no b_algo blocks).
        for (variant in listOf(BingLocale.SETLANG, BingLocale.MARKET)) {
            attempt("Bing HTML ($variant)") { timeout -> bingHtml(query, count, variant, timeout) }
                ?.let { return finish(it) }
        }
        // 3. DuckDuckGo: HTML first (Lite captchas more often).
        attempt("DDG") { timeout -> duckDuckGoHtml(query, timeout) }?.let { return finish(it) }
        attempt("DDG Lite") { timeout -> duckDuckGoLite(query, timeout) }?.let { return finish(it) }

        // 4. Reliable keyless fallbacks in parallel; priority order wins.
        val parallel: List<Triple<String, Boolean, suspend (Long) -> List<SearchHit>>> = listOf(
            Triple("SearXNG", true) { timeout: Long -> publicSearxng(query, timeout) },
            Triple("MWMBL", true) { timeout: Long -> mwmbl(query, timeout) },
            Triple("Wikipedia", false) { timeout: Long ->
                wikipediaRestSearch(query, count, SearchLanguage.wikipediaLanguage(locale()), timeout)
            },
            Triple("Wikipedia EN", false) { timeout: Long ->
                if (SearchLanguage.wikipediaLanguage(locale()) == "en") emptyList()
                else wikipediaRestSearch(query, count, "en", timeout)
            },
            Triple("Bing News", true) { timeout: Long -> bingNewsRss(query, timeout) },
        )
        if (remainingMs() >= MIN_ATTEMPT_MS) {
            val timeout = minOf(ATTEMPT_TIMEOUT_MS, remainingMs()).coerceAtLeast(MIN_ATTEMPT_MS)
            val outcomes = supervisorScope {
                parallel.map { (name, _, block) ->
                    async {
                        name to runCatching { block(timeout) }
                    }
                }.map { it.await() }
            }
            for ((index, outcome) in outcomes.withIndex()) {
                val (name, result) = outcome
                val failure = result.exceptionOrNull()
                if (failure is CancellationException) throw failure
                if (failure != null) {
                    failures += "$name: ${shortFailure(failure as? Exception ?: IllegalStateException(failure.message))}"
                    continue
                }
                evaluate(name, result.getOrDefault(emptyList()), parallel[index].second)
                    ?.let { return finish(it) }
            }
        }

        // 5. Encyclopedia APIs with the filler words stripped: opensearch
        //    and Wikidata are title/prefix search and choke on «что это».
        val simplified = SearchQueryText.simplified(query)
        if (simplified != query) {
            val language = SearchLanguage.wikipediaLanguage(locale())
            attempt("Wikipedia (short)", relevance = false, retry = true) { timeout ->
                wikipediaRestSearch(simplified, count, language, timeout)
            }?.let { return finish(it) }
            if (language != "en") {
                attempt("Wikipedia EN (short)", relevance = false, retry = true) { timeout ->
                    wikipediaRestSearch(simplified, count, "en", timeout)
                }?.let { return finish(it) }
            }
        }
        attempt("Wikipedia titles", relevance = false, retry = true) { timeout ->
            wikipediaOpenSearch(simplified, count, SearchLanguage.wikipediaLanguage(locale()), timeout)
        }?.let { return finish(it) }
        if (SearchLanguage.wikipediaLanguage(locale()) != "en") {
            attempt("Wikipedia EN titles", relevance = false, retry = true) { timeout ->
                wikipediaOpenSearch(simplified, count, "en", timeout)
            }?.let { return finish(it) }
        }
        attempt("Wikidata", relevance = false, retry = true) { timeout ->
            wikidata(simplified, count, SearchLanguage.wikipediaLanguage(locale()), timeout)
        }?.let { return finish(it) }

        // 6. Topical keyless APIs: great for tech queries, junk otherwise,
        //    hence late and relevance-filtered.
        attempt("Hacker News", retry = true) { timeout -> hackerNews(query, count, timeout) }
            ?.let { return finish(it) }
        if (SearchQueryText.hasLatinToken(query)) {
            attempt("GitHub", retry = true) { timeout -> githubRepos(query, count, timeout) }
                ?.let { return finish(it) }
            attempt("StackExchange", retry = true) { timeout -> stackExchange(query, count, timeout) }
                ?.let { return finish(it) }
        }

        // 7. A weak-but-relevant answer beats suggestions.
        if (weak.isNotEmpty()) return finish(weak)

        // 8. Suggestions: practically always answer, so the model gets
        //    concrete rewordings instead of an empty error.
        for ((name, block) in listOf<Pair<String, suspend (Long) -> List<String>>>(
            "Bing suggestions" to { timeout -> suggestions(BING_SUGGEST_URL, "query", query, timeout) },
            "Google suggestions" to { timeout -> suggestions(GOOGLE_SUGGEST_URL, "q", query, timeout) },
            "DDG suggestions" to { timeout -> suggestions(DDG_SUGGEST_URL, "q", query, timeout) },
        )) {
            val found = try {
                block(minOf(ATTEMPT_TIMEOUT_MS, remainingMs().coerceAtLeast(MIN_ATTEMPT_MS)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures += "$name: ${shortFailure(e)}"
                emptyList()
            }
            val hits = SearchSuggestions.hits(query, found)
            if (hits.isNotEmpty()) return finish(hits)
            if (found.isEmpty()) failures += "$name: no results"
        }

        throw IllegalStateException("Web search is unavailable right now (${failures.joinToString("; ")})")
    }

    /** One short line per failed engine, whatever the exception carried. */
    private fun shortFailure(e: Exception): String =
        (e.message ?: e.javaClass.simpleName).replace(Regex("\\s+"), " ").trim()
            .take(MAX_FAILURE_CHARS).trimEnd().ifEmpty { e.javaClass.simpleName }

    private enum class BingLocale { SETLANG, MARKET, NONE }

    private fun bingUrl(query: String, count: Int, rss: Boolean, variant: BingLocale, news: Boolean = false): HttpUrl {
        val locale = locale()
        val base = if (news) BING_NEWS_URL else BING_SEARCH_URL
        return base.toHttpUrl().newBuilder()
            .apply { if (rss) addQueryParameter("format", "rss") }
            .addQueryParameter("q", query)
            .apply { if (!news) addQueryParameter("count", count.coerceAtLeast(MIN_BING_COUNT).toString()) }
            .apply {
                when (variant) {
                    // setlang first: from IPs where mkt answers junk/empty
                    // (the user's, and the 2026-12-27 test IP) setlang
                    // returned the correct feed for ru and en queries.
                    BingLocale.SETLANG -> addQueryParameter("setlang", locale.language.ifEmpty { "en" })
                    BingLocale.MARKET -> {
                        SearchLanguage.bingMarket(locale)?.let { addQueryParameter("mkt", it) }
                        SearchLanguage.bingCountry(locale)?.let { addQueryParameter("cc", it) }
                    }
                    BingLocale.NONE -> Unit
                }
            }
            .build()
    }

    private suspend fun bingRss(query: String, count: Int, variant: BingLocale, timeoutMs: Long): List<SearchHit> {
        val xml = httpClients.fast(timeoutMs)
            .fetchText(browserRequest(bingUrl(query, count, rss = true, variant), DESKTOP_USER_AGENT), maxBytes = RSS_MAX_BYTES)
        return BingRss.parse(xml)
    }

    private suspend fun bingNewsRss(query: String, timeoutMs: Long): List<SearchHit> {
        val xml = httpClients.fast(timeoutMs)
            .fetchText(browserRequest(bingUrl(query, 10, rss = true, BingLocale.SETLANG, news = true), DESKTOP_USER_AGENT), maxBytes = RSS_MAX_BYTES)
        return BingRss.parse(xml)
    }

    private suspend fun bingHtml(query: String, count: Int, variant: BingLocale, timeoutMs: Long): List<SearchHit> {
        // Desktop UA is load-bearing: Bing's mobile markup has no b_algo.
        val html = httpClients.fast(timeoutMs)
            .fetchText(browserRequest(bingUrl(query, count, rss = false, variant), DESKTOP_USER_AGENT), maxBytes = HTML_MAX_BYTES)
        return BingHtml.parse(html)
    }

    private suspend fun publicSearxng(query: String, timeoutMs: Long): List<SearchHit> {
        val url = PUBLIC_SEARXNG_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("language", locale().toLanguageTag())
            .build()
        val body = httpClients.fast(timeoutMs)
            .fetchText(browserRequest(url, DESKTOP_USER_AGENT), maxBytes = HTML_MAX_BYTES)
        return SearxngJson.parse(body)
    }

    private suspend fun mwmbl(query: String, timeoutMs: Long): List<SearchHit> {
        val url = MWMBL_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("s", query)
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = RSS_MAX_BYTES)
        return MwmblSearch.parse(body)
    }

    private suspend fun wikipediaRestSearch(query: String, count: Int, language: String, timeoutMs: Long): List<SearchHit> {
        val url = "https://$language.wikipedia.org/w/rest.php/v1/search/page".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", count.coerceIn(1, MAX_API_RESULTS).toString())
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = RSS_MAX_BYTES)
        return WikipediaRestSearch.parse(body, language)
    }

    private suspend fun wikipediaOpenSearch(query: String, count: Int, language: String, timeoutMs: Long): List<SearchHit> {
        val url = "https://$language.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "opensearch")
            .addQueryParameter("search", query)
            .addQueryParameter("limit", count.coerceIn(1, MAX_API_RESULTS).toString())
            .addQueryParameter("namespace", "0")
            .addQueryParameter("format", "json")
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = RSS_MAX_BYTES)
        return WikipediaOpenSearch.parse(body)
    }

    private suspend fun wikidata(query: String, count: Int, language: String, timeoutMs: Long): List<SearchHit> {
        val url = WIKIDATA_API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("action", "wbsearchentities")
            .addQueryParameter("search", query)
            .addQueryParameter("language", language)
            .addQueryParameter("uselang", language)
            .addQueryParameter("limit", count.coerceIn(1, MAX_API_RESULTS).toString())
            .addQueryParameter("format", "json")
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = RSS_MAX_BYTES)
        return WikidataSearch.parse(body)
    }

    private suspend fun hackerNews(query: String, count: Int, timeoutMs: Long): List<SearchHit> {
        val url = HN_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("hitsPerPage", count.coerceIn(1, MAX_API_RESULTS).toString())
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = HTML_MAX_BYTES)
        return HackerNewsSearch.parse(body)
    }

    private suspend fun githubRepos(query: String, count: Int, timeoutMs: Long): List<SearchHit> {
        val url = GITHUB_REPO_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("per_page", count.coerceIn(1, MAX_API_RESULTS).toString())
            .build()
        val request = Request.Builder().url(url)
            .header("User-Agent", API_USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(request, maxBytes = HTML_MAX_BYTES)
        return GitHubRepoSearch.parse(body)
    }

    private suspend fun stackExchange(query: String, count: Int, timeoutMs: Long): List<SearchHit> {
        val site = if (SearchQueryText.hasCyrillic(query)) "ru.stackoverflow" else "stackoverflow"
        val url = STACKEXCHANGE_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("order", "desc")
            .addQueryParameter("sort", "relevance")
            .addQueryParameter("q", query)
            .addQueryParameter("site", site)
            .addQueryParameter("pagesize", count.coerceIn(1, MAX_API_RESULTS).toString())
            .build()
        val body = httpClients.fast(timeoutMs).fetchText(apiRequest(url), maxBytes = RSS_MAX_BYTES)
        return StackExchangeSearch.parse(body)
    }

    private suspend fun suggestions(base: String, parameter: String, query: String, timeoutMs: Long): List<String> {
        val url = base.toHttpUrl().newBuilder()
            .addQueryParameter(parameter, query)
            .apply { if (base == GOOGLE_SUGGEST_URL) addQueryParameter("client", "firefox") }
            .apply { if (base == DDG_SUGGEST_URL) addQueryParameter("type", "list") }
            .build()
        val body = httpClients.fast(timeoutMs)
            .fetchText(browserRequest(url, DESKTOP_USER_AGENT), maxBytes = RSS_MAX_BYTES)
        return SearchSuggestions.parse(body)
    }

    private suspend fun duckDuckGoLite(query: String, timeoutMs: Long): List<SearchHit> {
        val request = Request.Builder()
            .url(DDG_LITE_URL)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", acceptLanguage())
            .post(FormBody.Builder().add("q", query).apply { SearchLanguage.duckDuckGoRegion(locale())?.let { add("kl", it) } }.build())
            .build()
        val html = httpClients.fast(timeoutMs).fetchText(request, maxBytes = HTML_MAX_BYTES)
        if (isDuckDuckGoCaptcha(html)) throw IllegalStateException("captcha")
        return DuckDuckGoLite.parse(html)
    }

    private suspend fun duckDuckGoHtml(query: String, timeoutMs: Long): List<SearchHit> {
        val request = Request.Builder()
            .url(DDG_HTML_URL)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", acceptLanguage())
            .post(FormBody.Builder().add("q", query).apply { SearchLanguage.duckDuckGoRegion(locale())?.let { add("kl", it) } }.build())
            .build()
        val html = httpClients.fast(timeoutMs).fetchText(request, maxBytes = HTML_MAX_BYTES)
        if (isDuckDuckGoCaptcha(html)) throw IllegalStateException("captcha")
        return DuckDuckGoHtml.parse(html)
    }

    private fun isDuckDuckGoCaptcha(html: String): Boolean =
        html.contains("anomaly-modal", ignoreCase = true) || html.contains("bots use DuckDuckGo", ignoreCase = true)

    private fun browserRequest(url: HttpUrl, userAgent: String): Request = Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept-Language", acceptLanguage())
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .build()

    /** Descriptive UA for keyless APIs (Wikimedia policy asks for one). */
    private fun apiRequest(url: HttpUrl): Request = Request.Builder()
        .url(url)
        .header("User-Agent", API_USER_AGENT)
        .header("Accept", "application/json")
        .build()

    private fun acceptLanguage(): String {
        val tag = locale().toLanguageTag()
        return if (tag.startsWith("en")) "en-US,en;q=0.9" else "$tag,${tag.substringBefore('-')};q=0.9,en;q=0.7"
    }

    private suspend fun searxng(query: String, settings: SearchSettings): List<SearchHit> {
        val base = settings.searxngUrl.trim().toHttpUrlOrNull()
            ?: throw ToolArgumentException("SearXNG address is not set in tool settings")
        val url = base.newBuilder().addPathSegment("search")
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("language", locale().toLanguageTag())
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).build())
        return SearxngJson.parse(body)
    }

    private suspend fun braveApi(query: String, settings: SearchSettings): List<SearchHit> {
        if (settings.apiKey.isBlank()) throw ToolArgumentException("Search API key is not set in tool settings")
        val url = BRAVE_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("count", MAX_API_RESULTS.toString())
            .apply { SearchLanguage.braveLanguage(locale())?.let { addQueryParameter("search_lang", it) } }
            .build()
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("X-Subscription-Token", settings.apiKey.trim())
            .build()
        val body = httpClients.fast().fetchText(request)
        val web = json.parseToJsonElement(body).jsonObject["web"] as? JsonObject ?: return emptyList()
        val results = web["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { (it as? JsonObject)?.toHit(titleKey = "title", urlKey = "url", snippetKey = "description") }
    }

    private suspend fun customApi(query: String, count: Int, settings: SearchSettings): List<SearchHit> {
        val request = CustomSearchApi.request(settings.custom, query, count)
        val body = httpClients.fast().fetchText(request)
        return CustomSearchApi.hits(json.parseToJsonElement(body), settings.custom)
    }

    private fun JsonObject.toHit(titleKey: String, urlKey: String, snippetKey: String): SearchHit? {
        val url = this[urlKey]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") } ?: return null
        val title = this[titleKey]?.jsonPrimitive?.content?.let(HtmlText::inline).orEmpty().ifEmpty { url }
        val snippet = this[snippetKey]?.jsonPrimitive?.content?.let(HtmlText::inline).orEmpty()
        return SearchHit(title, url, snippet)
    }

    private companion object {
        const val BING_SEARCH_URL = "https://www.bing.com/search"
        const val BING_NEWS_URL = "https://www.bing.com/news/search"
        const val DDG_HTML_URL = "https://html.duckduckgo.com/html/"
        const val DDG_LITE_URL = "https://lite.duckduckgo.com/lite/"
        const val BRAVE_SEARCH_URL = "https://api.search.brave.com/res/v1/web/search"
        // The one public SearXNG instance (of 17 checked 2026-12-27) that
        // answered keyless JSON instead of captcha/429.
        const val PUBLIC_SEARXNG_URL = "https://searxng.world/search"
        const val MWMBL_SEARCH_URL = "https://api.mwmbl.org/search/"
        const val WIKIDATA_API_URL = "https://www.wikidata.org/w/api.php"
        const val HN_SEARCH_URL = "https://hn.algolia.com/api/v1/search"
        const val GITHUB_REPO_SEARCH_URL = "https://api.github.com/search/repositories"
        const val STACKEXCHANGE_SEARCH_URL = "https://api.stackexchange.com/2.3/search/advanced"
        const val BING_SUGGEST_URL = "https://api.bing.com/osjson.aspx"
        const val GOOGLE_SUGGEST_URL = "https://suggestqueries.google.com/complete/search"
        const val DDG_SUGGEST_URL = "https://duckduckgo.com/ac/"
        const val MAX_API_RESULTS = 10
        const val MIN_BING_COUNT = 10
        const val MIN_STRONG_HITS = 3
        const val ATTEMPT_TIMEOUT_MS = 6_000L
        const val MIN_ATTEMPT_MS = 800L
        const val CHAIN_BUDGET_MS = 26_000L
        const val RETRY_DELAY_MS = 400L
        const val CACHE_TTL_MS = 10 * 60_000L
        const val CACHE_MAX_ENTRIES = 32
        const val RSS_MAX_BYTES = 256L * 1024
        const val HTML_MAX_BYTES = 768L * 1024
        const val MAX_FAILURE_CHARS = 80
        /** DuckDuckGo keeps the mobile UA it already worked with. */
        const val BROWSER_USER_AGENT = "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"
        /** Bing only serves parseable `b_algo` markup to desktop browsers. */
        const val DESKTOP_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        /** Wikimedia UA policy: descriptive name + a contact URL. */
        const val API_USER_AGENT = "SparkAndroid/0.9.9 (https://github.com/flexOwnerAL/Spark; personal assistant app; keyless tool lookup)"
    }
}

/** Query text helpers: filler stripping and script checks. */
internal object SearchQueryText {
    private val filler = setOf(
        // Russian question filler («сикс севен что это» -> «сикс севен»).
        "что", "это", "значит", "такое", "такая", "такой", "как", "почему", "зачем",
        "кто", "где", "когда", "расскажи", "объясни", "пожалуйста", "про",
        // English equivalent ("six seven meme what is it" -> "six seven meme").
        "what", "is", "it", "means", "meaning", "explain", "please", "tell", "about", "the",
    )

    fun simplified(query: String): String {
        val kept = query.split(Regex("\\s+"))
            .filter { it.trim { c -> !c.isLetterOrDigit() }.lowercase() !in filler }
        return kept.joinToString(" ").ifEmpty { query }
    }

    fun hasLatinToken(query: String): Boolean =
        query.any { it in 'a'..'z' || it in 'A'..'Z' }

    fun hasCyrillic(query: String): Boolean =
        query.any { it in '\u0400'..'\u04FF' }
}

/**
 * Drops hits that share no significant query token. This is what stops
 * Bing's IP-dependent junk (stock quotes for a meme query) from being
 * presented as search results: an all-junk answer counts as no answer
 * and the chain tries the next engine/variant.
 */
internal object SearchRelevance {
    private val stopwords = setOf(
        "что", "это", "как", "для", "или", "при", "про", "кто", "где", "когда",
        "почему", "зачем", "такой", "такая", "такое", "значит", "есть", "был", "была",
        "what", "is", "it", "the", "and", "for", "how", "why", "who", "when",
        "where", "does", "mean", "means", "with", "from", "this", "that",
    )
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    fun tokens(query: String): List<String> = normalize(query).split(separators)
        .filter { token ->
            (token.length >= 3 || (token.length >= 2 && token.all { it.isDigit() })) && token !in stopwords
        }
        .distinct()

    fun filter(query: String, hits: List<SearchHit>): List<SearchHit> {
        val tokens = tokens(query)
        if (tokens.isEmpty()) return hits
        // Stem-ish prefix: «новости» should match «новостей», "kotlin"
        // should match "KotlinConf" via the plain substring check.
        val stems = tokens.map { it.take(minOf(it.length, 6)) }
        return hits.filter { hit ->
            val text = normalize("${hit.title} ${hit.snippet} ${hit.url}")
            stems.any { stem -> text.contains(stem) }
        }
    }

    private fun normalize(text: String): String = text.lowercase().replace('ё', 'е')
}

internal object BingRss {
    private val item = Regex("<item>([\\s\\S]*?)</item>")
    private val title = Regex("<title>([\\s\\S]*?)</title>")
    private val link = Regex("<link>([\\s\\S]*?)</link>")
    private val description = Regex("<description>([\\s\\S]*?)</description>")
    private val cdata = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")

    fun parse(xml: String): List<SearchHit> = item.findAll(xml).mapNotNull { match ->
        val block = match.groupValues[1]
        val rawUrl = link.find(block)?.groupValues?.get(1)?.let(::clean)?.takeIf { it.startsWith("http") }
            ?: return@mapNotNull null
        val url = unwrapNewsRedirect(rawUrl)
        SearchHit(
            title = title.find(block)?.groupValues?.get(1)?.let(::clean).orEmpty().ifEmpty { url },
            url = url,
            snippet = description.find(block)?.groupValues?.get(1)?.let(::clean).orEmpty(),
        )
    }.toList()

    /** Bing News wraps links as bing.com/news/apiclick.aspx?…&url=<encoded>. */
    private fun unwrapNewsRedirect(link: String): String {
        if (!link.contains("bing.com/news/apiclick")) return link
        val encoded = link.substringAfter("url=", missingDelimiterValue = "").substringBefore('&')
        if (encoded.isEmpty()) return link
        return runCatching { URLDecoder.decode(encoded, Charsets.UTF_8.name()) }
            .getOrDefault(link)
            .takeIf { it.startsWith("http") } ?: link
    }

    private fun clean(raw: String): String = HtmlText.inline(cdata.replace(raw) { it.groupValues[1] })
}

internal object BingHtml {
    // Attribute order and extra classes vary (<li class="b_algo" data-id
    // iid=SERP.1>, data-id before class, class="b_algo b_algoBorder"…).
    private val resultBlock = Regex("<li\\b[^>]*\\bclass\\s*=\\s*[\"'][^\"']*\\bb_algo\\b[^\"']*[\"'][^>]*>")
    // Bing emits both <h2><a href>…</a></h2> and <a href><h2>…</h2></a>.
    private val titleLink = Regex(
        "<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>|<a[^>]*href=\"([^\"]+)\"[^>]*>\\s*<h2[^>]*>([\\s\\S]*?)</h2>",
    )
    private val caption = Regex("class\\s*=\\s*[\"'][^\"']*\\bb_caption\\b[^\"']*[\"'][^>]*>[\\s\\S]*?<p[^>]*>([\\s\\S]*?)</p>")

    fun parse(html: String): List<SearchHit> = html.split(resultBlock).drop(1).mapNotNull { block ->
        val link = titleLink.find(block) ?: return@mapNotNull null
        val rawUrl = link.groupValues[1].ifEmpty { link.groupValues[3] }
        val rawTitle = link.groupValues[2].ifEmpty { link.groupValues[4] }
        val url = unwrapRedirect(HtmlText.decodeEntities(rawUrl))
        if (!url.startsWith("http") || url.contains("bing.com/")) return@mapNotNull null
        SearchHit(
            title = HtmlText.inline(rawTitle).ifEmpty { url },
            url = url,
            snippet = caption.find(block)?.groupValues?.get(1)?.let(HtmlText::inline).orEmpty(),
        )
    }

    /** Bing sometimes wraps results as bing.com/ck/a?…&u=a1<base64url>. */
    private fun unwrapRedirect(link: String): String {
        if (!link.contains("bing.com/ck/a")) return link
        val encoded = link.substringAfter("u=", missingDelimiterValue = "").substringBefore('&')
            .removePrefix("a1")
        if (encoded.isEmpty()) return link
        return runCatching {
            String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
        }.getOrDefault(link)
    }
}

internal object DuckDuckGoLite {
    private val titleLink = Regex("<a[^>]*href=['\"]([^'\"]+)['\"][^>]*class=['\"]result-link['\"][^>]*>([\\s\\S]*?)</a>")
    private val snippet = Regex("class=['\"]result-snippet['\"][^>]*>([\\s\\S]*?)</td>")

    fun parse(html: String): List<SearchHit> {
        val snippets = snippet.findAll(html).map { HtmlText.inline(it.groupValues[1]) }.toList()
        return titleLink.findAll(html).mapIndexedNotNull { index, match ->
            val target = DuckDuckGoHtml.unwrapRedirect(HtmlText.decodeEntities(match.groupValues[1]))
            if (!target.startsWith("http") || target.contains("duckduckgo.com/y.js")) return@mapIndexedNotNull null
            SearchHit(
                title = HtmlText.inline(match.groupValues[2]).ifEmpty { target },
                url = target,
                snippet = snippets.getOrElse(index) { "" },
            )
        }.toList()
    }
}

object DuckDuckGoHtml {
    private val resultBlock = Regex("class=\"[^\"]*\\bresult__body\\b[^\"]*\"")
    private val titleLink = Regex("<a[^>]*class=\"[^\"]*\\bresult__a\\b[^\"]*\"[^>]*>([\\s\\S]*?)</a>")
    private val href = Regex("href=\"([^\"]+)\"")
    private val snippet = Regex("class=\"[^\"]*\\bresult__snippet\\b[^\"]*\"[^>]*>([\\s\\S]*?)</(a|div|td)>")

    fun parse(html: String): List<SearchHit> = html.split(resultBlock).drop(1).mapNotNull { block ->
        val link = titleLink.find(block) ?: return@mapNotNull null
        val target = href.find(link.value)?.groupValues?.get(1)?.let(HtmlText::decodeEntities)?.let(::unwrapRedirect)
            ?: return@mapNotNull null
        if (!target.startsWith("http") || target.contains("duckduckgo.com/y.js")) return@mapNotNull null
        SearchHit(
            title = HtmlText.inline(link.groupValues[1]).ifEmpty { target },
            url = target,
            snippet = snippet.find(block)?.groupValues?.get(1)?.let(HtmlText::inline).orEmpty(),
        )
    }

    internal fun unwrapRedirect(link: String): String {
        val normalized = if (link.startsWith("//")) "https:$link" else link
        val encoded = normalized.substringAfter("uddg=", missingDelimiterValue = "").substringBefore('&')
        return if (encoded.isEmpty()) normalized else URLDecoder.decode(encoded, Charsets.UTF_8.name())
    }
}

/** SearXNG JSON (`results[]` with title/url/content), configured or public. */
internal object SearxngJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.string("url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            SearchHit(
                title = obj.string("title")?.let(HtmlText::inline).orEmpty().ifEmpty { url },
                url = url,
                snippet = obj.string("content")?.let(HtmlText::inline).orEmpty(),
            )
        }
    }
}

/**
 * MWMBL keyless API: a JSON array whose title/extract are arrays of
 * `{value, is_bold}` highlight fragments that join into plain text.
 */
internal object MwmblSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
        return root.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.string("url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            SearchHit(
                title = fragments(obj["title"]).ifEmpty { url },
                url = url,
                snippet = fragments(obj["extract"]),
            )
        }
    }

    private fun fragments(element: JsonElement?): String = when (element) {
        is JsonArray -> element.joinToString("") { part ->
            ((part as? JsonObject)?.string("value")).orEmpty()
        }.let(HtmlText::inline)
        is JsonPrimitive -> HtmlText.inline(element.content)
        else -> ""
    }
}

/**
 * Wikipedia REST full-text search:
 * `{"pages":[{"key":"6-7","title":"6-7","excerpt":"…<span class=
 * \"searchmatch\">сикс</span>…","description":"интернет-мем"}]}`.
 * Unlike opensearch this matches page text, not just title prefixes.
 */
internal object WikipediaRestSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String, language: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val pages = root["pages"] as? JsonArray ?: return emptyList()
        return pages.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val key = obj.string("key")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val url = "https://$language.wikipedia.org".toHttpUrl().newBuilder()
                .addPathSegment("wiki")
                .addPathSegment(key)
                .build()
                .toString()
            val description = obj.string("description")?.let(HtmlText::inline).orEmpty()
            val excerpt = obj.string("excerpt")?.let(HtmlText::inline).orEmpty()
            SearchHit(
                title = obj.string("title")?.let(HtmlText::inline).orEmpty().ifEmpty { key },
                url = url,
                snippet = listOf(description, excerpt).filter { it.isNotEmpty() }.joinToString(" — "),
            )
        }
    }
}

/**
 * Wikipedia opensearch: `["query", ["Title", …], ["description", …],
 * ["https://…/wiki/Title", …]]`. Prefix/title search only, so it is fed
 * the simplified query and sits behind the REST full-text search.
 */
internal object WikipediaOpenSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
        val titles = strings(root.getOrNull(1))
        val descriptions = strings(root.getOrNull(2))
        val urls = strings(root.getOrNull(3))
        return urls.mapIndexedNotNull { index, url ->
            if (!url.startsWith("http")) return@mapIndexedNotNull null
            SearchHit(
                title = titles.getOrElse(index) { "" }.ifEmpty { url },
                url = url,
                snippet = descriptions.getOrElse(index) { "" },
            )
        }
    }

    private fun strings(element: JsonElement?): List<String> =
        (element as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
}

internal object WikidataSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val search = root["search"] as? JsonArray ?: return emptyList()
        return search.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.string("concepturi")?.takeIf { it.startsWith("http") }
                ?: obj.string("id")?.let { "https://www.wikidata.org/wiki/$it" }
                ?: return@mapNotNull null
            SearchHit(
                title = obj.string("label")?.let(HtmlText::inline).orEmpty().ifEmpty { url },
                url = url,
                snippet = obj.string("description")?.let(HtmlText::inline).orEmpty(),
            )
        }
    }
}

internal object HackerNewsSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val hits = root["hits"] as? JsonArray ?: return emptyList()
        return hits.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val title = (obj.string("title") ?: obj.string("story_title"))
                ?.let(HtmlText::inline)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = obj.string("url")?.takeIf { it.startsWith("http") }
                ?: obj.string("objectID")?.let { "https://news.ycombinator.com/item?id=$it" }
                ?: return@mapNotNull null
            SearchHit(title, url, obj.string("story_text")?.let(HtmlText::inline).orEmpty().take(300))
        }
    }
}

internal object GitHubRepoSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val items = root["items"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.string("html_url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            SearchHit(
                title = obj.string("full_name")?.let(HtmlText::inline).orEmpty().ifEmpty { url },
                url = url,
                snippet = obj.string("description")?.let(HtmlText::inline).orEmpty(),
            )
        }
    }
}

internal object StackExchangeSearch {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<SearchHit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val items = root["items"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = obj.string("link")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            SearchHit(
                title = obj.string("title")?.let(HtmlText::inline).orEmpty().ifEmpty { url },
                url = url,
                snippet = (obj["tags"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content }
                    ?.joinToString(", ")
                    .orEmpty(),
            )
        }
    }
}

/**
 * OpenSearch suggestions (`["query", ["suggestion", …], …]` from Bing,
 * Google and DDG alike) as the never-empty last resort: each suggestion
 * becomes a hit pointing at a Bing search for that wording, clearly
 * labelled so the model re-runs web_search instead of citing it.
 */
internal object SearchSuggestions {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<String> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
        val suggestions = root.getOrNull(1) as? JsonArray ?: return emptyList()
        return suggestions.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinct()
    }

    fun hits(query: String, suggestions: List<String>): List<SearchHit> =
        suggestions.filter { !it.equals(query.trim(), ignoreCase = true) }
            .take(5)
            .map { suggestion ->
                val url = "https://www.bing.com/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", suggestion)
                    .build()
                    .toString()
                SearchHit(
                    title = suggestion,
                    url = url,
                    snippet = "Related search suggestion — no engine answered directly; " +
                        "run web_search again with this wording.",
                )
            }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

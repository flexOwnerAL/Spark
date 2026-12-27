package dev.omma.md3agent.tools.web

import dev.omma.md3agent.data.settings.SearchBackend
import dev.omma.md3agent.data.settings.SearchSettings
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.fetchText
import dev.omma.md3agent.tools.ToolArgumentException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.net.URLDecoder
import java.util.Base64
import java.util.Locale

@Serializable
data class SearchHit(val title: String, val url: String, val snippet: String = "")

@Serializable
data class SearchResults(val query: String, val results: List<SearchHit>)

/**
 * Web search that works without any API key, and keeps working when one
 * engine is having a bad day.
 *
 * The keyless chain (checked live with curl on 2026-12-27) is:
 * 1. Bing RSS (`bing.com/search?format=rss`) — clean XML with 10 results,
 *    no captcha, direct result URLs. Locale goes in as `mkt=ru-RU` (+`cc=RU`
 *    when the locale has a country); `setlang=ru` must NOT be sent — it
 *    makes Bing answer an empty feed (0 items) for a Russian query.
 * 2. Bing HTML — parseable `b_algo` blocks, but only with a desktop
 *    User-Agent: the mobile markup has no `b_algo` blocks at all.
 * 3. DuckDuckGo Lite — real results on a residential connection, but answers
 *    with an "anomaly" captcha (HTTP 202) from datacenter IPs.
 * 4. DuckDuckGo HTML — same captcha behaviour as Lite; kept because it was
 *    the previous behaviour and works from phones.
 * 5. Wikipedia opensearch API — encyclopedia titles only, but it always
 *    answers, so a search degrades to something instead of an error.
 * Brave HTML (429 slider captcha), Yandex (showcaptcha), Ecosia/Mojeek/
 * Lycos (unreachable), Startpage (captcha), Marginalia/Qwant HTML (nothing
 * parseable), public SearXNG instances (429/captcha/dead), Google HTML
 * (JS shell, no results) and dl.google.com (a download host, not search)
 * were all checked and are not usable keyless, so they are not in the chain.
 *
 * Each attempt gets a short call timeout, so a hung engine costs seconds,
 * not the whole tool budget. A configured backend (SearXNG / Brave API /
 * custom) is tried first and the keyless chain is the fallback, so search
 * does not die just because a key expired or an instance went down.
 */
class WebSearcher(private val httpClients: HttpClientProvider, private val locale: () -> Locale = Locale::getDefault) {
    private val json = Json { ignoreUnknownKeys = true }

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

    /** Tries each keyless engine in order; first non-empty answer wins. */
    private suspend fun keylessChain(query: String, count: Int): List<SearchHit> {
        val attempts: List<Pair<String, suspend () -> List<SearchHit>>> = listOf(
            "Bing" to { bingRss(query, count) },
            "Bing HTML" to { bingHtml(query, count) },
            "DDG Lite" to { duckDuckGoLite(query) },
            "DDG" to { duckDuckGoHtml(query) },
            "Wikipedia" to { wikipediaOpenSearch(query, count) },
        )
        val failures = mutableListOf<String>()
        for ((name, attempt) in attempts) {
            try {
                val hits = attempt()
                if (hits.isNotEmpty()) return hits
                failures += "$name: no results"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures += "$name: ${shortFailure(e)}"
            }
        }
        throw IllegalStateException("Web search is unavailable right now (${failures.joinToString("; ")})")
    }

    /** One short line per failed engine, whatever the exception carried. */
    private fun shortFailure(e: Exception): String =
        (e.message ?: e.javaClass.simpleName).replace(Regex("\\s+"), " ").trim()
            .take(MAX_FAILURE_CHARS).trimEnd().ifEmpty { e.javaClass.simpleName }

    private fun bingUrl(query: String, count: Int, rss: Boolean): String {
        val locale = locale()
        return BING_SEARCH_URL.toHttpUrl().newBuilder()
            .apply { if (rss) addQueryParameter("format", "rss") }
            .addQueryParameter("q", query)
            .addQueryParameter("count", count.coerceAtLeast(MIN_BING_COUNT).toString())
            // mkt/cc, never setlang: setlang=ru empties the RSS feed.
            .apply { SearchLanguage.bingMarket(locale)?.let { addQueryParameter("mkt", it) } }
            .apply { SearchLanguage.bingCountry(locale)?.let { addQueryParameter("cc", it) } }
            .build()
            .toString()
    }

    private suspend fun bingRss(query: String, count: Int): List<SearchHit> {
        val xml = httpClients.fast(ATTEMPT_TIMEOUT_MS)
            .fetchText(browserRequest(bingUrl(query, count, rss = true), DESKTOP_USER_AGENT), maxBytes = RSS_MAX_BYTES)
        return BingRss.parse(xml)
    }

    private suspend fun bingHtml(query: String, count: Int): List<SearchHit> {
        // Desktop UA is load-bearing: Bing's mobile markup has no b_algo.
        val html = httpClients.fast(ATTEMPT_TIMEOUT_MS)
            .fetchText(browserRequest(bingUrl(query, count, rss = false), DESKTOP_USER_AGENT), maxBytes = HTML_MAX_BYTES)
        return BingHtml.parse(html)
    }

    private suspend fun wikipediaOpenSearch(query: String, count: Int): List<SearchHit> {
        val language = SearchLanguage.wikipediaLanguage(locale())
        val url = "https://$language.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "opensearch")
            .addQueryParameter("search", query)
            .addQueryParameter("limit", count.coerceIn(1, MAX_API_RESULTS).toString())
            .addQueryParameter("namespace", "0")
            .addQueryParameter("format", "json")
            .build()
        val body = httpClients.fast(ATTEMPT_TIMEOUT_MS).fetchText(
            Request.Builder().url(url).header("User-Agent", WIKIPEDIA_USER_AGENT).build(),
            maxBytes = RSS_MAX_BYTES,
        )
        return WikipediaOpenSearch.parse(body)
    }

    private suspend fun duckDuckGoLite(query: String): List<SearchHit> {
        val request = Request.Builder()
            .url(DDG_LITE_URL)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", acceptLanguage())
            .post(FormBody.Builder().add("q", query).apply { SearchLanguage.duckDuckGoRegion(locale())?.let { add("kl", it) } }.build())
            .build()
        val html = httpClients.fast(ATTEMPT_TIMEOUT_MS).fetchText(request, maxBytes = HTML_MAX_BYTES)
        if (isDuckDuckGoCaptcha(html)) throw IllegalStateException("captcha")
        return DuckDuckGoLite.parse(html)
    }

    private suspend fun duckDuckGoHtml(query: String): List<SearchHit> {
        val request = Request.Builder()
            .url(DDG_HTML_URL)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", acceptLanguage())
            .post(FormBody.Builder().add("q", query).apply { SearchLanguage.duckDuckGoRegion(locale())?.let { add("kl", it) } }.build())
            .build()
        val html = httpClients.fast(ATTEMPT_TIMEOUT_MS).fetchText(request, maxBytes = HTML_MAX_BYTES)
        if (isDuckDuckGoCaptcha(html)) throw IllegalStateException("captcha")
        return DuckDuckGoHtml.parse(html)
    }

    private fun isDuckDuckGoCaptcha(html: String): Boolean =
        html.contains("anomaly-modal", ignoreCase = true) || html.contains("bots use DuckDuckGo", ignoreCase = true)

    private fun browserRequest(url: String, userAgent: String): Request = Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept-Language", acceptLanguage())
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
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
        val results = json.parseToJsonElement(body).jsonObject["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { (it as? JsonObject)?.toHit(titleKey = "title", urlKey = "url", snippetKey = "content") }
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
        const val DDG_HTML_URL = "https://html.duckduckgo.com/html/"
        const val DDG_LITE_URL = "https://lite.duckduckgo.com/lite/"
        const val BRAVE_SEARCH_URL = "https://api.search.brave.com/res/v1/web/search"
        const val MAX_API_RESULTS = 10
        const val MIN_BING_COUNT = 10
        const val ATTEMPT_TIMEOUT_MS = 7_000L
        const val RSS_MAX_BYTES = 256L * 1024
        const val HTML_MAX_BYTES = 768L * 1024
        const val MAX_FAILURE_CHARS = 80
        /** DuckDuckGo keeps the mobile UA it already worked with. */
        const val BROWSER_USER_AGENT = "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"
        /** Bing only serves parseable `b_algo` markup to desktop browsers. */
        const val DESKTOP_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        /** Wikimedia UA policy: descriptive name + a contact URL. */
        const val WIKIPEDIA_USER_AGENT = "SparkAndroid/0.9.9 (https://github.com/flexOwnerAL/Spark; personal assistant app; keyless tool lookup)"
    }
}

internal object BingRss {
    private val item = Regex("<item>([\\s\\S]*?)</item>")
    private val title = Regex("<title>([\\s\\S]*?)</title>")
    private val link = Regex("<link>([\\s\\S]*?)</link>")
    private val description = Regex("<description>([\\s\\S]*?)</description>")
    private val cdata = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")

    fun parse(xml: String): List<SearchHit> = item.findAll(xml).mapNotNull { match ->
        val block = match.groupValues[1]
        val url = link.find(block)?.groupValues?.get(1)?.let(::clean)?.takeIf { it.startsWith("http") }
            ?: return@mapNotNull null
        SearchHit(
            title = title.find(block)?.groupValues?.get(1)?.let(::clean).orEmpty().ifEmpty { url },
            url = url,
            snippet = description.find(block)?.groupValues?.get(1)?.let(::clean).orEmpty(),
        )
    }.toList()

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

/**
 * Wikipedia opensearch: `["query", ["Title", …], ["description", …],
 * ["https://…/wiki/Title", …]]`. Descriptions are usually empty strings
 * (Wikimedia turned extracts off here), so hits are title + URL.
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

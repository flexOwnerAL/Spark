package dev.omma.md3agent.tools.utility

import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.net.fetchText
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolArgumentException
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.numberProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringArrayProperty
import dev.omma.md3agent.tools.stringProperty
import dev.omma.md3agent.tools.web.HtmlText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.time.LocalDate
import java.util.Locale

/**
 * Keyless knowledge lookups. Every endpoint here was checked live with curl
 * on 2026-12-27 (no API key): Wikipedia Action API, dictionaryapi.dev,
 * Open-Meteo geocoding, Lenta/BBC/Habr RSS, CoinGecko simple price and
 * Nager.Date public holidays all answered 200 in under ~1.6 s.
 * All are read-only, parallel-safe and cached.
 */

private const val LOOKUP_TIMEOUT_MS = 12_000L
/** Wikimedia UA policy: descriptive name + a contact URL. Used for every lookup here. */
private const val SPARK_USER_AGENT = "SparkAndroid/0.9.9 (https://github.com/flexOwnerAL/Spark; personal assistant app; keyless tool lookup)"

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
private fun JsonObject.objects(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

class WikipediaTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 24 * 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Looks a topic up on Wikipedia and returns article summaries with links. " +
            "Use for encyclopedic facts about people, places, events and concepts; for fresh news use web_search.",
        parameters = objectSchema(required = listOf("query")) {
            stringProperty("query", "What to look up, for example \"Kotlin language\"")
            stringProperty("language", "Wikipedia language code: ru, en, de… Default: the user's language")
            integerProperty("count", "How many articles to return", minimum = 1, maximum = MAX_RESULTS)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val query = arguments.requireString("query")
        val language = languageCode(arguments.optionalString("language") ?: Locale.getDefault().language)
        val count = (arguments.optionalInt("count") ?: DEFAULT_RESULTS).coerceIn(1, MAX_RESULTS)
        // One request does search + extracts + URLs (generator=search).
        val url = "https://$language.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrsearch", query)
            .addQueryParameter("gsrlimit", count.toString())
            .addQueryParameter("gsrnamespace", "0")
            .addQueryParameter("prop", "extracts|info")
            .addQueryParameter("exintro", "1")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exlimit", "max")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .build()
        val body = httpClients.fast().fetchText(
            Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build(),
        )
        val pages = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?.let { (it["query"] as? JsonObject)?.objects("pages") }
            .orEmpty()
            .sortedBy { (it["index"] as? JsonPrimitive)?.intOrNull ?: Int.MAX_VALUE }
        if (pages.isEmpty()) return ToolOutcome.error("Wikipedia ($language) has nothing for \"$query\"")
        val text = pages.joinToString("\n\n") { page ->
            val title = page.text("title").orEmpty()
            val fullExtract = page.text("extract")?.trim().orEmpty()
            val extract = fullExtract.take(MAX_EXTRACT_CHARS) +
                if (fullExtract.length > MAX_EXTRACT_CHARS) {
                    " …[extract truncated at $MAX_EXTRACT_CHARS of ${fullExtract.length} characters; open the article for the rest]"
                } else {
                    ""
                }
            val link = page.text("fullurl").orEmpty()
            listOf("## $title", extract, link).filter { it.isNotBlank() }.joinToString("\n")
        }
        return ToolOutcome(text)
    }

    private fun languageCode(raw: String): String {
        val code = raw.trim().lowercase()
        if (!code.matches(Regex("[a-z]{2,3}"))) throw ToolArgumentException("\"$raw\" is not a language code like ru or en")
        return code
    }

    companion object {
        const val NAME = "wikipedia_lookup"
        private const val DEFAULT_RESULTS = 3
        private const val MAX_RESULTS = 5
        private const val MAX_EXTRACT_CHARS = 1_500
    }
}

class DictionaryTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 24 * 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "English dictionary: definitions, part of speech, pronunciation and examples for a word " +
            "(free dictionaryapi.dev). English words only.",
        parameters = objectSchema(required = listOf("word")) {
            stringProperty("word", "English word to define, for example \"serendipity\"")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val word = arguments.requireString("word").lowercase()
        if (!word.matches(Regex("[a-z][a-z' -]*"))) {
            throw ToolArgumentException("The dictionary only knows English words; \"$word\" does not look like one")
        }
        val url = "$DICTIONARY_URL/${word.replace(' ', '-')}".toHttpUrl()
        val body = try {
            httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        } catch (e: HttpStatusException) {
            if (e.code == 404) return ToolOutcome.error("No dictionary entry for \"$word\"")
            throw e
        }
        val entries = (runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        if (entries.isEmpty()) return ToolOutcome.error("No dictionary entry for \"$word\"")
        val lines = mutableListOf<String>()
        entries.forEach { entry ->
            val phonetic = entry.text("phonetic")
                ?: entry.objects("phonetics").firstNotNullOfOrNull { it.text("text") }
            lines += listOfNotNull(entry.text("word") ?: word, phonetic).joinToString(" ")
            entry.objects("meanings").forEach { meaning ->
                val part = meaning.text("partOfSpeech").orEmpty()
                meaning.objects("definitions").take(MAX_DEFINITIONS).forEach { definition ->
                    lines += "- ($part) ${definition.text("definition").orEmpty()}"
                    definition.text("example")?.let { lines += "  Example: $it" }
                }
                val synonyms = (meaning["synonyms"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (synonyms.isNotEmpty()) lines += "  Synonyms: ${synonyms.take(MAX_SYNONYMS).joinToString(", ")}"
            }
        }
        return ToolOutcome(lines.joinToString("\n"))
    }

    companion object {
        const val NAME = "dictionary_lookup"
        private const val DICTIONARY_URL = "https://api.dictionaryapi.dev/api/v2/entries/en"
        private const val MAX_DEFINITIONS = 3
        private const val MAX_SYNONYMS = 8
    }
}

class GeocodeTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 24 * 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Finds places by name and returns coordinates, country, region, timezone and population " +
            "(Open-Meteo geocoding). Use to disambiguate a city or get coordinates for other tools.",
        parameters = objectSchema(required = listOf("place")) {
            stringProperty("place", "Place name, for example \"Москва\" or \"Springfield\"")
            integerProperty("count", "How many matches to return", minimum = 1, maximum = MAX_RESULTS)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val place = arguments.requireString("place")
        val count = (arguments.optionalInt("count") ?: DEFAULT_RESULTS).coerceIn(1, MAX_RESULTS)
        val url = GEOCODING_URL.toHttpUrl().newBuilder()
            .addQueryParameter("name", place)
            .addQueryParameter("count", count.toString())
            .addQueryParameter("language", Locale.getDefault().language.ifBlank { "en" })
            .addQueryParameter("format", "json")
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        val results = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()?.objects("results").orEmpty()
        if (results.isEmpty()) return ToolOutcome.error("No place found for \"$place\"")
        val lines = results.map { result ->
            val name = listOfNotNull(result.text("name"), result.text("admin1"), result.text("country"))
                .distinct().joinToString(", ")
            val population = result.number("population")?.toLong()?.let { ", population $it" }.orEmpty()
            val timezone = result.text("timezone")?.let { ", $it" }.orEmpty()
            "$name — ${result.number("latitude")}, ${result.number("longitude")}$timezone$population"
        }
        return ToolOutcome(lines.joinToString("\n"))
    }

    companion object {
        const val NAME = "geocode_place"
        private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
        private const val DEFAULT_RESULTS = 5
        private const val MAX_RESULTS = 10
    }
}

class NewsHeadlinesTool(private val httpClients: HttpClientProvider) : Tool {
    override val parallelSafe = true
    override val cacheTtlMs = 10 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Latest news headlines from an RSS feed: lenta (Russian news), bbc (world, English) or " +
            "habr (Russian tech). Or pass any https RSS/Atom feed URL. Returns titles with links and times.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("source", "lenta, bbc or habr; default lenta")
            stringProperty("feed_url", "Custom https RSS/Atom feed URL instead of a source")
            integerProperty("count", "How many headlines to return", minimum = 1, maximum = MAX_RESULTS)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val count = (arguments.optionalInt("count") ?: DEFAULT_RESULTS).coerceIn(1, MAX_RESULTS)
        val custom = arguments.optionalString("feed_url")
        val feed = when {
            custom != null -> custom.toHttpUrlOrNull()
                ?.takeIf { it.scheme == "https" }
                ?: throw ToolArgumentException("feed_url must be an https address")
            else -> {
                val source = arguments.optionalString("source")?.lowercase() ?: "lenta"
                (FEEDS[source] ?: throw ToolArgumentException("Unknown source \"$source\"; use lenta, bbc, habr or feed_url")).toHttpUrl()
            }
        }
        val xml = httpClients.fast().fetchText(
            Request.Builder().url(feed).header("User-Agent", SPARK_USER_AGENT).build(),
            maxBytes = FEED_MAX_BYTES,
        )
        val items = RssFeed.parse(xml).take(count)
        if (items.isEmpty()) return ToolOutcome.error("The feed at $feed has no headlines (not RSS/Atom?)")
        return ToolOutcome(items.joinToString("\n") { item ->
            listOfNotNull("- ${item.title}", item.published?.let { "($it)" }, item.link).joinToString(" ")
        })
    }

    companion object {
        const val NAME = "news_headlines"
        private val FEEDS = mapOf(
            "lenta" to "https://lenta.ru/rss/news",
            "bbc" to "https://feeds.bbci.co.uk/news/world/rss.xml",
            "habr" to "https://habr.com/ru/rss/articles/?fl=ru",
        )
        private const val DEFAULT_RESULTS = 10
        private const val MAX_RESULTS = 25
        private const val FEED_MAX_BYTES = 512L * 1024
    }
}

internal data class RssItem(val title: String, val link: String?, val published: String?)

internal object RssFeed {
    private val item = Regex("<(item|entry)\\b[^>]*>([\\s\\S]*?)</\\1>")
    private val title = Regex("<title[^>]*>([\\s\\S]*?)</title>")
    private val linkText = Regex("<link[^>]*>([\\s\\S]*?)</link>")
    private val linkHref = Regex("<link[^>]*href=[\"']([^\"']+)[\"']")
    private val published = Regex("<(pubDate|published|updated)[^>]*>([\\s\\S]*?)</\\1>")
    private val cdata = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")

    fun parse(xml: String): List<RssItem> = item.findAll(xml).mapNotNull { match ->
        val block = match.groupValues[2]
        val headline = title.find(block)?.groupValues?.get(1)?.let(::clean)?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        RssItem(
            title = headline,
            link = linkText.find(block)?.groupValues?.get(1)?.let(::clean)?.takeIf { it.startsWith("http") }
                ?: linkHref.find(block)?.groupValues?.get(1),
            published = published.find(block)?.groupValues?.get(2)?.let(::clean)?.takeIf { it.isNotBlank() },
        )
    }.toList()

    private fun clean(raw: String): String = HtmlText.inline(cdata.replace(raw) { it.groupValues[1] })
}

class CryptoPriceTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 2 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Current cryptocurrency prices (CoinGecko, no key). Coins: btc, eth, ton, sol, usdt, xrp, " +
            "doge, ada, trx, ltc or a full CoinGecko id like \"bitcoin\". Currencies: usd, rub, eur…",
        parameters = objectSchema(required = listOf("coins")) {
            stringArrayProperty("coins", "Coin tickers or ids, for example [\"btc\", \"eth\"]")
            stringArrayProperty("currencies", "Fiat codes, for example [\"usd\", \"rub\"]; default usd and rub")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val coins = stringList(arguments, "coins").map { coin ->
            val key = coin.lowercase()
            IDS[key] ?: key.takeIf { it.matches(Regex("[a-z0-9-]+")) }
                ?: throw ToolArgumentException("\"$coin\" is not a coin ticker or id")
        }.distinct().take(MAX_COINS)
        if (coins.isEmpty()) throw ToolArgumentException("A non-empty 'coins' list is required")
        val currencies = stringList(arguments, "currencies").map { it.lowercase() }
            .filter { it.matches(Regex("[a-z]{3}")) }.distinct().take(MAX_CURRENCIES)
            .ifEmpty { listOf("usd", "rub") }
        val url = PRICE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("ids", coins.joinToString(","))
            .addQueryParameter("vs_currencies", currencies.joinToString(","))
            .addQueryParameter("include_24hr_change", "true")
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ToolOutcome.error("CoinGecko returned an unexpected response")
        val lines = coins.mapNotNull { coin ->
            val prices = root[coin] as? JsonObject ?: return@mapNotNull null
            val parts = currencies.mapNotNull { currency ->
                prices.number(currency)?.let { "${UtilityLogic.formatNumber(it)} ${currency.uppercase()}" }
            }
            if (parts.isEmpty()) return@mapNotNull null
            val change = currencies.firstNotNullOfOrNull { prices.number("${it}_24h_change") }
                ?.let { " (${if (it >= 0) "+" else ""}${UtilityLogic.formatNumber(it)}% in 24h)" }.orEmpty()
            "$coin: ${parts.joinToString(", ")}$change"
        }
        if (lines.isEmpty()) return ToolOutcome.error("CoinGecko has no price for ${coins.joinToString(", ")} (unknown coin id?)")
        return ToolOutcome(lines.joinToString("\n"))
    }

    private fun stringList(arguments: JsonObject, name: String): List<String> =
        (arguments[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
            ?: listOfNotNull(arguments.optionalString(name))

    companion object {
        const val NAME = "crypto_price"
        private const val PRICE_URL = "https://api.coingecko.com/api/v3/simple/price"
        private const val MAX_COINS = 10
        private const val MAX_CURRENCIES = 5
        private val IDS = mapOf(
            "btc" to "bitcoin", "eth" to "ethereum", "ton" to "the-open-network",
            "sol" to "solana", "usdt" to "tether", "usdc" to "usd-coin",
            "xrp" to "ripple", "doge" to "dogecoin", "ada" to "cardano",
            "trx" to "tron", "ltc" to "litecoin", "bnb" to "binancecoin",
            "dot" to "polkadot", "near" to "near", "avax" to "avalanche-2",
            "link" to "chainlink", "matic" to "matic-network", "atom" to "cosmos",
        )
    }
}

class PublicHolidaysTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 24 * 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Public holidays for a country and year (Nager.Date, no key), with the upcoming ones marked. " +
            "Country is an ISO code: RU, US, DE, KZ, BY…",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("country", "ISO country code, default RU")
            integerProperty("year", "Year, default the current one", minimum = MIN_YEAR, maximum = MAX_YEAR)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val country = (arguments.optionalString("country") ?: "RU").uppercase()
        if (!country.matches(Regex("[A-Z]{2}"))) throw ToolArgumentException("\"$country\" is not a 2-letter country code like RU")
        val today = LocalDate.now()
        val year = (arguments.optionalInt("year") ?: today.year).coerceIn(MIN_YEAR, MAX_YEAR)
        val url = "$HOLIDAYS_URL/$year/$country".toHttpUrl()
        val body = try {
            httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        } catch (e: HttpStatusException) {
            if (e.code == 404 || e.code == 204) return ToolOutcome.error("No holiday data for $country in $year")
            throw e
        }
        val holidays = (runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        if (holidays.isEmpty()) return ToolOutcome.error("No holiday data for $country in $year")
        val lines = holidays.mapNotNull { holiday ->
            val date = holiday.text("date") ?: return@mapNotNull null
            val name = holiday.text("localName") ?: holiday.text("name") ?: return@mapNotNull null
            val upcoming = runCatching { !LocalDate.parse(date).isBefore(today) }.getOrDefault(false)
            "$date — $name${if (upcoming && year == today.year) " (upcoming)" else ""}"
        }
        return ToolOutcome("Public holidays in $country, $year:\n" + lines.joinToString("\n"))
    }

    companion object {
        const val NAME = "public_holidays"
        private const val HOLIDAYS_URL = "https://date.nager.at/api/v3/PublicHolidays"
        private const val MIN_YEAR = 2000
        private const val MAX_YEAR = 2100
    }
}

class IpLookupTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    // Short: the device's own public IP changes with the network/VPN.
    override val cacheTtlMs = 10 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Looks up an IP address (ipapi.co, no key): city, region, country, provider and timezone. " +
            "Without an ip argument it looks up this device's own public IP address.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("ip", "IPv4 or IPv6 address, for example \"8.8.8.8\"; omit for the device's own public IP")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val ip = arguments.optionalString("ip")
        if (ip != null && (!ip.matches(Regex("[0-9a-fA-F:.]{2,45}")) || ("." !in ip && ":" !in ip))) {
            throw ToolArgumentException("\"$ip\" is not an IPv4 or IPv6 address")
        }
        val url = IP_API_URL.toHttpUrl().newBuilder()
            .apply { if (ip != null) addPathSegment(ip) }
            .addPathSegment("json")
            .addPathSegment("")
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ToolOutcome.error("ipapi.co returned an unexpected response")
        if (root.text("error") == "true") {
            return ToolOutcome.error("ipapi.co: ${root.text("reason") ?: "lookup failed"}")
        }
        val address = root.text("ip") ?: return ToolOutcome.error("ipapi.co returned an unexpected response")
        val location = listOfNotNull(root.text("city"), root.text("region"), root.text("country_name"))
            .distinct().joinToString(", ")
        val countryCode = root.text("country_code")?.let { " ($it)" }.orEmpty()
        val provider = listOfNotNull(root.text("org"), root.text("asn")?.let { "($it)" }).joinToString(" ")
        val timezone = listOfNotNull(root.text("timezone"), root.text("utc_offset")?.let { "(UTC $it)" }).joinToString(" ")
        val coordinates = listOfNotNull(root.number("latitude"), root.number("longitude"))
            .takeIf { it.size == 2 }?.joinToString(", ")
        val lines = listOfNotNull(
            "IP: $address",
            location.takeIf { it.isNotBlank() }?.let { "Location: $it$countryCode" },
            provider.takeIf { it.isNotBlank() }?.let { "Provider: $it" },
            timezone.takeIf { it.isNotBlank() }?.let { "Timezone: $it" },
            coordinates?.let { "Coordinates: $it" },
        )
        return ToolOutcome(lines.joinToString("\n"))
    }

    companion object {
        const val NAME = "ip_lookup"
        private const val IP_API_URL = "https://ipapi.co"
    }
}

class SunriseSunsetTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Today's sunrise, sunset, solar noon and day length for coordinates " +
            "(sunrise-sunset.org, no key). Times are UTC. Get coordinates for a place with geocode_place.",
        parameters = objectSchema(required = listOf("lat", "lng")) {
            numberProperty("lat", "Latitude, -90 to 90, for example 55.7558")
            numberProperty("lng", "Longitude, -180 to 180, for example 37.6173")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val lat = arguments.requireDouble("lat")
        val lng = arguments.requireDouble("lng")
        if (lat !in -90.0..90.0) throw ToolArgumentException("lat must be between -90 and 90, got $lat")
        if (lng !in -180.0..180.0) throw ToolArgumentException("lng must be between -180 and 180, got $lng")
        val url = SUN_API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("lat", lat.toString())
            .addQueryParameter("lng", lng.toString())
            .addQueryParameter("formatted", "0")
            .build()
        val body = httpClients.fast().fetchText(Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build())
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ToolOutcome.error("sunrise-sunset.org returned an unexpected response")
        val status = root.text("status")
        if (status != "OK") return ToolOutcome.error("sunrise-sunset.org: ${status ?: "unexpected response"}")
        val results = root["results"] as? JsonObject
            ?: return ToolOutcome.error("sunrise-sunset.org returned an unexpected response")
        val dayLength = results.number("day_length")?.toLong()?.let { seconds ->
            "${seconds / 3600} h ${seconds % 3600 / 60} min"
        }
        val lines = listOfNotNull(
            "Sun times today for $lat, $lng (UTC):",
            results.text("sunrise")?.let { "Sunrise: ${utcTime(it)}" },
            results.text("sunset")?.let { "Sunset: ${utcTime(it)}" },
            results.text("solar_noon")?.let { "Solar noon: ${utcTime(it)}" },
            dayLength?.let { "Day length: $it" },
        )
        if (lines.size == 1) return ToolOutcome.error("sunrise-sunset.org returned no sun times for $lat, $lng")
        return ToolOutcome(lines.joinToString("\n"))
    }

    private fun JsonObject.requireDouble(name: String): Double {
        val primitive = this[name] as? JsonPrimitive
        return primitive?.doubleOrNull ?: primitive?.contentOrNull?.toDoubleOrNull()
            ?: throw ToolArgumentException("A numeric parameter '$name' is required")
    }

    /** "2026-12-27T05:12:34+00:00" -> "05:12:34 UTC". */
    private fun utcTime(iso: String): String = iso.substringAfter('T', iso).take(8) + " UTC"

    companion object {
        const val NAME = "sunrise_sunset"
        private const val SUN_API_URL = "https://api.sunrise-sunset.org/json"
    }
}

class IssPositionTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    // The station moves ~7.7 km/s, so only a very short cache.
    override val cacheTtlMs = 30_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Current position of the International Space Station (wheretheiss.at, no key): " +
            "latitude, longitude, altitude, speed and whether it is in sunlight or eclipsed.",
        parameters = objectSchema(required = emptyList()) {},
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val body = httpClients.fast().fetchText(
            Request.Builder().url(ISS_API_URL).header("User-Agent", SPARK_USER_AGENT).build(),
        )
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ToolOutcome.error("wheretheiss.at returned an unexpected response")
        val latitude = root.number("latitude")
        val longitude = root.number("longitude")
        if (latitude == null || longitude == null) {
            return ToolOutcome.error("wheretheiss.at returned an unexpected response")
        }
        val lines = listOfNotNull(
            "ISS position now:",
            "Latitude: ${format(latitude, 4)}, longitude: ${format(longitude, 4)}",
            root.number("altitude")?.let { "Altitude: ${format(it, 1)} km" },
            root.number("velocity")?.let { "Speed: ${format(it, 0)} km/h" },
            root.text("visibility")?.let { "Visibility: $it" },
        )
        return ToolOutcome(lines.joinToString("\n"))
    }

    private fun format(value: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", value)

    companion object {
        const val NAME = "iss_position"
        private const val ISS_API_URL = "https://api.wheretheiss.at/v1/satellites/25544"
    }
}

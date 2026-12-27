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
import dev.omma.md3agent.tools.stringProperty
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.Locale

/**
 * More keyless lookups, checked live with curl on 2026-12-27 (no API key):
 * Open-Meteo air quality, Open Library book search and the npm / PyPI /
 * crates.io registries all answered 200 in under ~1.3 s. (REST Countries
 * was tried too — its v3.1 API is deprecated and returns an error body, so
 * it is deliberately not used.) All read-only, parallel-safe and cached.
 */

private const val LOOKUP_TIMEOUT_MS = 12_000L
private const val SPARK_USER_AGENT =
    "SparkAndroid/0.9.9 (https://github.com/flexOwnerAL/Spark; personal assistant app; keyless tool lookup)"

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
private fun JsonObject.objects(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
private fun JsonObject.strings(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun JsonObject.requireDouble(name: String): Double {
    val primitive = this[name] as? JsonPrimitive
    return primitive?.doubleOrNull ?: primitive?.contentOrNull?.toDoubleOrNull()
        ?: throw ToolArgumentException("A numeric parameter '$name' is required")
}

private fun fmt(value: Double, decimals: Int = 1): String =
    String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')

class AirQualityTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 30 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Current air quality for coordinates (Open-Meteo, no key): European and US AQI, " +
            "PM2.5, PM10, ozone and NO2. Get coordinates for a place with geocode_place first.",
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
        val url = AIR_API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", lat.toString())
            .addQueryParameter("longitude", lng.toString())
            .addQueryParameter("current", "european_aqi,us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide")
            .build()
        val body = httpClients.fast().fetchText(
            Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build(),
        )
        val current = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?.get("current") as? JsonObject
            ?: return ToolOutcome.error("Open-Meteo returned no air-quality data for $lat, $lng")
        return ToolOutcome(formatAirQuality(lat, lng, current))
    }

    companion object {
        const val NAME = "air_quality"
        private const val AIR_API_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"
    }
}

/** EEA band names for the European AQI. */
internal fun europeanAqiBand(aqi: Double): String = when {
    aqi <= 20 -> "good"
    aqi <= 40 -> "fair"
    aqi <= 60 -> "moderate"
    aqi <= 80 -> "poor"
    aqi <= 100 -> "very poor"
    else -> "extremely poor"
}

internal fun formatAirQuality(lat: Double, lng: Double, current: JsonObject): String {
    val lines = mutableListOf("Air quality now for $lat, $lng:")
    current.number("european_aqi")?.let {
        lines += "European AQI: ${fmt(it, 0)} (${europeanAqiBand(it)})"
    }
    current.number("us_aqi")?.let { lines += "US AQI: ${fmt(it, 0)}" }
    listOf(
        "pm2_5" to "PM2.5", "pm10" to "PM10",
        "ozone" to "Ozone (O3)", "nitrogen_dioxide" to "Nitrogen dioxide (NO2)",
    ).forEach { (key, label) ->
        current.number(key)?.let { lines += "$label: ${fmt(it)} µg/m³" }
    }
    current.text("time")?.let { lines += "Measured at $it UTC" }
    return lines.joinToString("\n")
}

class BookSearchTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 24 * 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Searches books by title or author (Open Library, no key): authors, first publication " +
            "year, edition count, rating and an ISBN.",
        parameters = objectSchema(required = listOf("query")) {
            stringProperty("query", "Title and/or author, for example \"Dune Frank Herbert\"")
            integerProperty("count", "How many books to return", minimum = 1, maximum = MAX_RESULTS)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val query = arguments.requireString("query")
        val count = (arguments.optionalInt("count") ?: DEFAULT_RESULTS).coerceIn(1, MAX_RESULTS)
        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", count.toString())
            .addQueryParameter(
                "fields",
                "title,author_name,first_publish_year,edition_count,ratings_average,isbn",
            )
            .build()
        val body = httpClients.fast().fetchText(
            Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build(),
        )
        val docs = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?.objects("docs").orEmpty()
        if (docs.isEmpty()) return ToolOutcome.error("Open Library has no book for \"$query\"")
        return ToolOutcome(docs.joinToString("\n") { formatBook(it) })
    }

    companion object {
        const val NAME = "book_search"
        private const val SEARCH_URL = "https://openlibrary.org/search.json"
        private const val DEFAULT_RESULTS = 5
        private const val MAX_RESULTS = 10
    }
}

internal fun formatBook(doc: JsonObject): String {
    val title = doc.text("title") ?: "Untitled"
    val authors = doc.strings("author_name").take(3).joinToString(", ")
    val details = listOfNotNull(
        doc.number("first_publish_year")?.toInt()?.let { "first published $it" },
        doc.number("edition_count")?.toInt()?.let { "$it editions" },
        doc.number("ratings_average")?.let { "rating ${fmt(it, 2)}/5" },
        doc.strings("isbn").firstOrNull { it.length == 13 }?.let { "ISBN $it" }
            ?: doc.strings("isbn").firstOrNull()?.let { "ISBN $it" },
    ).joinToString(", ")
    return buildString {
        append("- \"$title\"")
        if (authors.isNotBlank()) append(" by $authors")
        if (details.isNotBlank()) append(" ($details)")
    }
}

class PackageLookupTool(private val httpClients: HttpClientProvider) : Tool {
    private val json = Json { ignoreUnknownKeys = true }

    override val parallelSafe = true
    override val cacheTtlMs = 60 * 60_000L
    override val timeoutMs = LOOKUP_TIMEOUT_MS

    override val spec = ToolSpec(
        name = NAME,
        description = "Looks a software package up in a public registry (no key): npm (JavaScript), " +
            "pypi (Python) or crates (Rust). Returns the latest version, description, downloads and links.",
        parameters = objectSchema(required = listOf("name")) {
            stringProperty("name", "Package name, for example \"react\", \"requests\" or \"serde\"")
            stringProperty("ecosystem", "npm, pypi or crates; default npm")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val name = arguments.requireString("name")
        val ecosystem = (arguments.optionalString("ecosystem") ?: "npm").lowercase()
        val lines = when (ecosystem) {
            "npm" -> npm(name)
            "pypi" -> pypi(name)
            "crates", "cargo", "rust" -> crates(name)
            else -> throw ToolArgumentException("Unknown ecosystem \"$ecosystem\"; use npm, pypi or crates")
        }
        if (lines.isEmpty()) return ToolOutcome.error("No $ecosystem package found for \"$name\"")
        return ToolOutcome(lines.joinToString("\n"))
    }

    private suspend fun fetch(url: okhttp3.HttpUrl, maxBytes: Long = DEFAULT_MAX_BYTES): JsonObject? {
        val body = httpClients.fast().fetchText(
            Request.Builder().url(url).header("User-Agent", SPARK_USER_AGENT).build(),
            maxBytes = maxBytes,
        )
        return runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
    }

    private suspend fun npm(name: String): List<String> {
        val url = NPM_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("text", name)
            .addQueryParameter("size", MAX_RESULTS.toString())
            .build()
        val objects = fetch(url)?.objects("objects").orEmpty()
        // An exact name match first: searching "react" also returns react-dom etc.
        return objects.sortedByDescending {
            (it["package"] as? JsonObject)?.text("name")?.equals(name, ignoreCase = true) == true
        }.mapNotNull { entry ->
            val pkg = entry["package"] as? JsonObject ?: return@mapNotNull null
            val links = pkg["links"] as? JsonObject
            val monthly = (entry["downloads"] as? JsonObject)?.number("monthly")?.toLong()
            listOfNotNull(
                "- ${pkg.text("name") ?: return@mapNotNull null} ${pkg.text("version").orEmpty()}".trim(),
                pkg.text("description")?.takeIf { it.isNotBlank() }?.let { "  $it" },
                monthly?.let { "  $it downloads/month" },
                links?.text("npm")?.let { "  $it" },
            ).joinToString("\n")
        }
    }

    private suspend fun pypi(name: String): List<String> {
        if (!name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*"))) {
            throw ToolArgumentException("\"$name\" is not a PyPI package name")
        }
        val url = "$PYPI_URL/${name.lowercase()}/json".toHttpUrl()
        // The full release history makes this body big; the info block is at the top.
        val root = try {
            fetch(url, maxBytes = PYPI_MAX_BYTES)
        } catch (e: HttpStatusException) {
            if (e.code == 404) return emptyList()
            throw e
        } ?: return emptyList()
        val info = root["info"] as? JsonObject ?: return emptyList()
        return listOf(
            listOfNotNull(
                "- ${info.text("name") ?: name} ${info.text("version").orEmpty()}".trim(),
                info.text("summary")?.takeIf { it.isNotBlank() }?.let { "  $it" },
                info.text("requires_python")?.takeIf { it.isNotBlank() }?.let { "  Python $it" },
                info.text("license")?.takeIf { it.isNotBlank() }?.take(MAX_LICENSE_CHARS)?.let { "  License: $it" },
                (info.text("project_url") ?: "https://pypi.org/project/${name.lowercase()}/").let { "  $it" },
            ).joinToString("\n"),
        )
    }

    private suspend fun crates(name: String): List<String> {
        val url = CRATES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", name)
            .addQueryParameter("per_page", MAX_RESULTS.toString())
            .build()
        val found = fetch(url)?.objects("crates").orEmpty()
        return found.sortedByDescending { it.text("name")?.equals(name, ignoreCase = true) == true }
            .mapNotNull { crate ->
                val crateName = crate.text("name") ?: return@mapNotNull null
                val version = crate.text("max_stable_version") ?: crate.text("default_version")
                listOfNotNull(
                    "- $crateName ${version.orEmpty()}".trim(),
                    crate.text("description")?.takeIf { it.isNotBlank() }?.let { "  $it" },
                    crate.number("downloads")?.toLong()?.let { "  $it downloads" },
                    (crate.text("documentation") ?: crate.text("homepage")
                        ?: "https://crates.io/crates/$crateName").let { "  $it" },
                ).joinToString("\n")
            }
    }

    companion object {
        const val NAME = "package_lookup"
        private const val NPM_SEARCH_URL = "https://registry.npmjs.org/-/v1/search"
        private const val PYPI_URL = "https://pypi.org/pypi"
        private const val CRATES_URL = "https://crates.io/api/v1/crates"
        private const val MAX_RESULTS = 3
        private const val MAX_LICENSE_CHARS = 60
        private const val DEFAULT_MAX_BYTES = 512L * 1024
        private const val PYPI_MAX_BYTES = 1024L * 1024
    }
}

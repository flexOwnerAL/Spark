package dev.omma.md3agent.data.updates

import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.net.fetchText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed interface UpdateStatus {
    data class UpToDate(val latest: String) : UpdateStatus

    data class Available(
        val version: String,
        val pageUrl: String,
        val apkUrl: String?,
        /** Release tag as published, e.g. "v0.9.9-emy15". */
        val tag: String = "v$version",
        val apkName: String? = null,
        val apkSizeBytes: Long? = null,
    ) : UpdateStatus

    data object NotPublished : UpdateStatus

    /** [reason] is a short technical cause, safe to show: "api.github.com: HTTP 403 …; releases.atom: тайм-аут". */
    data class Unreachable(val reason: String) : UpdateStatus
}

/**
 * Checks flexOwnerAL/Spark releases.
 *
 * The GitHub API is tried first (proper Accept / X-GitHub-Api-Version /
 * User-Agent headers — GitHub rejects requests without a UA and throttles
 * anonymous callers hard). `/releases/latest` 404s when there are no
 * releases *or* only prereleases, so a 404 falls through to the releases
 * list. If the API is unreachable or rate-limited, the public Atom feed and
 * finally the HTML releases page on github.com are parsed for the newest
 * tag; those carry no asset list, so the APK URL is resolved later through
 * the `expanded_assets` fragment (see [resolveApkAsset]).
 */
class UpdateChecker(private val http: HttpClientProvider, installedVersion: String) {
    private val installed = AppVersion.parse(installedVersion)
    private val userAgent = "Spark/$installedVersion (Android; +$REPOSITORY_URL)"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): UpdateStatus {
        val failures = mutableListOf<String>()

        // 1) GitHub API: latest release, then the list (prereleases included).
        try {
            val release = withRetries { fetchLatestRelease() }
            statusFor(release)?.let { return it }
            failures += "api.github.com: непонятный тег релиза «${release.tag}»"
        } catch (e: HttpStatusException) {
            if (e.code == HTTP_NOT_FOUND) {
                try {
                    val releases = withRetries { fetchReleaseList() }
                    val newest = releases.firstOrNull { !it.draft }
                    if (newest == null) return UpdateStatus.NotPublished
                    statusFor(newest)?.let { return it }
                    failures += "api.github.com: непонятный тег релиза «${newest.tag}»"
                } catch (listError: Exception) {
                    if (listError is CancellationException) throw listError
                    failures += "api.github.com: ${describe(listError)}"
                }
            } else {
                failures += "api.github.com: ${describe(e)}"
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failures += "api.github.com: ${describe(e)}"
        }

        // 2) Atom feed on github.com (no API rate limit).
        try {
            val feed = fetchTextPage(ATOM_URL, accept = "application/atom+xml, text/xml, */*")
            val tag = parseAtomTag(feed)
            if (tag == null) {
                // A live feed with no entries means the repo simply has no releases yet.
                if (feed.contains("<feed")) return UpdateStatus.NotPublished
                failures += "releases.atom: не нашёл тег релиза"
            } else {
                statusForTag(tag, apkUrl = null, apkName = null, apkSizeBytes = null)?.let { return it }
                failures += "releases.atom: непонятный тег релиза «$tag»"
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failures += "releases.atom: ${describe(e)}"
        }

        // 3) HTML releases page.
        try {
            val page = fetchTextPage(RELEASES_PAGE_URL, accept = "text/html, */*")
            val tag = parseReleasesPageTag(page)
            if (tag == null) {
                if (page.contains(NO_RELEASES_MARKER)) return UpdateStatus.NotPublished
                failures += "страница релизов: не нашёл тег релиза"
            } else {
                statusForTag(tag, apkUrl = null, apkName = null, apkSizeBytes = null)?.let { return it }
                failures += "страница релизов: непонятный тег релиза «$tag»"
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failures += "страница релизов: ${describe(e)}"
        }

        return UpdateStatus.Unreachable(failures.joinToString("; ").ifEmpty { "нет ответа от GitHub" })
    }

    /**
     * Finds the APK asset of [tag] through GitHub's `expanded_assets`
     * fragment — the same HTML the release page loads lazily. Used when the
     * version came from the Atom/HTML fallback (no asset list) or the API
     * release had no APK attached. Returns download URL to file name.
     */
    suspend fun resolveApkAsset(tag: String): Pair<String, String>? {
        val html = withRetries {
            fetchTextPage("$REPOSITORY_URL/releases/expanded_assets/$tag", accept = "text/html, */*")
        }
        return parseExpandedAssetsApk(html)
    }

    private suspend fun fetchLatestRelease(): Release {
        val request = apiRequest(LATEST_RELEASE_URL)
        return json.decodeFromString(Release.serializer(), http.fast(CALL_TIMEOUT_MS).fetchText(request))
    }

    private suspend fun fetchReleaseList(): List<Release> {
        val request = apiRequest(RELEASE_LIST_URL)
        return json.decodeFromString(RELEASE_LIST_SERIALIZER, http.fast(CALL_TIMEOUT_MS).fetchText(request))
    }

    private suspend fun fetchTextPage(url: String, accept: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", userAgent)
            .build()
        return http.fast(CALL_TIMEOUT_MS).fetchText(request, maxChars = PAGE_MAX_CHARS)
    }

    private fun apiRequest(url: String): Request = Request.Builder()
        .url(url)
        .header("Accept", GITHUB_JSON)
        .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
        .header("User-Agent", userAgent)
        .build()

    private fun statusFor(release: Release): UpdateStatus? {
        val apk = release.assets
            .filter { it.name.endsWith(APK_SUFFIX, ignoreCase = true) }
            .minByOrNull { asset ->
                // Prefer the plain Spark APK over debug/unsigned variants if several are attached.
                when {
                    asset.name.contains("debug", ignoreCase = true) -> 2
                    asset.name.contains("unsigned", ignoreCase = true) -> 1
                    else -> 0
                }
            }
        return statusForTag(release.tag, apk?.downloadUrl, apk?.name, apk?.size?.takeIf { it > 0 })
            ?.let { status ->
                if (status is UpdateStatus.Available && release.pageUrl.isNotBlank()) {
                    status.copy(pageUrl = release.pageUrl)
                } else {
                    status
                }
            }
    }

    private fun statusForTag(tag: String, apkUrl: String?, apkName: String?, apkSizeBytes: Long?): UpdateStatus? {
        val latest = AppVersion.parse(tag) ?: return null
        if (installed != null && latest <= installed) return UpdateStatus.UpToDate(latest.label)
        return UpdateStatus.Available(
            version = latest.label,
            pageUrl = "$REPOSITORY_URL/releases/tag/$tag",
            apkUrl = apkUrl,
            tag = tag,
            apkName = apkName,
            apkSizeBytes = apkSizeBytes,
        )
    }

    /** Retries transient network failures and GitHub 5xx; 4xx (incl. rate-limit 403/429) fails fast into the fallbacks. */
    private suspend fun <T> withRetries(block: suspend () -> T): T {
        var lastError: Exception? = null
        for (attempt in 0 until MAX_ATTEMPTS) {
            try {
                return block()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastError = e
                val retryable = when (e) {
                    is HttpStatusException -> e.code in 500..599
                    is IOException, is SerializationException -> true
                    else -> false
                }
                if (!retryable || attempt == MAX_ATTEMPTS - 1) throw e
                delay(RETRY_DELAYS_MS[attempt])
            }
        }
        throw lastError ?: IOException("update check failed")
    }

    @Serializable
    private data class Release(
        @SerialName("tag_name") val tag: String,
        @SerialName("html_url") val pageUrl: String = "",
        val draft: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(
        val name: String,
        @SerialName("browser_download_url") val downloadUrl: String,
        val size: Long = 0,
    )

    companion object {
        const val REPOSITORY_URL = "https://github.com/flexOwnerAL/Spark"
        const val USER_AGENT = "Spark-Android (+$REPOSITORY_URL)"

        private const val LATEST_RELEASE_URL = "https://api.github.com/repos/flexOwnerAL/Spark/releases/latest"
        private const val RELEASE_LIST_URL = "https://api.github.com/repos/flexOwnerAL/Spark/releases?per_page=5"
        private const val ATOM_URL = "$REPOSITORY_URL/releases.atom"
        private const val RELEASES_PAGE_URL = "$REPOSITORY_URL/releases"
        private const val GITHUB_JSON = "application/vnd.github+json"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val HTTP_NOT_FOUND = 404
        private const val APK_SUFFIX = ".apk"
        private const val CALL_TIMEOUT_MS = 15_000L
        private const val PAGE_MAX_CHARS = 1_000_000
        private const val MAX_ATTEMPTS = 3
        private val RETRY_DELAYS_MS = longArrayOf(600, 1_800)
        private const val NO_RELEASES_MARKER = "There aren’t any releases"

        private val RELEASE_LIST_SERIALIZER = kotlinx.serialization.builtins.ListSerializer(Release.serializer())
        private val ATOM_ENTRY = Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL)
        private val TAG_LINK = Regex("""/flexOwnerAL/Spark/releases/tag/([A-Za-z0-9._\-+]+)""")
        private val APK_LINK = Regex("""href="(/flexOwnerAL/Spark/releases/download/[^"]+\.apk)"""")

        /** Newest parseable release tag from the Atom feed, or null when the feed has no usable entry. */
        internal fun parseAtomTag(feed: String): String? {
            for (entry in ATOM_ENTRY.findAll(feed)) {
                val tag = TAG_LINK.find(entry.groupValues[1])?.groupValues?.get(1) ?: continue
                if (AppVersion.parse(tag) != null) return tag
            }
            return null
        }

        /** Newest parseable release tag linked from the HTML releases page. */
        internal fun parseReleasesPageTag(page: String): String? =
            TAG_LINK.findAll(page).firstNotNullOfOrNull { match ->
                match.groupValues[1].takeIf { AppVersion.parse(it) != null }
            }

        /** First APK download link from an `expanded_assets` fragment: absolute URL to file name. */
        internal fun parseExpandedAssetsApk(html: String): Pair<String, String>? {
            val path = APK_LINK.find(html)?.groupValues?.get(1) ?: return null
            val name = path.substringAfterLast('/').substringBefore('?')
            return "https://github.com$path" to name
        }

        internal fun describe(error: Exception): String = when (error) {
            is HttpStatusException -> when (error.code) {
                403, 429 -> "HTTP ${error.code} (лимит запросов GitHub API)"
                else -> (error.message ?: "HTTP ${error.code}").take(MAX_REASON_CHARS)
            }
            is UnknownHostException -> "DNS не разрешил хост (${error.message ?: "unknown host"})"
            is SocketTimeoutException -> "тайм-аут соединения"
            is SSLException -> "ошибка SSL: ${(error.message ?: error.javaClass.simpleName).take(MAX_REASON_CHARS)}"
            is SerializationException -> "GitHub вернул неожиданный ответ"
            else -> "${error.javaClass.simpleName}: ${(error.message ?: "").take(MAX_REASON_CHARS)}".trimEnd(':', ' ')
        }

        private const val MAX_REASON_CHARS = 90
    }
}

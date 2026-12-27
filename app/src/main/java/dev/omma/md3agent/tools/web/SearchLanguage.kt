package dev.omma.md3agent.tools.web

import java.util.Locale

internal object SearchLanguage {
    private val DUCKDUCKGO_REGIONS = mapOf(
        "en" to "us-en",
        "ru" to "ru-ru",
        "es" to "es-es",
        "pt" to "br-pt",
        "vi" to "vn-vi",
        "id" to "id-id",
        "tr" to "tr-tr",
        "de" to "de-de",
    )
    private val BRAVE_LANGUAGES = mapOf(
        "en" to "en",
        "ru" to "ru",
        "es" to "es",
        "pt" to "pt-br",
        "vi" to "vi",
        "tr" to "tr",
        "de" to "de",
    )
    /** Default Bing market per app language, for locales without a country. */
    private val BING_MARKETS = mapOf(
        "en" to "en-US",
        "ru" to "ru-RU",
        "es" to "es-ES",
        "pt" to "pt-BR",
        "vi" to "vi-VN",
        "id" to "id-ID",
        "tr" to "tr-TR",
        "de" to "de-DE",
    )
    private val WIKIPEDIA_LANGUAGES = setOf("en", "ru", "es", "pt", "vi", "id", "tr", "de")

    fun duckDuckGoRegion(locale: Locale): String? = DUCKDUCKGO_REGIONS[primary(locale)]

    /**
     * Bing market (`mkt=ru-RU`). Never use `setlang` instead: checked live
     * 2026-12-27, `setlang=ru` makes Bing RSS answer an empty feed (0 items)
     * for a Russian query, while `mkt=ru-RU` returns the full 10.
     */
    fun bingMarket(locale: Locale): String? {
        val language = primary(locale)
        val country = locale.country.uppercase()
        if (language.length == 2 && country.length == 2) return "$language-$country"
        return BING_MARKETS[language]
    }

    /** Bing country (`cc=RU`), only when the locale actually carries one. */
    fun bingCountry(locale: Locale): String? = locale.country.uppercase().takeIf { it.length == 2 }

    fun braveLanguage(locale: Locale): String? = BRAVE_LANGUAGES[primary(locale)]

    /** Wikipedia subdomain for the locale's language; English otherwise. */
    fun wikipediaLanguage(locale: Locale): String =
        primary(locale).takeIf { it in WIKIPEDIA_LANGUAGES } ?: "en"

    private fun primary(locale: Locale): String = when (val language = locale.toLanguageTag().substringBefore('-')) {
        // Legacy ISO codes Java/Android may still report.
        "in" -> "id"
        "iw" -> "he"
        "ji" -> "yi"
        else -> language
    }
}

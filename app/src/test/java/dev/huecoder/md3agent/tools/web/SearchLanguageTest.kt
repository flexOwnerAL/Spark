package dev.omma.md3agent.tools.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class SearchLanguageTest {
    @Test
    fun `the app language picks the search region`() {
        assertEquals("ru-ru", SearchLanguage.duckDuckGoRegion(Locale.forLanguageTag("ru")))
        assertEquals("br-pt", SearchLanguage.duckDuckGoRegion(Locale.forLanguageTag("pt-BR")))
        assertEquals("id-id", SearchLanguage.duckDuckGoRegion(Locale.forLanguageTag("id")))
    }

    @Test
    fun `a language the app does not support leaves the engine default`() {
        assertNull(SearchLanguage.duckDuckGoRegion(Locale.FRENCH))
        assertNull(SearchLanguage.braveLanguage(Locale.forLanguageTag("id")))
    }

    @Test
    fun `bing gets a market and country, never a bare language`() {
        // setlang=ru emptied Bing RSS live; mkt=ru-RU + cc=RU returns results.
        assertEquals("ru-RU", SearchLanguage.bingMarket(Locale.forLanguageTag("ru-RU")))
        assertEquals("RU", SearchLanguage.bingCountry(Locale.forLanguageTag("ru-RU")))
        assertEquals("en-US", SearchLanguage.bingMarket(Locale.US))
        assertEquals("US", SearchLanguage.bingCountry(Locale.US))
        // No country in the locale: default market for the language, no cc.
        assertEquals("ru-RU", SearchLanguage.bingMarket(Locale.forLanguageTag("ru")))
        assertNull(SearchLanguage.bingCountry(Locale.forLanguageTag("ru")))
        assertEquals("pt-BR", SearchLanguage.bingMarket(Locale.forLanguageTag("pt")))
        // Unknown language without a country leaves Bing's own default.
        assertNull(SearchLanguage.bingMarket(Locale.FRENCH))
        assertEquals("fr-FR", SearchLanguage.bingMarket(Locale.FRANCE))
        assertEquals("FR", SearchLanguage.bingCountry(Locale.FRANCE))
    }

    @Test
    fun `wikipedia follows the locale language with english fallback`() {
        assertEquals("ru", SearchLanguage.wikipediaLanguage(Locale.forLanguageTag("ru-RU")))
        assertEquals("en", SearchLanguage.wikipediaLanguage(Locale.US))
        assertEquals("de", SearchLanguage.wikipediaLanguage(Locale.GERMAN))
        assertEquals("en", SearchLanguage.wikipediaLanguage(Locale.FRENCH))
    }

    @Test
    fun `brave gets its own language codes`() {
        assertEquals("pt-br", SearchLanguage.braveLanguage(Locale.forLanguageTag("pt-BR")))
        assertEquals("ru", SearchLanguage.braveLanguage(Locale.forLanguageTag("ru-RU")))
    }
}

package dev.omma.md3agent.tools.utility

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookupToolsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `european aqi bands follow the EEA scale`() {
        assertEquals("good", europeanAqiBand(10.0))
        assertEquals("fair", europeanAqiBand(40.0))
        assertEquals("moderate", europeanAqiBand(41.0))
        assertEquals("poor", europeanAqiBand(77.0))
        assertEquals("very poor", europeanAqiBand(100.0))
        assertEquals("extremely poor", europeanAqiBand(150.0))
    }

    @Test
    fun `air quality formats the live Open-Meteo shape`() {
        val current = json.parseToJsonElement(
            """{"time":"2026-12-27T13:00","european_aqi":77,"us_aqi":176,
                "pm2_5":83.0,"pm10":103.9,"ozone":1.0,"nitrogen_dioxide":69.2}""",
        ).jsonObject
        val text = formatAirQuality(55.7558, 37.6173, current)
        assertTrue(text.contains("European AQI: 77 (poor)"))
        assertTrue(text.contains("US AQI: 176"))
        assertTrue(text.contains("PM2.5: 83 µg/m³"))
        assertTrue(text.contains("PM10: 103.9 µg/m³"))
    }

    @Test
    fun `book line keeps authors year editions rating and isbn13`() {
        val doc = json.parseToJsonElement(
            """{"title":"Kotlin in Action","author_name":["Dmitry Jemerov","Svetlana Isakova"],
                "first_publish_year":2017,"edition_count":4,"ratings_average":4.5,
                "isbn":["1617293296","9781617293290"]}""",
        ).jsonObject
        val line = formatBook(doc)
        assertTrue(line.contains("\"Kotlin in Action\" by Dmitry Jemerov, Svetlana Isakova"))
        assertTrue(line.contains("first published 2017"))
        assertTrue(line.contains("ISBN 9781617293290"))
    }
}

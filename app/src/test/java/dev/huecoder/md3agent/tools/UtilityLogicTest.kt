package dev.huecoder.md3agent.tools

import dev.omma.md3agent.tools.notes.NoteStore
import dev.omma.md3agent.tools.utility.UtilityLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.ZoneId

class UtilityLogicTest {

    @Test
    fun calculatorHandlesPrecedencePercentAndFunctions() {
        assertEquals(14.0, UtilityLogic.calculate("2 + 3 * 4"), 1e-9)
        assertEquals(20.0, UtilityLogic.calculate("(2 + 3) * 4"), 1e-9)
        assertEquals(216.0, UtilityLogic.calculate("1200 * 18%"), 1e-9)
        assertEquals(1024.0, UtilityLogic.calculate("2^10"), 1e-9)
        assertEquals(12.0, UtilityLogic.calculate("sqrt(144)"), 1e-9)
        assertEquals(120.0, UtilityLogic.calculate("5!"), 1e-9)
        assertEquals(3.0, UtilityLogic.calculate("max(1, 3, 2)"), 1e-9)
        assertEquals(-5.0, UtilityLogic.calculate("-(2 + 3)"), 1e-9)
        assertEquals(1500.0, UtilityLogic.calculate("1.5e3"), 1e-9)
        assertEquals("0.3", UtilityLogic.formatNumber(UtilityLogic.calculate("0.1 + 0.2")))
    }

    @Test
    fun calculatorRejectsBadInput() {
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.calculate("1 / 0") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.calculate("2 +") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.calculate("foo(1)") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.calculate("(2 + 3") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.calculate("2 3") }
    }

    @Test
    fun unitConversion() {
        assertEquals(1.609344, UtilityLogic.convertUnits(1.0, "mi", "km"), 1e-9)
        assertEquals(212.0, UtilityLogic.convertUnits(100.0, "c", "f"), 1e-9)
        assertEquals(0.0, UtilityLogic.convertUnits(32.0, "f", "c"), 1e-9)
        assertEquals(273.15, UtilityLogic.convertUnits(0.0, "c", "k"), 1e-9)
        assertEquals(1024.0, UtilityLogic.convertUnits(1.0, "mib", "kib"), 1e-9)
        assertEquals(36.0, UtilityLogic.convertUnits(10.0, "m/s", "km/h"), 1e-9)
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.convertUnits(1.0, "kg", "km") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.convertUnits(1.0, "parsec", "km") }
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.convertUnits(1.0, "c", "kg") }
    }

    @Test
    fun encodeDecodeRoundTrips() {
        for (format in listOf("base64", "base64url", "hex", "url", "rot13")) {
            val encoded = UtilityLogic.encodeDecode("Привет, world!", format, decode = false)
            assertEquals(format, "Привет, world!", UtilityLogic.encodeDecode(encoded, format, decode = true))
        }
        assertEquals("... --- ...", UtilityLogic.encodeDecode("sos", "morse", decode = false))
        assertEquals("sos", UtilityLogic.encodeDecode("... --- ...", "morse", decode = true))
        assertThrows(IllegalArgumentException::class.java) {
            UtilityLogic.encodeDecode("xyz", "base64", decode = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UtilityLogic.encodeDecode("text", "nope", decode = false)
        }
    }

    @Test
    fun hashing() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UtilityLogic.hashText("abc", "SHA-256"),
        )
        assertEquals("900150983cd24fb0d6963f7d28e17f72", UtilityLogic.hashText("abc", "md5"))
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.hashText("abc", "SHA-999") }
    }

    @Test
    fun passwordGeneration() {
        val password = UtilityLogic.generatePassword(length = 20, symbols = true)
        assertEquals(20, password.length)
        assertTrue(password.any { it.isDigit() })
        assertTrue(password.any { it.isUpperCase() })
        assertTrue(password.any { !it.isLetterOrDigit() })
        val lettersOnly = UtilityLogic.generatePassword(length = 12, symbols = false, digits = false, uppercase = false)
        assertTrue(lettersOnly.all { it.isLowerCase() })
        assertEquals(6, UtilityLogic.generateId("pin", 6).length)
        assertTrue(UtilityLogic.generateId("pin", 6).all { it.isDigit() })
        assertEquals(36, UtilityLogic.generateId("uuid", 0).length)
    }

    @Test
    fun textStatsAndSummary() {
        val stats = UtilityLogic.textStats("One two three. Four five!\n\nSix.")
        assertEquals(6, stats.words)
        assertEquals(3, stats.sentences)
        assertEquals(2, stats.paragraphs)

        val text = "Cats sleep all day long at home. Dogs bark at strangers near the gate. " +
            "Cats also sleep on warm windowsills. Birds sing early in the morning outside. " +
            "Cats sleep more than most other animals do."
        val summary = UtilityLogic.summarize(text, maxSentences = 2)
        assertEquals(2, summary.size)
        assertTrue(summary.all { "Cats" in it })
    }

    @Test
    fun dates() {
        val zone = ZoneId.of("Europe/Moscow")
        val from = UtilityLogic.parseMoment("2026-12-27 10:00", zone)
        val to = UtilityLogic.parseMoment("2026-12-29", zone)
        assertEquals("1 d 14 h", UtilityLogic.describeDuration(Duration.between(from, to)))
        assertEquals("2026-12-27", UtilityLogic.formatDate(from, zone))
        assertThrows(IllegalArgumentException::class.java) { UtilityLogic.parseMoment("tomorrow-ish", zone) }
    }

    @Test
    fun noteSlugStaysInsideFolder() {
        assertEquals("список-покупок", NoteStore.slugOf("Список покупок!"))
        assertEquals("etc-passwd", NoteStore.slugOf("../../etc/passwd"))
        assertThrows(IllegalArgumentException::class.java) { NoteStore.slugOf("///") }
    }
}

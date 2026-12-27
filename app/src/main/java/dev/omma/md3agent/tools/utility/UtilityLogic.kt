package dev.omma.md3agent.tools.utility

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Pure logic behind the utility tools, kept Android-free so it is unit-testable. */
object UtilityLogic {

    // ---------- calculator ----------

    /**
     * Evaluates an arithmetic expression: + - * / % ^, parentheses, unary
     * minus, postfix % (percent) and ! (factorial), constants pi/e/tau and
     * functions sqrt, abs, sin, cos, tan, asin, acos, atan, ln, log, exp,
     * round, floor, ceil, min, max. Angles are radians.
     */
    fun calculate(expression: String): Double {
        val parser = ExpressionParser(expression)
        val value = parser.parseExpression()
        parser.expectEnd()
        if (value.isNaN() || value.isInfinite()) throw IllegalArgumentException("Result is not a finite number")
        return value
    }

    fun formatNumber(value: Double): String {
        if (value == round(value) && abs(value) < 1e15) return value.toLong().toString()
        val formatted = String.format(Locale.US, "%.10f", value).trimEnd('0').trimEnd('.')
        return if (formatted == "-0") "0" else formatted
    }

    private class ExpressionParser(private val input: String) {
        private var pos = 0

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '+' -> { pos++; value += parseTerm() }
                    '-' -> { pos++; value -= parseTerm() }
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '*' -> { pos++; value *= parseFactor() }
                    '/' -> {
                        pos++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw IllegalArgumentException("Division by zero")
                        value /= divisor
                    }
                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double {
            val base = parseUnary()
            skipSpaces()
            return if (peek() == '^') {
                pos++
                base.pow(parseFactor())
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            skipSpaces()
            return when (peek()) {
                '-' -> { pos++; -parseUnary() }
                '+' -> { pos++; parseUnary() }
                else -> parsePostfix()
            }
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '%' -> { pos++; value /= 100.0 }
                    '!' -> { pos++; value = factorial(value) }
                    else -> return value
                }
            }
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            val ch = peek() ?: throw IllegalArgumentException("Unexpected end of expression")
            return when {
                ch == '(' -> {
                    pos++
                    val value = parseExpression()
                    skipSpaces()
                    if (peek() != ')') throw IllegalArgumentException("Missing closing parenthesis")
                    pos++
                    value
                }
                ch.isDigit() || ch == '.' -> parseNumber()
                ch.isLetter() -> parseName()
                else -> throw IllegalArgumentException("Unexpected character '$ch'")
            }
        }

        private fun parseNumber(): Double {
            val start = pos
            var dots = 0
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.' || input[pos] == '_')) {
                if (input[pos] == '.') dots++
                pos++
            }
            if (dots > 1) throw IllegalArgumentException("Malformed number")
            // Scientific notation, but not when 'e' starts a name like "exp".
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                var look = pos + 1
                if (look < input.length && (input[look] == '+' || input[look] == '-')) look++
                if (look < input.length && input[look].isDigit()) {
                    pos = look
                    while (pos < input.length && input[pos].isDigit()) pos++
                }
            }
            return input.substring(start, pos).replace("_", "").toDoubleOrNull()
                ?: throw IllegalArgumentException("Malformed number")
        }

        private fun parseName(): Double {
            val start = pos
            while (pos < input.length && input[pos].isLetter()) pos++
            val name = input.substring(start, pos).lowercase()
            return when (name) {
                "pi" -> Math.PI
                "e" -> Math.E
                "tau" -> 2 * Math.PI
                else -> {
                    skipSpaces()
                    if (peek() != '(') throw IllegalArgumentException("Unknown name '$name'")
                    pos++
                    val args = mutableListOf(parseExpression())
                    while (true) {
                        skipSpaces()
                        if (peek() == ',') {
                            pos++
                            args += parseExpression()
                        } else {
                            break
                        }
                    }
                    skipSpaces()
                    if (peek() != ')') throw IllegalArgumentException("Missing closing parenthesis after $name")
                    pos++
                    applyFunction(name, args)
                }
            }
        }

        private fun applyFunction(name: String, args: List<Double>): Double {
            fun one(): Double {
                if (args.size != 1) throw IllegalArgumentException("$name takes one argument")
                return args[0]
            }
            return when (name) {
                "sqrt" -> sqrt(one()).also { if (it.isNaN()) throw IllegalArgumentException("sqrt of a negative number") }
                "abs" -> abs(one())
                "sin" -> sin(one())
                "cos" -> cos(one())
                "tan" -> tan(one())
                "asin" -> asin(one())
                "acos" -> acos(one())
                "atan" -> atan(one())
                "ln" -> ln(one())
                "log" -> if (args.size == 2) ln(args[0]) / ln(args[1]) else log10(one())
                "exp" -> exp(one())
                "round" -> round(one())
                "floor" -> kotlin.math.floor(one())
                "ceil" -> kotlin.math.ceil(one())
                "min" -> args.min()
                "max" -> args.max()
                else -> throw IllegalArgumentException("Unknown function '$name'")
            }
        }

        private fun factorial(value: Double): Double {
            if (value < 0 || value != round(value) || value > 170) {
                throw IllegalArgumentException("Factorial needs a whole number from 0 to 170")
            }
            var result = 1.0
            for (i in 2..value.toInt()) result *= i
            return result
        }

        fun expectEnd() {
            skipSpaces()
            if (pos < input.length) throw IllegalArgumentException("Unexpected '${input[pos]}' at position ${pos + 1}")
        }

        private fun peek(): Char? = input.getOrNull(pos)

        private fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }

    // ---------- unit conversion ----------

    /** unit -> (category, factor to the category base unit). Temperature is special-cased. */
    private val units: Map<String, Pair<String, Double>> = buildMap {
        fun add(category: String, vararg entries: Pair<String, Double>) =
            entries.forEach { (unit, factor) -> put(unit, category to factor) }
        add(
            "length",
            "mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0,
            "in" to 0.0254, "inch" to 0.0254, "ft" to 0.3048, "foot" to 0.3048, "feet" to 0.3048,
            "yd" to 0.9144, "mi" to 1609.344, "mile" to 1609.344, "nmi" to 1852.0,
        )
        add(
            "mass",
            "mg" to 0.000001, "g" to 0.001, "kg" to 1.0, "t" to 1000.0, "tonne" to 1000.0,
            "oz" to 0.028349523125, "lb" to 0.45359237, "lbs" to 0.45359237,
        )
        add(
            "volume",
            "ml" to 0.001, "l" to 1.0, "liter" to 1.0, "litre" to 1.0, "m3" to 1000.0,
            "cup" to 0.2365882365, "gal" to 3.785411784, "floz" to 0.0295735295625,
        )
        add(
            "area",
            "cm2" to 0.0001, "m2" to 1.0, "ha" to 10000.0, "km2" to 1e6,
            "acre" to 4046.8564224, "ft2" to 0.09290304,
        )
        add(
            "speed",
            "m/s" to 1.0, "km/h" to 1000.0 / 3600.0, "kmh" to 1000.0 / 3600.0,
            "mph" to 0.44704, "kn" to 1852.0 / 3600.0, "knot" to 1852.0 / 3600.0,
        )
        add(
            "data",
            "b" to 1.0, "byte" to 1.0, "bytes" to 1.0, "kb" to 1000.0, "mb" to 1e6, "gb" to 1e9, "tb" to 1e12,
            "kib" to 1024.0, "mib" to 1048576.0, "gib" to 1073741824.0, "tib" to 1099511627776.0,
            "bit" to 0.125, "bits" to 0.125,
        )
        add(
            "time",
            "ms" to 0.001, "s" to 1.0, "sec" to 1.0, "min" to 60.0, "h" to 3600.0, "hour" to 3600.0,
            "day" to 86400.0, "week" to 604800.0, "year" to 31557600.0,
        )
        add("pressure", "pa" to 1.0, "kpa" to 1000.0, "bar" to 100000.0, "atm" to 101325.0, "mmhg" to 133.322387415, "psi" to 6894.757293168)
        add("energy", "j" to 1.0, "kj" to 1000.0, "cal" to 4.184, "kcal" to 4184.0, "wh" to 3600.0, "kwh" to 3.6e6)
    }

    private val temperatureUnits = setOf("c", "°c", "celsius", "f", "°f", "fahrenheit", "k", "kelvin")

    fun knownUnits(): String =
        (units.keys + temperatureUnits).sorted().joinToString(", ")

    fun convertUnits(value: Double, fromRaw: String, toRaw: String): Double {
        val from = fromRaw.trim().lowercase()
        val to = toRaw.trim().lowercase()
        if (from in temperatureUnits || to in temperatureUnits) {
            if (from !in temperatureUnits || to !in temperatureUnits) {
                throw IllegalArgumentException("Temperature only converts to temperature (c, f, k)")
            }
            val celsius = when (from) {
                "f", "°f", "fahrenheit" -> (value - 32) * 5 / 9
                "k", "kelvin" -> value - 273.15
                else -> value
            }
            return when (to) {
                "f", "°f", "fahrenheit" -> celsius * 9 / 5 + 32
                "k", "kelvin" -> celsius + 273.15
                else -> celsius
            }
        }
        val fromUnit = units[from] ?: throw IllegalArgumentException("Unknown unit '$fromRaw'. Known: ${knownUnits()}")
        val toUnit = units[to] ?: throw IllegalArgumentException("Unknown unit '$toRaw'. Known: ${knownUnits()}")
        if (fromUnit.first != toUnit.first) {
            throw IllegalArgumentException("Cannot convert ${fromUnit.first} ($fromRaw) to ${toUnit.first} ($toRaw)")
        }
        return value * fromUnit.second / toUnit.second
    }

    // ---------- encoding / hashing ----------

    fun encodeDecode(text: String, formatRaw: String, decode: Boolean): String {
        val format = formatRaw.trim().lowercase()
        return when (format) {
            "base64" -> if (decode) {
                val clean = text.trim()
                require(clean.length % 4 == 0) { "Base64 input must be padded to a multiple of 4 characters" }
                String(Base64.getDecoder().decode(clean), Charsets.UTF_8)
            } else {
                Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
            }
            "base64url" -> if (decode) {
                String(Base64.getUrlDecoder().decode(text.trim()), Charsets.UTF_8)
            } else {
                Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8))
            }
            "hex" -> if (decode) {
                val clean = text.trim().replace(" ", "").removePrefix("0x")
                require(clean.length % 2 == 0 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                    "Hex input must be pairs of hex digits"
                }
                String(clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)
            } else {
                text.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }
            }
            "url" -> if (decode) URLDecoder.decode(text, "UTF-8") else URLEncoder.encode(text, "UTF-8").replace("+", "%20")
            "rot13" -> text.map { ch ->
                when (ch) {
                    in 'a'..'z' -> 'a' + (ch - 'a' + 13) % 26
                    in 'A'..'Z' -> 'A' + (ch - 'A' + 13) % 26
                    else -> ch
                }
            }.joinToString("")
            "morse" -> if (decode) morseDecode(text) else morseEncode(text)
            else -> throw IllegalArgumentException("Unknown format '$formatRaw'. Use base64, base64url, hex, url, rot13 or morse")
        }
    }

    private val morseTable = mapOf(
        'a' to ".-", 'b' to "-...", 'c' to "-.-.", 'd' to "-..", 'e' to ".", 'f' to "..-.",
        'g' to "--.", 'h' to "....", 'i' to "..", 'j' to ".---", 'k' to "-.-", 'l' to ".-..",
        'm' to "--", 'n' to "-.", 'o' to "---", 'p' to ".--.", 'q' to "--.-", 'r' to ".-.",
        's' to "...", 't' to "-", 'u' to "..-", 'v' to "...-", 'w' to ".--", 'x' to "-..-",
        'y' to "-.--", 'z' to "--..",
        '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....",
        '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.", '0' to "-----",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '!' to "-.-.--",
    )

    private fun morseEncode(text: String): String =
        text.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" / ") { word ->
            word.map { ch -> morseTable[ch] ?: throw IllegalArgumentException("No Morse code for '$ch'") }.joinToString(" ")
        }

    private fun morseDecode(text: String): String {
        val reverse = morseTable.entries.associate { (ch, code) -> code to ch }
        return text.trim().split("/").joinToString(" ") { word ->
            word.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                .map { code -> reverse[code] ?: throw IllegalArgumentException("Unknown Morse code '$code'") }
                .joinToString("")
        }
    }

    fun hashText(text: String, algorithmRaw: String): String {
        val algorithm = when (algorithmRaw.trim().uppercase().replace("-", "").replace("_", "")) {
            "MD5" -> "MD5"
            "SHA1" -> "SHA-1"
            "SHA224" -> "SHA-224"
            "SHA256" -> "SHA-256"
            "SHA384" -> "SHA-384"
            "SHA512" -> "SHA-512"
            else -> throw IllegalArgumentException("Unknown algorithm '$algorithmRaw'. Use MD5, SHA-1, SHA-224, SHA-256, SHA-384 or SHA-512")
        }
        val digest = MessageDigest.getInstance(algorithm).digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---------- passwords / ids ----------

    fun generatePassword(
        length: Int,
        symbols: Boolean,
        digits: Boolean = true,
        uppercase: Boolean = true,
        random: SecureRandom = SecureRandom(),
    ): String {
        require(length in 4..128) { "Password length must be 4..128" }
        val pools = buildList {
            add("abcdefghijkmnopqrstuvwxyz")
            if (uppercase) add("ABCDEFGHJKLMNPQRSTUVWXYZ")
            if (digits) add("23456789")
            if (symbols) add("!@#$%^&*()-_=+[]{}<>?")
        }
        val all = pools.joinToString("")
        val chars = MutableList(length) { all[random.nextInt(all.length)] }
        // Guarantee at least one character from every enabled pool.
        pools.forEachIndexed { index, pool ->
            if (chars.none { it in pool }) chars[index % length] = pool[random.nextInt(pool.length)]
        }
        // Fisher-Yates so the guaranteed characters are not at fixed spots.
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]; chars[i] = chars[j]; chars[j] = tmp
        }
        return chars.joinToString("")
    }

    fun generateId(kind: String, length: Int, random: SecureRandom = SecureRandom()): String = when (kind.trim().lowercase()) {
        "uuid" -> UUID.randomUUID().toString()
        "pin" -> {
            require(length in 4..12) { "PIN length must be 4..12" }
            buildString { repeat(length) { append(random.nextInt(10)) } }
        }
        "code", "nanoid" -> {
            require(length in 4..64) { "Code length must be 4..64" }
            val alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_"
            buildString { repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) } }
        }
        else -> throw IllegalArgumentException("Unknown kind '$kind'. Use password, uuid, pin or code")
    }

    // ---------- text ----------

    data class TextStats(
        val characters: Int,
        val charactersNoSpaces: Int,
        val words: Int,
        val sentences: Int,
        val paragraphs: Int,
        val lines: Int,
        val readingMinutes: Double,
    )

    fun textStats(text: String): TextStats {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return TextStats(
            characters = text.length,
            charactersNoSpaces = text.count { !it.isWhitespace() },
            words = words,
            sentences = splitSentences(text, minChars = 1).size,
            paragraphs = text.split(Regex("\\n\\s*\\n")).count { it.isNotBlank() },
            lines = if (text.isEmpty()) 0 else text.count { it == '\n' } + 1,
            readingMinutes = words / WORDS_PER_MINUTE,
        )
    }

    fun splitSentences(text: String, minChars: Int = MIN_SENTENCE_CHARS): List<String> =
        text.replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?…])\\s+(?=[\\p{Lu}\\p{N}\"«(])"))
            .map { it.trim() }
            .filter { it.length >= minChars }

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "have", "are", "was", "were", "will",
        "и", "в", "на", "что", "это", "как", "для", "не", "по", "из", "у", "о", "с", "к", "а", "но",
        "он", "она", "они", "мы", "вы", "я", "то", "же", "бы", "так", "его", "её", "их", "быть",
    )

    /**
     * Extractive summary: scores sentences by how often their meaningful
     * words repeat in the text (plus a small bonus for early sentences) and
     * returns the best [maxSentences] in original order.
     */
    fun summarize(text: String, maxSentences: Int): List<String> {
        val sentences = splitSentences(text)
        if (sentences.size <= maxSentences) return sentences
        val frequencies = mutableMapOf<String, Int>()
        sentences.forEach { sentence ->
            wordsOf(sentence).forEach { frequencies[it] = (frequencies[it] ?: 0) + 1 }
        }
        val scored = sentences.mapIndexed { index, sentence ->
            val words = wordsOf(sentence)
            val score = if (words.isEmpty()) 0.0 else words.sumOf { frequencies[it]?.toDouble() ?: 0.0 } / words.size
            val positionBonus = 1.0 / (1.0 + index * POSITION_DECAY)
            Triple(index, sentence, score + positionBonus)
        }
        return scored.sortedByDescending { it.third }
            .take(maxSentences.coerceAtLeast(1))
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun wordsOf(sentence: String): List<String> =
        sentence.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in stopWords }

    // ---------- dates ----------

    private val dateTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun nowIn(zone: ZoneId): String =
        "${LocalDateTime.now(zone).format(dateTimeFormat)} (${zone.id}, UTC${offsetLabel(zone)})"

    private fun offsetLabel(zone: ZoneId): String {
        val offset = zone.rules.getOffset(Instant.now())
        return if (offset.totalSeconds == 0) "+00:00" else offset.toString()
    }

    /** Parses "yyyy-MM-dd", "yyyy-MM-dd HH:mm" or an ISO instant. */
    fun parseMoment(raw: String, zone: ZoneId): Instant {
        val text = raw.trim()
        return runCatching { Instant.parse(text) }.getOrElse {
            runCatching { LocalDateTime.parse(text.replace(' ', 'T')).atZone(zone).toInstant() }.getOrElse {
                runCatching { LocalDate.parse(text).atStartOfDay(zone).toInstant() }.getOrElse {
                    throw IllegalArgumentException("Cannot parse date '$raw'. Use yyyy-MM-dd, yyyy-MM-dd HH:mm or an ISO instant")
                }
            }
        }
    }

    fun describeDuration(duration: Duration): String {
        val sign = if (duration.isNegative) "-" else ""
        val total = duration.abs()
        val days = total.toDays()
        val hours = total.toHoursPart()
        val minutes = total.toMinutesPart()
        val seconds = total.toSecondsPart()
        val parts = buildList {
            if (days > 0) add("$days d")
            if (hours > 0) add("$hours h")
            if (minutes > 0) add("$minutes min")
            if (seconds > 0 || isEmpty()) add("$seconds s")
        }
        return sign + parts.joinToString(" ")
    }

    fun formatMoment(instant: Instant, zone: ZoneId): String =
        "${LocalDateTime.ofInstant(instant, zone).format(dateTimeFormat)} (${zone.id})"

    fun formatDate(instant: Instant, zone: ZoneId): String =
        LocalDate.ofInstant(instant, zone).format(dateFormat)

    private const val WORDS_PER_MINUTE = 180.0
    private const val MIN_SENTENCE_CHARS = 12
    private const val POSITION_DECAY = 0.15
}

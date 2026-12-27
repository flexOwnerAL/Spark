package dev.omma.md3agent.tools.utility

import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.chat.ChatTranscript
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.tools.ContextualTool
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolArgumentException
import dev.omma.md3agent.tools.ToolContext
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.booleanProperty
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.numberProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalBoolean
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private fun JsonObject.optionalDouble(name: String): Double? =
    (this[name] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }

class CalculateTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Evaluates an arithmetic expression exactly on the phone. Supports + - * / ^, parentheses, " +
            "postfix % (percent) and ! (factorial), constants pi, e, tau and functions sqrt, abs, sin, cos, tan, " +
            "asin, acos, atan, ln, log (base 10, or log(x, base)), exp, round, floor, ceil, min, max. Angles are radians. " +
            "Use it instead of doing arithmetic yourself whenever the result must be exact.",
        parameters = objectSchema(required = listOf("expression")) {
            stringProperty("expression", "For example \"(1200 * 18%) + sqrt(144)\" or \"2^10\"")
        },
    )

    override fun promptNote(settings: ToolSettings): String =
        "For exact arithmetic, percentages and unit conversions use the $NAME and ${ConvertUnitsTool.NAME} tools instead of calculating in your head."

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val expression = arguments.requireString("expression")
        val value = try {
            UtilityLogic.calculate(expression)
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Cannot evaluate \"$expression\"")
        }
        return ToolOutcome("$expression = ${UtilityLogic.formatNumber(value)}")
    }

    companion object {
        const val NAME = "calculate"
    }
}

class ConvertUnitsTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Converts a value between units of length, mass, volume, area, speed, data, time, pressure, " +
            "energy or temperature, exactly on the phone. Units include mm, cm, m, km, in, ft, mi, g, kg, lb, oz, " +
            "ml, l, gal, m2, ha, acre, m/s, km/h, mph, byte, kb, mb, gb, kib, mib, gib, ms, s, min, h, day, " +
            "pa, bar, atm, mmhg, j, kcal, kwh and c/f/k for temperature.",
        parameters = objectSchema(required = listOf("value", "from", "to")) {
            numberProperty("value", "The number to convert")
            stringProperty("from", "Unit to convert from, for example \"km\"")
            stringProperty("to", "Unit to convert to, for example \"mi\"")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val value = arguments.optionalDouble("value")
            ?: throw ToolArgumentException("A numeric parameter 'value' is required")
        val from = arguments.requireString("from")
        val to = arguments.requireString("to")
        val result = try {
            UtilityLogic.convertUnits(value, from, to)
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Cannot convert $from to $to")
        }
        return ToolOutcome(
            "${UtilityLogic.formatNumber(value)} $from = ${UtilityLogic.formatNumber(result)} $to",
        )
    }

    companion object {
        const val NAME = "convert_units"
    }
}

class EncodeDecodeTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Encodes or decodes text on the phone: base64, base64url, hex, url (percent-encoding), " +
            "rot13 or morse code. Decoding is the same tool with decode=true.",
        parameters = objectSchema(required = listOf("text", "format")) {
            stringProperty("text", "Text to encode, or encoded text to decode")
            stringProperty("format", "base64, base64url, hex, url, rot13 or morse")
            booleanProperty("decode", "True to decode instead of encode, default false")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val text = arguments.requireString("text")
        if (text.length > MAX_CHARS) throw ToolArgumentException("Text is longer than $MAX_CHARS characters")
        val result = try {
            UtilityLogic.encodeDecode(text, arguments.requireString("format"), arguments.optionalBoolean("decode") ?: false)
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Cannot process this text")
        }
        return ToolOutcome(result)
    }

    companion object {
        const val NAME = "encode_decode"
        private const val MAX_CHARS = 100_000
    }
}

class HashTextTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Computes a hash digest of a text on the phone. Algorithms: SHA-256 (default), SHA-512, " +
            "SHA-384, SHA-224, SHA-1, MD5. MD5 and SHA-1 are only for checksums, not for security.",
        parameters = objectSchema(required = listOf("text")) {
            stringProperty("text", "Text to hash (UTF-8)")
            stringProperty("algorithm", "SHA-256, SHA-512, SHA-384, SHA-224, SHA-1 or MD5; default SHA-256")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val algorithm = arguments.optionalString("algorithm") ?: "SHA-256"
        val digest = try {
            UtilityLogic.hashText(arguments.requireString("text"), algorithm)
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Unknown algorithm")
        }
        return ToolOutcome("$algorithm: $digest")
    }

    companion object {
        const val NAME = "hash_text"
    }
}

class GeneratePasswordTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Generates a strong random password, PIN, short code or UUID on the phone with a secure " +
            "random generator. Use it whenever the user needs a password or an ID instead of inventing one.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("kind", "password (default), pin, code or uuid")
            integerProperty("length", "Length: password 4-128 (default 16), pin 4-12 (default 6), code 4-64 (default 12)", minimum = 4, maximum = 128)
            booleanProperty("symbols", "Include symbols in a password, default true")
            booleanProperty("digits", "Include digits in a password, default true")
            booleanProperty("uppercase", "Include uppercase letters in a password, default true")
            integerProperty("count", "How many to generate, default 1", minimum = 1, maximum = MAX_COUNT)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val kind = arguments.optionalString("kind")?.lowercase() ?: "password"
        val count = (arguments.optionalInt("count") ?: 1).coerceIn(1, MAX_COUNT)
        val generated = try {
            List(count) {
                when (kind) {
                    "password" -> UtilityLogic.generatePassword(
                        length = (arguments.optionalInt("length") ?: DEFAULT_PASSWORD_LENGTH).coerceIn(4, 128),
                        symbols = arguments.optionalBoolean("symbols") ?: true,
                        digits = arguments.optionalBoolean("digits") ?: true,
                        uppercase = arguments.optionalBoolean("uppercase") ?: true,
                    )
                    "pin" -> UtilityLogic.generateId("pin", (arguments.optionalInt("length") ?: 6).coerceIn(4, 12))
                    "code", "nanoid" -> UtilityLogic.generateId("code", (arguments.optionalInt("length") ?: 12).coerceIn(4, 64))
                    "uuid" -> UtilityLogic.generateId("uuid", 0)
                    else -> throw IllegalArgumentException("Unknown kind '$kind'. Use password, pin, code or uuid")
                }
            }
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Cannot generate")
        }
        return ToolOutcome(generated.joinToString("\n"))
    }

    companion object {
        const val NAME = "generate_password"
        private const val DEFAULT_PASSWORD_LENGTH = 16
        private const val MAX_COUNT = 10
    }
}

class TextStatsTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Counts characters, words, sentences, paragraphs and lines in a text and estimates reading time, on the phone.",
        parameters = objectSchema(required = listOf("text")) {
            stringProperty("text", "The text to measure")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val stats = UtilityLogic.textStats(arguments.requireString("text"))
        return ToolOutcome(
            "Characters: ${stats.characters} (${stats.charactersNoSpaces} without spaces)\n" +
                "Words: ${stats.words}\nSentences: ${stats.sentences}\nParagraphs: ${stats.paragraphs}\n" +
                "Lines: ${stats.lines}\nReading time: about ${UtilityLogic.formatNumber(stats.readingMinutes)} min",
        )
    }

    companion object {
        const val NAME = "text_stats"
    }
}

class SummarizeTool(private val chats: ChatRepository) : ContextualTool {
    override val spec = ToolSpec(
        name = NAME,
        description = "Extracts the key sentences from a long text, or from this chat when no text is given, " +
            "on the phone. The result is verbatim sentences, not a rewritten summary: use it as material for " +
            "your own summary of a long text or chat, or show it as-is when the user wants the main points quickly.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("text", "Text to summarize; omit to summarize this chat")
            integerProperty("sentences", "How many key sentences to return, default $DEFAULT_SENTENCES", minimum = 1, maximum = MAX_SENTENCES)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings, context: ToolContext): ToolOutcome {
        val count = (arguments.optionalInt("sentences") ?: DEFAULT_SENTENCES).coerceIn(1, MAX_SENTENCES)
        val given = arguments.optionalString("text")
        val source = given ?: run {
            val spoken = ChatTranscript.spoken(chats.history(context.chatId))
            if (spoken.isEmpty()) return ToolOutcome("This chat has no messages to summarize yet")
            spoken.joinToString("\n") { it.content }
        }
        val summary = UtilityLogic.summarize(source, count)
        if (summary.isEmpty()) return ToolOutcome("Nothing to summarize: the text is too short")
        val origin = if (given == null) "Key sentences from this chat" else "Key sentences"
        return ToolOutcome(origin + ":\n" + summary.joinToString("\n") { "- $it" })
    }

    companion object {
        const val NAME = "summarize"
        private const val DEFAULT_SENTENCES = 5
        private const val MAX_SENTENCES = 20
    }
}

class DateTimeTool : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = NAME,
        description = "Dates and time on the phone. Actions: \"now\" (current time, optionally in a time zone like " +
            "\"Europe/Moscow\" or \"UTC\"), \"diff\" (time between from and to; to defaults to now), \"add\" (from plus " +
            "a duration like \"3d 4h 30m\", negative allowed), \"weekday\" (day of week of a date). Dates are " +
            "yyyy-MM-dd or yyyy-MM-dd HH:mm.",
        parameters = objectSchema(required = listOf("action")) {
            stringProperty("action", "now, diff, add or weekday")
            stringProperty("from", "Start date/time for diff, add and weekday")
            stringProperty("to", "End date/time for diff; defaults to now")
            stringProperty("duration", "For add: for example \"2d\", \"-3h 30m\", \"1w\"")
            stringProperty("timezone", "IANA time zone, for example \"Europe/Moscow\"; defaults to the phone's")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val zone = arguments.optionalString("timezone")?.let { raw ->
            runCatching { ZoneId.of(raw) }.getOrElse {
                throw ToolArgumentException("Unknown time zone \"$raw\"; use an IANA name like Europe/Moscow")
            }
        } ?: ZoneId.systemDefault()
        return try {
            when (arguments.requireString("action").lowercase()) {
                "now" -> ToolOutcome("Now: ${UtilityLogic.nowIn(zone)}")
                "weekday" -> {
                    val moment = UtilityLogic.parseMoment(arguments.requireString("from"), zone)
                    val day = moment.atZone(zone).dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
                    ToolOutcome("${UtilityLogic.formatDate(moment, zone)} is a $day")
                }
                "diff" -> {
                    val from = UtilityLogic.parseMoment(arguments.requireString("from"), zone)
                    val to = arguments.optionalString("to")?.let { UtilityLogic.parseMoment(it, zone) } ?: Instant.now()
                    val duration = Duration.between(from, to)
                    ToolOutcome(
                        "From ${UtilityLogic.formatMoment(from, zone)} to ${UtilityLogic.formatMoment(to, zone)}: " +
                            UtilityLogic.describeDuration(duration) +
                            " (${duration.toDays()} full days, ${duration.toHours()} full hours)",
                    )
                }
                "add" -> {
                    val from = arguments.optionalString("from")
                        ?.let { UtilityLogic.parseMoment(it, zone) } ?: Instant.now()
                    val duration = parseDuration(arguments.requireString("duration"))
                    val result = from.plus(duration)
                    ToolOutcome(
                        "${UtilityLogic.formatMoment(from, zone)} + ${UtilityLogic.describeDuration(duration)} = " +
                            UtilityLogic.formatMoment(result, zone),
                    )
                }
                else -> throw ToolArgumentException("Unknown action; use now, diff, add or weekday")
            }
        } catch (e: IllegalArgumentException) {
            throw ToolArgumentException(e.message ?: "Bad date or duration")
        }
    }

    private fun parseDuration(raw: String): Duration {
        val text = raw.trim().lowercase()
        val negative = text.startsWith("-")
        val body = text.removePrefix("-").removePrefix("+").trim()
        if (body.isEmpty()) throw IllegalArgumentException("Empty duration")
        var total = Duration.ZERO
        var consumed = 0
        for (match in DURATION_PART.findAll(body)) {
            val amount = match.groupValues[1].toLong()
            total += when (match.groupValues[2]) {
                "w" -> Duration.ofDays(amount * 7)
                "d" -> Duration.ofDays(amount)
                "h" -> Duration.ofHours(amount)
                "m" -> Duration.ofMinutes(amount)
                "s" -> Duration.ofSeconds(amount)
                else -> throw IllegalArgumentException("Unknown duration unit in \"$raw\"; use w, d, h, m, s")
            }
            consumed += match.value.length
        }
        if (consumed == 0 || body.replace(Regex("[\\s,]"), "").length != consumed) {
            throw IllegalArgumentException("Cannot parse duration \"$raw\"; use parts like \"3d 4h 30m\"")
        }
        return if (negative) total.negated() else total
    }

    companion object {
        const val NAME = "date_time"
        private val DURATION_PART = Regex("""(\d+)\s*([wdhms])""")
    }
}

package dev.omma.md3agent.llm.models

/**
 * Human names for model ids, whatever shape the provider sends:
 * `anthropic/claude-opus-4-5-20251101` → "Claude Opus 4.5",
 * `openai/gpt-5.2-codex` → "GPT-5.2 Codex",
 * `deepseek/deepseek-v4-flash:free` → "DeepSeek V4 Flash Free",
 * `big-pickle` → "Big Pickle".
 *
 * Order: exact dictionary → family rules → the provider's own name when it
 * already looks human → generic title-casing of the id tokens.
 */
object PrettyModelName {
    /**
     * @param id raw model id, with or without a `vendor/` prefix.
     * @param providerName the catalogue name, when the provider sent one.
     */
    fun pretty(id: String, providerName: String? = null): String {
        val rawId = id.trim()
        if (rawId.isEmpty()) return providerName?.trim().orEmpty()
        val parsed = parse(rawId)
        val fromId = DICTIONARY[parsed.leaf]
            ?: familyName(parsed.leaf)
            ?: providerName?.let(::humanProviderName)
            ?: genericName(parsed.leaf)
        return if (parsed.free && !fromId.endsWith(" Free", ignoreCase = true)) "$fromId Free" else fromId
    }

    /** True when [name] already reads like a human title rather than an id. */
    fun looksHuman(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || '/' in trimmed || ':' in trimmed) return false
        if (trimmed.any { it == ' ' }) return trimmed.any { it.isUpperCase() }
        return trimmed.first().isUpperCase() && '-' !in trimmed && '_' !in trimmed
    }

    private class Parsed(val leaf: String, val free: Boolean)

    private fun parse(id: String): Parsed {
        var leaf = id.substringAfterLast('/').lowercase()
        var free = false
        // OpenRouter-style routing suffixes: :free, :nitro, :floor, :online...
        if (':' in leaf) {
            val suffix = leaf.substringAfterLast(':')
            if (suffix == "free") free = true
            leaf = leaf.substringBeforeLast(':')
        }
        leaf = leaf.replace('_', '-').replace(' ', '-').replace(Regex("-+"), "-").trim('-')
        // SEA-LION is one brand token, not "Sea Lion" (PublicAI models).
        leaf = leaf.replace("sea-lion", "sealion")
        if (leaf.endsWith("-free")) {
            free = true
            leaf = leaf.removeSuffix("-free")
        }
        leaf = leaf
            .replace(DATE_SUFFIX, "")
            .replace(Regex("-(latest|current)$"), "")
            .trim('-')
        return Parsed(leaf, free)
    }

    private fun humanProviderName(name: String): String? {
        // Catalogues love "OpenAI: GPT-5.2" / "Anthropic: Claude Opus 4.5".
        val stripped = name.substringAfter(": ").trim()
            .replace(DATE_SUFFIX, "")
            .trim()
        return stripped.takeIf { looksHuman(it) }
    }

    private fun familyName(leaf: String): String? {
        for ((regex, format) in RULES) {
            val match = regex.matchEntire(leaf) ?: continue
            return format(match)
        }
        return null
    }

    /** Title-cases id tokens, keeping sizes, versions and acronyms readable. */
    private fun genericName(leaf: String): String =
        leaf.split('-').filter { it.isNotEmpty() }.joinToString(" ") { token -> prettyToken(token) }
            .ifBlank { leaf }

    private fun prettyToken(token: String): String {
        TOKEN_NAMES[token]?.let { return it }
        SIZE_TOKEN.matchEntire(token)?.let { return it.groupValues[1].uppercase() + it.groupValues[2].uppercase() }
        VERSION_TOKEN.matchEntire(token)?.let {
            return it.groupValues[1].uppercase() + it.groupValues[2]
        }
        if (token.all { it.isDigit() || it == '.' }) return token
        return token.replaceFirstChar { it.uppercase() }
    }

    /** "flash-lite" → "Flash-Lite", "non-reasoning" → "Non-Reasoning". */
    private fun suffixWords(rest: String): String =
        rest.trim('-')
            .replace("non-reasoning", "nonreasoning")
            .replace("flash-lite", "flashlite")
            .split('-').filter { it.isNotEmpty() }
            .joinToString(" ") { prettyToken(it) }

    private fun withSuffix(base: String, rest: String): String {
        val suffix = suffixWords(rest)
        return if (suffix.isEmpty()) base else "$base $suffix"
    }

    private val DATE_SUFFIX = Regex("[-@](?:\\d{8}|\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2})$")
    private val SIZE_TOKEN = Regex("([a-z]?\\d+(?:\\.\\d+)?)([bk])")
    private val VERSION_TOKEN = Regex("([a-z])(\\d+(?:\\.\\d+)?)")

    private val TOKEN_NAMES = mapOf(
        "gpt" to "GPT", "oss" to "OSS", "vl" to "VL", "ai" to "AI", "api" to "API",
        "it" to "IT", "moe" to "MoE", "hd" to "HD", "tts" to "TTS", "stt" to "STT",
        "r1" to "R1", "qwq" to "QwQ", "qvq" to "QVQ", "glm" to "GLM", "llm" to "LLM",
        "deepseek" to "DeepSeek", "qwen" to "Qwen", "kimi" to "Kimi", "grok" to "Grok",
        "claude" to "Claude", "gemini" to "Gemini", "gemma" to "Gemma", "llama" to "Llama",
        "mistral" to "Mistral", "minimax" to "MiniMax", "nemotron" to "Nemotron",
        "mimo" to "MiMo", "muse" to "Muse", "spark" to "Spark", "hy" to "Hy",
        "agnes" to "Agnes", "mai" to "MAI", "alia" to "ALIA", "sealion" to "SEA-LION",
        "bielik" to "Bielik", "apertus" to "Apertus", "subq" to "SubQ", "kling" to "Kling",
        "non" to "Non", "nonreasoning" to "Non-Reasoning", "flashlite" to "Flash-Lite", "instruct" to "Instruct", "thinking" to "Thinking",
        "preview" to "Preview", "exp" to "Experimental", "experimental" to "Experimental",
    )

    private val DICTIONARY = mapOf(
        // OpenCode Zen free models and friends.
        "big-pickle" to "Big Pickle",
        "beam" to "Beam",
        "iceman" to "Iceman",
        "tidepool-alpha" to "Tidepool Alpha",
        "seaglass-alpha" to "Seaglass Alpha",
        "flint-40b" to "Flint 40B",
        "hy4-flash" to "Hy4 Flash",
        // Meta Muse.
        "muse-spark" to "Muse Spark",
        "muse-spark-1.1" to "Muse Spark 1.1",
        "muse-image" to "Muse Image",
        // OpenAI odds and ends.
        "chatgpt-4o" to "ChatGPT-4o",
        "codex-mini" to "Codex Mini",
        "gpt-4o-mini" to "GPT-4o Mini",
        "gpt-4-turbo" to "GPT-4 Turbo",
        "dall-e-3" to "DALL·E 3",
        "dall-e-2" to "DALL·E 2",
        "whisper-1" to "Whisper",
        "whisper-large-v3" to "Whisper Large V3",
        "tts-1" to "TTS-1",
        "tts-1-hd" to "TTS-1 HD",
        // DeepSeek aliases.
        "deepseek-chat" to "DeepSeek Chat",
        "deepseek-reasoner" to "DeepSeek Reasoner",
        "deepseek-r1" to "DeepSeek R1",
        "deepseek-coder" to "DeepSeek Coder",
        // Google image aliases.
        "nano-banana" to "Nano Banana",
        "nano-banana-pro" to "Nano Banana Pro",
        "nano-banana-2" to "Nano Banana 2",
        // Kimi / Moonshot.
        "kimi-latest" to "Kimi Latest",
        "kimi-for-coding" to "Kimi for Coding",
        // Agnes odds and ends.
        "agnes-sys1-1.0" to "Agnes Sys1 1.0",
        "mai-replier" to "MAI Replier",
        "mai-replier-today" to "MAI Replier Today",
        // Perplexity.
        "sonar" to "Sonar",
        "sonar-pro" to "Sonar Pro",
        "sonar-reasoning" to "Sonar Reasoning",
        "sonar-reasoning-pro" to "Sonar Reasoning Pro",
        "sonar-deep-research" to "Sonar Deep Research",
        "r1-1776" to "R1 1776",
    )

    private fun rule(pattern: String, format: (MatchResult) -> String): Pair<Regex, (MatchResult) -> String> =
        Regex(pattern) to format

    private val RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        // ---- Anthropic Claude: claude-opus-4-5, claude-3-7-sonnet, claude-sonnet-4 ----
        rule("""claude-(opus|sonnet|haiku|fable|mythos)-(\d+)[.-](\d+)(-.+)?""") { m ->
            withSuffix("Claude ${m.groupValues[1].capitalized()} ${m.groupValues[2]}.${m.groupValues[3]}", m.groupValues[4])
        },
        rule("""claude-(\d+)[.-](\d+)-(opus|sonnet|haiku|fable|mythos)(-.+)?""") { m ->
            withSuffix("Claude ${m.groupValues[3].capitalized()} ${m.groupValues[1]}.${m.groupValues[2]}", m.groupValues[4])
        },
        rule("""claude-(opus|sonnet|haiku|fable|mythos)-(\d+(?:\.\d+)?)(-.+)?""") { m ->
            withSuffix("Claude ${m.groupValues[1].capitalized()} ${m.groupValues[2]}", m.groupValues[3])
        },
        rule("""claude-(\d+(?:\.\d+)?)-(opus|sonnet|haiku|fable|mythos)(-.+)?""") { m ->
            withSuffix("Claude ${m.groupValues[2].capitalized()} ${m.groupValues[1]}", m.groupValues[3])
        },
        rule("""claude-(.+)""") { m -> withSuffix("Claude", m.groupValues[1]) },

        // ---- OpenAI GPT / o-series / Codex / media ----
        rule("""gpt-oss-(\d+)b(-.+)?""") { m -> withSuffix("GPT-OSS ${m.groupValues[1]}B", m.groupValues[2]) },
        rule("""gpt-(\d+(?:\.\d+)?)([a-z])?(-.+)?""") { m ->
            // gpt-5.2, gpt-5.2-codex, gpt-4o, gpt-4o-mini, gpt-4.1-nano
            withSuffix("GPT-${m.groupValues[1]}${m.groupValues[2]}", m.groupValues[3])
        },
        rule("""gpt-image-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("GPT Image ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""gpt-(.+)""") { m -> withSuffix("GPT", m.groupValues[1]) },
        rule("""chatgpt-(\d+(?:\.\d+)?)([a-z])?(-.+)?""") { m ->
            withSuffix("ChatGPT-${m.groupValues[1]}${m.groupValues[2]}", m.groupValues[3])
        },
        rule("""o(\d+)(-.+)?""") { m -> withSuffix("o${m.groupValues[1]}", m.groupValues[2]) },
        rule("""codex-(.+)""") { m -> withSuffix("Codex", m.groupValues[1]) },
        rule("""sora-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Sora ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""dall-e-(\d+)""") { m -> "DALL·E ${m.groupValues[1]}" },

        // ---- Google Gemini / Gemma / Imagen / Veo ----
        rule("""gemini-(\d+(?:\.\d+)?)-(.+)""") { m -> withSuffix("Gemini ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""gemini-(.+)""") { m -> withSuffix("Gemini", m.groupValues[1]) },
        rule("""gemma-(\d+)n(-.+)?""") { m -> withSuffix("Gemma ${m.groupValues[1]}n", m.groupValues[2]) },
        rule("""gemma-?(\d+(?:\.\d+)?)(?:-(\d+)b)?(-.+)?""") { m ->
            val size = if (m.groupValues[2].isEmpty()) "" else " ${m.groupValues[2]}B"
            withSuffix("Gemma ${m.groupValues[1]}$size", m.groupValues[3].removeSuffix("-it"))
        },
        rule("""imagen-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Imagen ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""veo-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Veo ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""learnlm-(.+)""") { m -> withSuffix("LearnLM", m.groupValues[1]) },

        // ---- DeepSeek ----
        rule("""deepseek-v(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("DeepSeek V${m.groupValues[1]}", m.groupValues[2]) },
        rule("""deepseek-r(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("DeepSeek R${m.groupValues[1]}", m.groupValues[2]) },
        rule("""deepseek-(.+)""") { m -> withSuffix("DeepSeek", m.groupValues[1]) },

        // ---- Alibaba Qwen ----
        rule("""qwen(\d+(?:\.\d+)?)-(.+)""") { m -> withSuffix("Qwen${m.groupValues[1]}", m.groupValues[2]) },
        rule("""qwen(\d+(?:\.\d+)?)""") { m -> "Qwen${m.groupValues[1]}" },
        rule("""qwen-(.+)""") { m -> withSuffix("Qwen", m.groupValues[1]) },
        rule("""qwq-(\d+)b(-.+)?""") { m -> withSuffix("QwQ ${m.groupValues[1]}B", m.groupValues[2]) },
        rule("""qvq-(.+)""") { m -> withSuffix("QVQ", m.groupValues[1]) },
        rule("""wan(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Wan ${m.groupValues[1]}", m.groupValues[2]) },

        // ---- Z.ai GLM ----
        rule("""glm-(\d+(?:\.\d+)?)([a-z])?(-.+)?""") { m ->
            withSuffix("GLM-${m.groupValues[1]}${m.groupValues[2].uppercase()}", m.groupValues[3])
        },
        rule("""chatglm-(.+)""") { m -> withSuffix("ChatGLM", m.groupValues[1]) },
        rule("""cogview-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("CogView ${m.groupValues[1]}", m.groupValues[2]) },

        // ---- Moonshot Kimi ----
        rule("""kimi-k(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Kimi K${m.groupValues[1]}", m.groupValues[2]) },
        rule("""kimi-(.+)""") { m -> withSuffix("Kimi", m.groupValues[1]) },
        rule("""moonshot-v(\d+)-(\d+)k""") { m -> "Moonshot V${m.groupValues[1]} ${m.groupValues[2]}K" },

        // ---- xAI Grok ----
        rule("""grok-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Grok ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""grok-(.+)""") { m -> withSuffix("Grok", m.groupValues[1]) },

        // ---- Meta Muse / Llama ----
        rule("""muse-spark-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Muse Spark ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""muse-(.+)""") { m -> withSuffix("Muse", m.groupValues[1]) },
        rule("""(?:meta-)?llama-(\d+(?:\.\d+)?)-(\d+)b(-.+)?""") { m ->
            withSuffix("Llama ${m.groupValues[1]} ${m.groupValues[2]}B", m.groupValues[3])
        },
        rule("""(?:meta-)?llama-(\d+(?:\.\d+)?)(-.+)?""") { m ->
            withSuffix("Llama ${m.groupValues[1]}", m.groupValues[2])
        },

        // ---- Agnes: agnes-3.0-flash, agnes-image-2.5-flash, agnes-video-3.0-preview ----
        rule("""agnes-(\d+(?:\.\d+)?)-(.+)""") { m -> withSuffix("Agnes ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""agnes-(.+)""") { m -> withSuffix("Agnes", m.groupValues[1]) },

        // ---- Mistral family ----
        rule("""mistral-(\d+)[.-](\d+)(-.+)?""") { m ->
            withSuffix("Mistral ${m.groupValues[1]}.${m.groupValues[2]}", m.groupValues[3])
        },
        rule("""(mistral|magistral|devstral|codestral|pixtral|ministral|voxtral|mixtral)-(.+)""") { m ->
            withSuffix(m.groupValues[1].capitalized(), m.groupValues[2])
        },

        // ---- MiniMax / StepFun / Xiaomi MiMo / Nvidia Nemotron ----
        rule("""minimax-m(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("MiniMax M${m.groupValues[1]}", m.groupValues[2]) },
        rule("""minimax-(.+)""") { m -> withSuffix("MiniMax", m.groupValues[1]) },
        rule("""abab(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("ABAB ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""step-?(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Step ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""mimo-v(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("MiMo V${m.groupValues[1]}", m.groupValues[2]) },
        rule("""mimo-(.+)""") { m -> withSuffix("MiMo", m.groupValues[1]) },
        rule("""nemotron-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Nemotron ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""nemotron-(.+)""") { m -> withSuffix("Nemotron", m.groupValues[1]) },

        // ---- ByteDance Seed / Doubao, Tencent Hunyuan, Baidu ERNIE ----
        rule("""doubao-seed-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Doubao Seed ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""seedream-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Seedream ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""seedance-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Seedance ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""seed-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Seed ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""hunyuan-(.+)""") { m -> withSuffix("Hunyuan", m.groupValues[1]) },
        rule("""hy(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Hy${m.groupValues[1]}", m.groupValues[2]) },
        rule("""ernie-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("ERNIE ${m.groupValues[1]}", m.groupValues[2]) },

        // ---- Cohere / Microsoft Phi / Amazon Nova / others ----
        rule("""command-(.+)""") { m -> withSuffix("Command", m.groupValues[1]) },
        rule("""aya-(.+)""") { m -> withSuffix("Aya", m.groupValues[1]) },
        rule("""phi-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Phi ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""nova-(.+)""") { m -> withSuffix("Nova", m.groupValues[1]) },
        rule("""sonar-(.+)""") { m -> withSuffix("Sonar", m.groupValues[1]) },
        rule("""flux-(.+)""") { m -> withSuffix("FLUX", m.groupValues[1]) },
        rule("""stable-diffusion-(.+)""") { m -> withSuffix("Stable Diffusion", m.groupValues[1]) },
        rule("""sdxl(-.+)?""") { m -> withSuffix("SDXL", m.groupValues[1]) },
        rule("""yi-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Yi ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""internlm(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("InternLM${m.groupValues[1]}", m.groupValues[2]) },
        rule("""falcon-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Falcon ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""solar-(.+)""") { m -> withSuffix("Solar", m.groupValues[1]) },
        rule("""exaone-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("EXAONE ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""jamba-(\d+(?:\.\d+)?)(-.+)?""") { m -> withSuffix("Jamba ${m.groupValues[1]}", m.groupValues[2]) },
        rule("""reka-(.+)""") { m -> withSuffix("Reka", m.groupValues[1]) },
    )

    private fun String.capitalized(): String = replaceFirstChar { it.uppercase() }
}

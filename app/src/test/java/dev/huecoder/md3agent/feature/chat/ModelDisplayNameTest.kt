package dev.omma.md3agent.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDisplayNameTest {
    @Test
    fun `compact date is dropped and the name is pretty`() {
        assertEquals("Claude Sonnet 4.5", ModelDisplayName.short("claude-sonnet-4-5-20250929"))
    }

    @Test
    fun `dashed date is dropped`() {
        assertEquals("GPT-4o", ModelDisplayName.short("gpt-4o-2024-08-06"))
    }

    @Test
    fun `at sign date is dropped`() {
        assertEquals("Claude Opus 3", ModelDisplayName.short("claude-3-opus@20240229"))
    }

    @Test
    fun `vendor prefix and free suffix`() {
        assertEquals("DeepSeek V4 Flash Free", ModelDisplayName.pretty("deepseek/deepseek-v4-flash:free"))
        assertEquals("Big Pickle", ModelDisplayName.pretty("big-pickle"))
        assertEquals("Nemotron 3.5 Super VL Free", ModelDisplayName.pretty("nemotron-3.5-super-vl-free"))
    }

    @Test
    fun `current families get human names`() {
        assertEquals("GPT-5.2 Codex", ModelDisplayName.pretty("openai/gpt-5.2-codex"))
        assertEquals("o4 Mini", ModelDisplayName.pretty("o4-mini"))
        assertEquals("Claude Opus 4.5", ModelDisplayName.pretty("anthropic/claude-opus-4-5"))
        assertEquals("Gemini 3 Pro Preview", ModelDisplayName.pretty("google/gemini-3-pro-preview"))
        assertEquals("Qwen3 Coder 480B A35B Instruct", ModelDisplayName.pretty("qwen/qwen3-coder-480b-a35b-instruct"))
        assertEquals("GLM-4.6", ModelDisplayName.pretty("z-ai/glm-4.6"))
        assertEquals("Kimi K2 Thinking", ModelDisplayName.pretty("moonshotai/kimi-k2-thinking"))
        assertEquals("Grok 4.1 Fast Non-Reasoning", ModelDisplayName.pretty("x-ai/grok-4.1-fast-non-reasoning"))
        assertEquals("Muse Spark", ModelDisplayName.pretty("meta/muse-spark"))
    }

    @Test
    fun `preset provider models from their api lists get human names`() {
        // Agnes
        assertEquals("Agnes 3.0 Flash", ModelDisplayName.pretty("agnes-3.0-flash"))
        assertEquals("Agnes 2.5 Pro Alpha", ModelDisplayName.pretty("agnes-2.5-pro-alpha"))
        assertEquals("Agnes Image 2.5 Flash", ModelDisplayName.pretty("agnes-image-2.5-flash"))
        assertEquals("Agnes Video 3.0 Preview", ModelDisplayName.pretty("agnes-video-3.0-preview"))
        // OpenZako
        assertEquals("MAI Replier", ModelDisplayName.pretty("mai_replier"))
        assertEquals("MAI Replier Today", ModelDisplayName.pretty("mai_replier_today"))
        // PublicAI
        assertEquals("ALIA 40B Instruct", ModelDisplayName.pretty("BSC-LT/ALIA-40b-instruct"))
        assertEquals("Gemma SEA-LION V4 27B IT", ModelDisplayName.pretty("aisingapore/Gemma-SEA-LION-v4-27B-IT"))
        assertEquals("Nemotron SEA-LION V4.8 120B A12B", ModelDisplayName.pretty("aisingapore/Nemotron-SEA-LION-v4.8-120B-A12B"))
        assertEquals("Qwen SEA-LION V5 397B A17B", ModelDisplayName.pretty("aisingapore/Qwen-SEA-LION-v5-397B-A17B"))
        assertEquals("Bielik 11B V3.2 Instruct", ModelDisplayName.pretty("speakleash/Bielik-11B-v3.2-Instruct"))
        assertEquals("Apertus 8B Instruct", ModelDisplayName.pretty("swiss-ai/apertus-8b-instruct"))
        assertEquals("Apertus V1.5 70B", ModelDisplayName.pretty("swiss-ai/apertus-v1.5-70b"))
        // Bynara
        assertEquals("DeepSeek V4.1 Flash Fast", ModelDisplayName.pretty("deepseek-v4.1-flash-fast", "DeepSeek v4.1 Flash 1017 Fast"))
        assertEquals("GLM-5.3 Flash Free", ModelDisplayName.pretty("glm-5.3-flash-free"))
        assertEquals("GPT-6 Luna Free", ModelDisplayName.pretty("gpt-6-luna-free"))
        assertEquals("Claude Opus 5.6", ModelDisplayName.pretty("claude-opus-5.6"))
        assertEquals("Mistral 5.0 Nano", ModelDisplayName.pretty("mistral-5-0-nano"))
        assertEquals("Mistral Medium Free", ModelDisplayName.pretty("mistral-medium-free"))
        assertEquals("SubQ Savant 1.5", ModelDisplayName.pretty("subq-savant-1.5"))
        assertEquals("Kling V4 Flash", ModelDisplayName.pretty("kling-v4-flash"))
    }

    @Test
    fun `provider name wins when the id is unknown`() {
        assertEquals("Odd Name", ModelDisplayName.pretty("vendor/odd-name", "Vendor: Odd Name"))
    }

    @Test
    fun `pretty names stay pretty`() {
        assertEquals("Claude Opus 4.5", ModelDisplayName.short("Claude Opus 4.5"))
        assertEquals("Big Pickle", ModelDisplayName.short("Big Pickle"))
    }

    @Test
    fun `a bare date is not erased`() {
        assertEquals("20250929", ModelDisplayName.short("20250929"))
    }
}

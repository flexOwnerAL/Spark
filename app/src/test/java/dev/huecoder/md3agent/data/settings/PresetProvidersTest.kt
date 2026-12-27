package dev.omma.md3agent.data.settings

import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.data.settings.ProviderProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetProvidersTest {
    private fun preset(id: String) = PresetProviders.ALL.first { it.id == id }

    @Test
    fun `agnes is one provider with three rotation keys`() {
        val agnes = preset(PresetProviders.AGNES_ID)
        assertEquals("Agnes", agnes.name)
        assertEquals(3, agnes.allApiKeys.size)
        assertEquals(3, agnes.allApiKeys.distinct().size)
        assertEquals(listOf("Agnes", "Bynara", "PublicAI", "OpenZako"), PresetProviders.ALL.map { it.name })
        assertTrue(PresetProviders.ALL.all { it.allApiKeys.isNotEmpty() })
    }

    @Test
    fun `default model is picked from the fetched list by priority`() {
        val agnes = preset(PresetProviders.AGNES_ID)
        val fetched = listOf("agnes-2.5-flash", "agnes-3.0-pro", "agnes-image-2.5-flash", "agnes-3.0-flash")
        assertEquals("agnes-3.0-flash", PresetProviders.pickDefaultModel(agnes, fetched))
        // Priority id missing from the API list: the next preferred one wins.
        assertEquals("agnes-2.5-flash", PresetProviders.pickDefaultModel(agnes, fetched - "agnes-3.0-flash"))
    }

    @Test
    fun `bynara default prefers free models from the fetched list`() {
        val bynara = preset(PresetProviders.BYNARA_ID)
        val fetched = listOf("deepseek-v4.1-flash-fast", "gpt-6-luna-free", "glm-5.3-flash-free", "veo-3.1")
        assertEquals("glm-5.3-flash-free", PresetProviders.pickDefaultModel(bynara, fetched))
    }

    @Test
    fun `fallback skips image and video models`() {
        val agnes = preset(PresetProviders.AGNES_ID)
        assertEquals(
            "some-chat-model",
            PresetProviders.pickDefaultModel(agnes, listOf("agnes-video-3.0-preview", "agnes-image-2.5-flash", "some-chat-model")),
        )
        assertNull(PresetProviders.pickDefaultModel(agnes, listOf("agnes-video-3.0-preview")))
        assertNull(PresetProviders.pickDefaultModel(agnes, emptyList()))
    }

    @Test
    fun `candidates keep priority order and accept a hand-added provider for the same host`() {
        val manualBynara = ProviderProfile(id = "mine", name = "My Bynara", baseUrl = "https://router.bynara.id/v1", apiKey = "k")
        val candidates = PresetProviders.candidates(listOf(manualBynara, preset(PresetProviders.AGNES_ID)))
        assertEquals(listOf(PresetProviders.AGNES_ID, "mine"), candidates.map { it.id })
    }

    @Test
    fun `browser user agent hosts are the cloudflare ones`() {
        assertTrue(PresetProviders.needsBrowserUserAgent("https://api.publicai.co/v1"))
        assertTrue(PresetProviders.needsBrowserUserAgent("https://openzako.ai/v1"))
        assertTrue(PresetProviders.needsBrowserUserAgent("https://router.bynara.id/v1"))
        assertTrue(!PresetProviders.needsBrowserUserAgent("https://api.agnes-ai.cn/v1"))
        assertTrue(!PresetProviders.needsBrowserUserAgent("https://api.openai.com/v1"))
    }
}

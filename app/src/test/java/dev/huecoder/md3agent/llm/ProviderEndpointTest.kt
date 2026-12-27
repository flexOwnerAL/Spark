package dev.omma.md3agent.llm

import dev.omma.md3agent.data.settings.HeaderEntry
import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.net.ApiKeyRotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderEndpointTest {
    private fun request(provider: ProviderProfile) =
        ProviderEndpoint(provider).authorizedRequest("models").get().build()

    @Test
    fun `cloudflare preset hosts get a browser user agent`() {
        for (baseUrl in listOf("https://api.publicai.co/v1", "https://openzako.ai/v1", "https://router.bynara.id/v1")) {
            val built = request(ProviderProfile(id = "p", name = "P", baseUrl = baseUrl, apiKey = "k"))
            assertEquals(baseUrl, PresetProviders.BROWSER_USER_AGENT, built.header("User-Agent"))
        }
    }

    @Test
    fun `other hosts keep the default user agent and a custom one wins`() {
        val plain = request(ProviderProfile(id = "p", name = "P", baseUrl = "https://api.agnes-ai.cn/v1", apiKey = "k"))
        assertNull(plain.header("User-Agent"))

        val custom = request(
            ProviderProfile(
                id = "p",
                name = "P",
                baseUrl = "https://router.bynara.id/v1",
                apiKey = "k",
                extraHeaders = listOf(HeaderEntry("User-Agent", "Custom/1.0")),
            ),
        )
        assertEquals("Custom/1.0", custom.header("User-Agent"))
    }

    @Test
    fun `multi-key provider tags the request with every key for rotation`() {
        val built = request(
            ProviderProfile(
                id = "p",
                name = "Agnes",
                baseUrl = "https://api.agnes-ai.cn/v1",
                apiKey = "key-1",
                apiKeys = listOf("key-2", "key-3"),
            ),
        )
        assertEquals("Bearer key-1", built.header("Authorization"))
        val rotation = built.tag(ApiKeyRotation::class.java)
        assertEquals(listOf("key-1", "key-2", "key-3"), rotation?.keys)
        assertEquals("Authorization", rotation?.headerName)
        assertEquals("Bearer ", rotation?.valuePrefix)
    }

    @Test
    fun `single-key provider has no rotation tag`() {
        val built = request(ProviderProfile(id = "p", name = "P", baseUrl = "https://example.test/v1", apiKey = "k"))
        assertNull(built.tag(ApiKeyRotation::class.java))
    }
}

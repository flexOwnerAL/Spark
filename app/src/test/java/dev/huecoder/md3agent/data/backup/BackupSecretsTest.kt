package dev.omma.md3agent.data.backup

import dev.omma.md3agent.data.settings.AgentSettings
import dev.omma.md3agent.data.settings.AppSettings
import dev.omma.md3agent.data.settings.ChatSettings
import dev.omma.md3agent.data.settings.CustomSearch
import dev.omma.md3agent.data.settings.FetchSettings
import dev.omma.md3agent.data.settings.HeaderEntry
import dev.omma.md3agent.data.settings.InterfaceSettings
import dev.omma.md3agent.data.settings.IpRotationSettings
import dev.omma.md3agent.data.settings.McpOAuthSession
import dev.omma.md3agent.data.settings.McpServer
import dev.omma.md3agent.data.settings.MemorySettings
import dev.omma.md3agent.data.settings.ModelSelection
import dev.omma.md3agent.data.settings.NetworkSettings
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.data.settings.SearchSettings
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.data.settings.VoiceProvider
import dev.omma.md3agent.data.settings.VoiceSettings
import dev.omma.md3agent.plugins.PluginManifest
import dev.omma.md3agent.plugins.PluginToolSpec
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSecretsTest {
    private fun settingsWithSecrets() = AppSettings(
        providers = listOf(
            ProviderProfile(
                id = "p1",
                name = "Provider",
                baseUrl = "https://api.example.com/v1",
                apiKey = "sk-provider-secret",
                apiKeys = listOf("sk-provider-secret-2"),
                extraHeaders = listOf(
                    HeaderEntry("Authorization", "Bearer sk-header-secret"),
                    HeaderEntry("X-Custom", "keep-me"),
                ),
            ),
        ),
        activeSelection = ModelSelection("p1", "model-1"),
        agents = AgentSettings(),
        network = NetworkSettings(),
        tools = ToolSettings(
            search = SearchSettings(
                apiKey = "search-secret",
                custom = CustomSearch(
                    apiKey = "custom-search-secret",
                    headers = listOf(HeaderEntry("X-Api-Key", "custom-header-secret")),
                ),
            ),
            fetch = FetchSettings(jinaApiKey = "jina-secret", customApiKey = "fetch-secret"),
            mcpServers = listOf(
                McpServer(
                    id = "m1",
                    name = "MCP",
                    url = "https://mcp.example.com",
                    apiKey = "mcp-secret",
                    headers = listOf(HeaderEntry("Authorization", "Bearer mcp-header-secret")),
                    oauth = McpOAuthSession(
                        clientId = "client",
                        clientSecret = "oauth-client-secret",
                        tokenEndpoint = "https://mcp.example.com/token",
                        accessToken = "oauth-access-secret",
                        refreshToken = "oauth-refresh-secret",
                    ),
                ),
            ),
            memory = MemorySettings(embeddingApiKey = "embedding-secret"),
        ),
        chat = ChatSettings(),
        voice = VoiceSettings(
            providers = listOf(
                VoiceProvider(
                    id = "v1",
                    name = "Voice",
                    baseUrl = "https://voice.example.com/v1",
                    apiKey = "voice-secret",
                ),
            ),
        ),
        ui = InterfaceSettings(),
        ipRotation = IpRotationSettings(changeUrl = "https://example.com/change?token=ip-secret"),
    )

    @Test
    fun `sanitized backup contains no secrets at all`() {
        val sanitized = BackupSecrets.sanitize(settingsWithSecrets())
        val encoded = Json { encodeDefaults = true }
            .encodeToString(BackupSettings.serializer(), sanitized)
        listOf(
            "sk-provider-secret", "sk-header-secret", "search-secret", "custom-search-secret",
            "custom-header-secret", "jina-secret", "fetch-secret", "mcp-secret",
            "mcp-header-secret", "oauth-client-secret", "oauth-access-secret",
            "oauth-refresh-secret", "embedding-secret", "voice-secret", "ip-secret",
        ).forEach { secret ->
            assertFalse("backup leaked $secret", secret in encoded)
        }
        // Non-secret data survives: provider identity, custom header, selection.
        assertTrue("api.example.com" in encoded)
        assertTrue("keep-me" in encoded)
        assertEquals("p1", sanitized.activeProviderId)
        assertEquals("model-1", sanitized.activeModelId)
    }

    @Test
    fun `import merges device keys back and ignores backup secrets`() {
        val current = settingsWithSecrets()
        val imported = BackupSecrets.sanitize(current).let { clean ->
            // A hostile/hand-edited backup smuggling its own keys:
            clean.copy(
                providers = clean.providers.map { it.copy(apiKey = "sk-attacker") },
            )
        }
        val restored = BackupSecrets.restoreSecrets(imported, current)
        assertEquals("sk-provider-secret", restored.providers.single().apiKey)
        assertEquals(listOf("sk-provider-secret-2"), restored.providers.single().apiKeys)
        assertEquals("voice-secret", restored.voice.providers.single().apiKey)
        assertEquals("mcp-secret", restored.tools.mcpServers.single().apiKey)
        assertEquals("oauth-access-secret", restored.tools.mcpServers.single().oauth?.accessToken)
        assertEquals("embedding-secret", restored.tools.memory.embeddingApiKey)
    }

    @Test
    fun `plugin auth headers are stripped from backups`() {
        val manifest = PluginManifest(
            id = "dev.example.plugin",
            name = "Example",
            tools = listOf(
                PluginToolSpec(
                    name = "lookup",
                    description = "Lookup",
                    url = "https://api.example.com/{q}",
                    headers = mapOf("Authorization" to "Bearer plugin-secret", "Accept" to "application/json"),
                ),
            ),
        )
        val cleaned = BackupSecrets.sanitizePlugin(manifest)
        assertEquals(mapOf("Accept" to "application/json"), cleaned.tools.single().headers)
    }
}

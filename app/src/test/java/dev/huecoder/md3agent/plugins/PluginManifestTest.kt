package dev.omma.md3agent.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManifestTest {
    private fun manifest(toolsJson: String, permissions: String = """["network"]"""): ByteArray = """
        {
          "id": "dev.example.test",
          "name": "Test",
          "version": "1.0.0",
          "description": "Test plugin",
          "permissions": $permissions,
          "tools": $toolsJson
        }
    """.trimIndent().encodeToByteArray()

    private val httpTool = """
        [{
          "name": "lookup_city",
          "description": "Looks a city up",
          "type": "http",
          "method": "GET",
          "url": "https://api.example.com/cities/{city}",
          "parameters": {"type": "object", "properties": {"city": {"type": "string"}}, "required": ["city"]}
        }]
    """

    @Test
    fun `valid http and prompt manifests parse`() {
        val parsed = PluginManifests.parse(manifest(httpTool))
        assertEquals("dev.example.test", parsed.id)
        assertTrue(parsed.needsNetwork)

        val prompt = PluginManifests.parse(
            manifest(
                """[{"name": "shout", "description": "Shout", "type": "prompt",
                   "prompt": "Shout: {text}",
                   "parameters": {"type": "object", "properties": {"text": {"type": "string"}}, "required": ["text"]}}]""",
                permissions = "[]",
            ),
        )
        assertFalse(prompt.needsNetwork)
    }

    @Test
    fun `http tool without network permission is rejected`() {
        assertThrows(PluginException::class.java) {
            PluginManifests.parse(manifest(httpTool, permissions = "[]"))
        }
    }

    @Test
    fun `plain http, private hosts and host placeholders are rejected`() {
        val http = httpTool.replace("https://api.example.com", "http://api.example.com")
        assertThrows(PluginException::class.java) { PluginManifests.parse(manifest(http)) }

        val privateHost = httpTool.replace("api.example.com", "192.168.1.10")
        assertThrows(PluginException::class.java) { PluginManifests.parse(manifest(privateHost)) }

        val localhost = httpTool.replace("api.example.com", "localhost")
        assertThrows(PluginException::class.java) { PluginManifests.parse(manifest(localhost)) }

        val hostPlaceholder = httpTool.replace("api.example.com", "{city}.example.com")
        assertThrows(PluginException::class.java) { PluginManifests.parse(manifest(hostPlaceholder)) }
    }

    @Test
    fun `undeclared placeholders and unknown permissions are rejected`() {
        val undeclared = httpTool.replace("{city}", "{town}")
        assertThrows(PluginException::class.java) { PluginManifests.parse(manifest(undeclared)) }

        assertThrows(PluginException::class.java) {
            PluginManifests.parse(manifest(httpTool, permissions = """["network", "files"]"""))
        }
    }

    @Test
    fun `built-in plugins pass validation`() {
        BuiltInPlugins.all.forEach { PluginManifests.validate(it) }
        assertEquals(2, BuiltInPlugins.all.size)
        assertTrue(BuiltInPlugins.github.tools.all { it.isHttp })
        assertTrue(BuiltInPlugins.writing.tools.all { it.isPrompt })
    }

    @Test
    fun `public host check covers ip ranges`() {
        assertTrue(PluginManifests.isPublicHost("api.github.com"))
        assertTrue(PluginManifests.isPublicHost("8.8.8.8"))
        assertFalse(PluginManifests.isPublicHost("10.0.0.5"))
        assertFalse(PluginManifests.isPublicHost("172.16.0.1"))
        assertFalse(PluginManifests.isPublicHost("127.0.0.1"))
        assertFalse(PluginManifests.isPublicHost("::1"))
        assertFalse(PluginManifests.isPublicHost("printer.local"))
    }
}

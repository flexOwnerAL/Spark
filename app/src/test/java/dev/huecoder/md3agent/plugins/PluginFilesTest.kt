package dev.omma.md3agent.plugins

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginFilesTest {
    @Test
    fun `plugin and legacy sparkplugin names are accepted`() {
        assertTrue(PluginFiles.isPluginFileName("weather.plugin"))
        assertTrue(PluginFiles.isPluginFileName("weather.sparkplugin"))
        assertTrue(PluginFiles.isPluginFileName("Weather.PLUGIN"))
        assertFalse(PluginFiles.isPluginFileName("weather.json"))
        assertFalse(PluginFiles.isPluginFileName("weather.plugin.txt"))
        assertTrue(PluginFiles.isLegacyFileName("weather.sparkplugin"))
        assertFalse(PluginFiles.isLegacyFileName("weather.plugin"))
    }

    @Test
    fun `install source validation`() {
        PluginFiles.requireSupportedName("weather.plugin")
        PluginFiles.requireSupportedName("weather.sparkplugin")
        PluginFiles.requireSupportedName("https://example.com/plugins/weather.plugin?dl=1")
        PluginFiles.requireSupportedName("https://example.com/plugins/weather")
        PluginFiles.requireSupportedName("backup")
        assertThrows(PluginException::class.java) {
            PluginFiles.requireSupportedName("notes.txt")
        }
        assertThrows(PluginException::class.java) {
            PluginFiles.requireSupportedName("https://example.com/plugins/weather.zip")
        }
    }
}

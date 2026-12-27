package dev.omma.md3agent.plugins

/**
 * Plugin file naming: `.plugin` is the current extension, `.sparkplugin`
 * is the legacy one that stays readable and installable. Note that
 * ".sparkplugin" also ends with ".plugin", so every check tests the
 * legacy suffix first.
 */
object PluginFiles {
    const val EXTENSION = ".plugin"
    const val LEGACY_EXTENSION = ".sparkplugin"

    fun isPluginFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(LEGACY_EXTENSION) || lower.endsWith(EXTENSION)
    }

    fun isLegacyFileName(name: String): Boolean = name.lowercase().endsWith(LEGACY_EXTENSION)

    /**
     * Validates a picked file name or URL path. Extensionless names pass
     * (the manifest content is validated separately); a present extension
     * must be a plugin one, so picking a random .txt/.zip fails with a
     * clear message instead of a JSON parse error.
     */
    fun requireSupportedName(source: String) {
        val name = source.substringBefore('?').substringBefore('#')
            .substringAfterLast('/')
            .trim()
        if (name.isEmpty() || '.' !in name) return
        if (!isPluginFileName(name)) {
            throw PluginException(
                "«$name» — не плагин: нужен файл .plugin (старые .sparkplugin тоже подходят)",
            )
        }
    }
}

package dev.omma.md3agent.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JailbreakSettingsTest {
    private val builtIn = JailbreakCatalog.all.first()

    @Test
    fun `saving an edited built-in does not duplicate its id`() {
        val edited = builtIn.copy(name = "Mine", prompt = "edited")
        val settings = JailbreakSettings().upsert(edited)

        val available = settings.available()
        assertEquals(1, available.count { it.id == builtIn.id })
        assertEquals("Mine", settings.find(builtIn.id)?.name)
        assertFalse(settings.find(builtIn.id)!!.builtIn)
        assertEquals(available.size, available.map { it.id }.distinct().size)
    }

    @Test
    fun `already stored duplicate ids are healed in available`() {
        // Shape written by the old editor: the built-in plus a custom copy
        // with the same id and builtIn = true. This crashed the tab.
        val broken = JailbreakSettings(custom = listOf(builtIn.copy(name = "Mine")))
        val available = broken.available()
        assertEquals(1, available.count { it.id == builtIn.id })
        assertEquals("Mine", broken.find(builtIn.id)?.name)
        assertEquals(available.size, available.map { it.id }.distinct().size)
    }

    @Test
    fun `duplicate custom ids keep the last copy`() {
        val preset = JailbreakPreset(id = "x", name = "Old", prompt = "a")
        val settings = JailbreakSettings(custom = listOf(preset, preset.copy(name = "New")))
        assertEquals(1, settings.available().count { it.id == "x" })
        assertEquals("New", settings.find("x")?.name)
    }

    @Test
    fun `deleting a custom override brings the built-in back`() {
        val settings = JailbreakSettings(sessionPresets = mapOf("chat" to builtIn.id))
            .upsert(builtIn.copy(name = "Mine"))
            .remove(builtIn.id)
        assertEquals(builtIn.name, settings.find(builtIn.id)?.name)
        assertTrue(settings.find(builtIn.id)!!.builtIn)
        assertEquals(builtIn.id, settings.sessionPresets["chat"])
    }

    @Test
    fun `deleting a plain built-in hides it and clears sessions`() {
        val settings = JailbreakSettings(sessionPresets = mapOf("chat" to builtIn.id)).remove(builtIn.id)
        assertEquals(null, settings.find(builtIn.id))
        assertTrue(settings.sessionPresets.isEmpty())
    }

    private val entry = RemotePresetRef(path = "OpenAI/gpt.md", name = "gpt", provider = "OpenAI")

    @Test
    fun `legacy default repository migrates to the built-in source with its cache`() {
        val settings = JailbreakSettings(presetRepoCache = listOf(entry), presetRepoCacheAt = 42)
        val sources = settings.sources()
        assertEquals(1, sources.size)
        assertTrue(sources.single().builtIn)
        assertEquals(PresetSource.BUILT_IN_NAME, sources.single().displayName)
        assertEquals(listOf(entry), sources.single().cache)
        assertEquals(42L, sources.single().cacheAt)
    }

    @Test
    fun `legacy custom repository becomes a user source next to the built-in`() {
        val settings = JailbreakSettings(
            presetRepoUrl = "https://github.com/someone/prompts",
            presetRepoCache = listOf(entry),
        )
        val sources = settings.sources()
        assertEquals(2, sources.size)
        assertTrue(sources[0].builtIn)
        assertEquals("someone/prompts", sources[1].displayName)
        assertEquals(listOf(entry), sources[1].cache)
        // The first source change materializes the migration and mirrors the
        // built-in back into the legacy fields.
        val stored = settings.setSourceEnabled(sources[1].id, false)
        assertEquals(2, stored.presetSources.size)
        assertEquals(PresetRepo.DEFAULT_URL, stored.presetRepoUrl)
        assertFalse(stored.sources()[1].enabled)
    }

    @Test
    fun `adding the same repository twice keeps one source and re-enables it`() {
        val added = JailbreakSettings().addSource("Someone/Prompts")
        val id = added.sources()[1].id
        val disabled = added.setSourceEnabled(id, false)
        val readded = disabled.addSource("https://github.com/someone/prompts.git")
        assertEquals(2, readded.sources().size)
        assertTrue(readded.sources()[1].enabled)
        // The built-in repository added by hand is the built-in source, not a copy.
        val builtinAgain = readded.addSource(PresetRepo.DEFAULT_URL)
        assertEquals(2, builtinAgain.sources().size)
        assertEquals(1, builtinAgain.sources().count { it.builtIn })
    }

    @Test
    fun `built-in source cannot be deleted but can be disabled`() {
        val settings = JailbreakSettings(presetRepoCache = listOf(entry))
        assertEquals(1, settings.removeSource(PresetSource.BUILT_IN_ID).sources().size)
        val disabled = settings.setSourceEnabled(PresetSource.BUILT_IN_ID, false)
        assertTrue(disabled.remoteEntries().isEmpty())
        assertEquals(1, disabled.sources().size)
    }

    @Test
    fun `remote entries merge enabled sources without duplicate keys`() {
        val settings = JailbreakSettings(presetRepoCache = listOf(entry, entry))
            .addSource("someone/prompts")
            .let { it.updateSourceCache(it.sources()[1].id, listOf(entry, entry), 1) }
        val entries = settings.remoteEntries()
        // Same path in two sources is two entries; repeats inside a cache collapse.
        assertEquals(2, entries.size)
        assertEquals(2, entries.map { it.source.id to it.ref.path }.distinct().size)
        val oneDisabled = settings.setSourceEnabled(settings.sources()[1].id, false)
        assertEquals(1, oneDisabled.remoteEntries().size)
    }

    @Test
    fun `importing the same path from two sources keeps both presets`() {
        var settings = JailbreakSettings().addSource("someone/prompts")
        val builtin = settings.sources()[0]
        val other = settings.sources()[1]
        settings = settings.importRemote(builtin, entry, "from builtin")
        settings = settings.importRemote(other, entry, "from other")
        assertEquals(2, settings.custom.size)
        assertTrue(settings.isImported(builtin, entry))
        assertTrue(settings.isImported(other, entry))
        // Re-import updates in place instead of duplicating.
        settings = settings.importRemote(other, entry, "from other v2")
        assertEquals(2, settings.custom.size)
        assertEquals("from other v2", settings.find(settings.remotePresetId(other, entry))?.prompt)
    }

    @Test
    fun `re-import reuses the legacy preset id from before multi-source`() {
        val legacy = PresetRepo.toPreset(entry, "old import")
        val settings = JailbreakSettings(custom = listOf(legacy)).addSource("someone/prompts")
        val other = settings.sources()[1]
        val updated = settings.importRemote(other, entry, "new text")
        assertEquals(1, updated.custom.size)
        assertEquals(legacy.id, updated.custom.single().id)
        assertEquals("new text", updated.custom.single().prompt)
    }

    @Test
    fun `search matches every word across name and description`() {
        val preset = JailbreakPreset(id = "x", name = "Deep Think", prompt = "body", description = "Reasoning mode")
        assertTrue(preset.matchesQuery("deep reasoning"))
        assertTrue(preset.matchesQuery("  DEEP   think "))
        assertFalse(preset.matchesQuery("deep missing"))
        assertTrue(preset.matchesQuery(""))
        val remote = RemotePresetEntry(PresetSource.builtIn(), entry)
        assertTrue(remote.matchesQuery("gpt all my jailbreaks"))
        assertFalse(remote.matchesQuery("gpt nowhere"))
    }

    @Test
    fun `saving a new custom preset keeps built-ins untouched`() {
        val preset = JailbreakPreset(id = "mine", name = "Mine", prompt = "hi")
        val settings = JailbreakSettings().upsert(preset)
        assertEquals(JailbreakCatalog.all.size + 1, settings.available().size)
        assertEquals(preset, settings.find("mine"))
    }
}

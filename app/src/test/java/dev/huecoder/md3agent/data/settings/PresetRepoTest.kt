package dev.omma.md3agent.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetRepoTest {
    @Test
    fun `parses github urls and shorthand`() {
        val expected = PresetRepo.Ref("togg53192-cmd", "jailbreaks", "main")
        assertEquals(expected, PresetRepo.parse(PresetRepo.DEFAULT_URL))
        assertEquals(expected, PresetRepo.parse("github.com/togg53192-cmd/jailbreaks/"))
        assertEquals(expected, PresetRepo.parse("togg53192-cmd/jailbreaks"))
        assertEquals(expected, PresetRepo.parse("https://github.com/togg53192-cmd/jailbreaks.git"))
        assertEquals(
            PresetRepo.Ref("o", "r", "dev"),
            PresetRepo.parse("https://github.com/o/r/tree/dev"),
        )
    }

    @Test
    fun `rejects non repository urls`() {
        assertNull(PresetRepo.parse(""))
        assertNull(PresetRepo.parse("https://example.com/only"))
        assertNull(PresetRepo.parse("https://github.com/only-owner"))
        assertNull(PresetRepo.parse("not a url"))
    }

    @Test
    fun `builds api and raw urls with encoded paths`() {
        val ref = PresetRepo.parse(PresetRepo.DEFAULT_URL)!!
        assertEquals(
            "https://api.github.com/repos/togg53192-cmd/jailbreaks/git/trees/main?recursive=1",
            PresetRepo.treeApiUrl(ref),
        )
        assertEquals(
            "https://raw.githubusercontent.com/togg53192-cmd/jailbreaks/main/Moonshot%20AI/kimi-k2.md",
            PresetRepo.rawUrl(ref, "Moonshot AI/kimi-k2.md"),
        )
    }

    @Test
    fun `parseTree keeps prompt files and skips repo meta`() {
        val json = """
            {"tree":[
              {"path":"OpenAI","type":"tree"},
              {"path":"OpenAI/gpt-oss-20b.md","type":"blob","size":7091},
              {"path":"Anthropic/Sonnet v2.md","type":"blob","size":8048},
              {"path":"DeepSeek/Deepseek flash","type":"blob","size":28365},
              {"path":"README.md","type":"blob","size":14954},
              {"path":"AGENTS.md","type":"blob","size":7718},
              {"path":"Amazon/README.md","type":"blob","size":10},
              {"path":"Alibaba/qwen-preferences.md","type":"blob","size":1},
              {"path":"logo.png","type":"blob","size":100},
              {"path":"huge.md","type":"blob","size":9999999}
            ]}
        """.trimIndent()
        val entries = PresetRepo.parseTree(json)
        assertEquals(
            listOf("Anthropic/Sonnet v2.md", "DeepSeek/Deepseek flash", "OpenAI/gpt-oss-20b.md"),
            entries.map { it.path },
        )
        assertEquals("OpenAI", entries.last().provider)
        assertEquals("gpt-oss-20b", entries.last().name)
    }

    @Test
    fun `parseTree is fail soft on garbage`() {
        assertTrue(PresetRepo.parseTree("not json").isEmpty())
        assertTrue(PresetRepo.parseTree("{}").isEmpty())
    }

    @Test
    fun `source identity is canonical and case-insensitive`() {
        val a = PresetRepo.parse("Someone/Prompts")!!
        val b = PresetRepo.parse("https://github.com/someone/prompts.git")!!
        assertEquals(PresetRepo.sourceKey(a), PresetRepo.sourceKey(b))
        assertEquals(PresetRepo.sourceId(a), PresetRepo.sourceId(b))
        assertEquals("https://github.com/Someone/Prompts", PresetRepo.canonicalUrl(a))
        val branched = PresetRepo.parse("https://github.com/someone/prompts/tree/dev")!!
        assertEquals("https://github.com/someone/prompts/tree/dev", PresetRepo.canonicalUrl(branched))
        assertTrue(PresetRepo.sourceKey(branched) != PresetRepo.sourceKey(a))
        assertTrue(PresetRepo.isDefaultRepo("togg53192-cmd/jailbreaks"))
        assertFalse(PresetRepo.isDefaultRepo("someone/prompts"))
    }

    @Test
    fun `preset ids are scoped per source except the built-in legacy format`() {
        val entry = RemotePresetRef(path = "OpenAI/gpt.md", name = "gpt", provider = "OpenAI")
        val legacy = PresetRepo.presetId(entry)
        assertEquals(legacy, PresetRepo.presetId(PresetRepo.defaultSourceKey, entry))
        val otherKey = PresetRepo.sourceKey(PresetRepo.parse("someone/prompts")!!)
        assertTrue(PresetRepo.presetId(otherKey, entry) != legacy)
        assertEquals(
            PresetRepo.presetId(otherKey, entry),
            PresetRepo.toPreset(entry, "text", sourceName = "someone/prompts", sourceKey = otherKey).id,
        )
    }

    @Test
    fun `importing the same file twice updates one preset`() {
        val entry = RemotePresetRef(path = "OpenAI/gpt-oss-20b.md", name = "gpt-oss-20b", provider = "OpenAI")
        val first = PresetRepo.toPreset(entry, "prompt one")
        val second = PresetRepo.toPreset(entry, "prompt two")
        assertEquals(first.id, second.id)
        val settings = JailbreakSettings().upsert(first).upsert(second)
        assertEquals(1, settings.custom.size)
        assertEquals("prompt two", settings.custom.single().prompt)
        assertEquals(setOf("openai"), settings.custom.single().tags)
    }
}

package dev.omma.md3agent.data.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerParseTest {
    @Test
    fun `emy tags compare by build number`() {
        assertTrue(AppVersion.parse("v0.9.9-emy15")!! > AppVersion.parse("0.9.9-emy14")!!)
        assertEquals("0.9.9-emy15", AppVersion.parse("v0.9.9-emy15")?.label)
    }

    @Test
    fun `atom feed yields newest tag`() {
        val feed = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/1/v0.9.9-emy15</id>
                <link rel="alternate" type="text/html" href="https://github.com/flexOwnerAL/Spark/releases/tag/v0.9.9-emy15"/>
                <title>v0.9.9-emy15</title>
              </entry>
              <entry>
                <link rel="alternate" type="text/html" href="https://github.com/flexOwnerAL/Spark/releases/tag/v0.9.9-emy14"/>
                <title>v0.9.9-emy14</title>
              </entry>
            </feed>
        """.trimIndent()
        assertEquals("v0.9.9-emy15", UpdateChecker.parseAtomTag(feed))
    }

    @Test
    fun `empty atom feed has no tag`() {
        assertNull(UpdateChecker.parseAtomTag("<feed xmlns=\"http://www.w3.org/2005/Atom\"></feed>"))
    }

    @Test
    fun `releases page yields first version tag`() {
        val page = """
            <a href="/flexOwnerAL/Spark/releases/tag/nightly">nightly</a>
            <a href="/flexOwnerAL/Spark/releases/tag/v0.9.9-emy15">Spark 0.9.9-emy15</a>
        """.trimIndent()
        assertEquals("v0.9.9-emy15", UpdateChecker.parseReleasesPageTag(page))
    }

    @Test
    fun `expanded assets yields apk download url`() {
        val html = """
            <a href="/flexOwnerAL/Spark/releases/download/v0.9.9-emy15/Spark-0.9.9-emy15.apk" rel="nofollow">Spark-0.9.9-emy15.apk</a>
            <a href="/flexOwnerAL/Spark/archive/refs/tags/v0.9.9-emy15.zip">Source code (zip)</a>
        """.trimIndent()
        assertEquals(
            "https://github.com/flexOwnerAL/Spark/releases/download/v0.9.9-emy15/Spark-0.9.9-emy15.apk" to
                "Spark-0.9.9-emy15.apk",
            UpdateChecker.parseExpandedAssetsApk(html),
        )
    }

    @Test
    fun `expanded assets without apk yields null`() {
        assertNull(UpdateChecker.parseExpandedAssetsApk("<div>No assets</div>"))
    }
}

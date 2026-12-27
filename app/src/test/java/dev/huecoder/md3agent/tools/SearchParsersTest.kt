package dev.omma.md3agent.tools

import dev.omma.md3agent.tools.utility.RssFeed
import dev.omma.md3agent.tools.web.BingHtml
import dev.omma.md3agent.tools.web.BingRss
import dev.omma.md3agent.tools.web.DuckDuckGoHtml
import dev.omma.md3agent.tools.web.DuckDuckGoLite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchParsersTest {
    @Test
    fun `bing rss items become hits`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?><rss version="2.0"><channel>
            <title>Bing: kotlin</title>
            <item><title>Kotlin Programming Language</title><link>https://kotlinlang.org/</link>
            <description>Kotlin is a concise &amp; multiplatform language.</description></item>
            <item><title><![CDATA[Kotlin - Wikipedia]]></title><link>https://en.wikipedia.org/wiki/Kotlin</link>
            <description>Encyclopedia entry</description></item>
            </channel></rss>
        """.trimIndent()
        val hits = BingRss.parse(xml)
        assertEquals(2, hits.size)
        assertEquals("Kotlin Programming Language", hits[0].title)
        assertEquals("https://kotlinlang.org/", hits[0].url)
        assertTrue(hits[0].snippet.contains("concise & multiplatform"))
        assertEquals("Kotlin - Wikipedia", hits[1].title)
    }

    @Test
    fun `bing html blocks become hits in both link shapes`() {
        val html = """
            <ol id="b_results">
            <li class="b_algo" data-id iid=SERP.1><div class="b_tpcn"><a href="https://kotlinlang.org/"><h2><strong>Kotlin</strong> Language</h2></a></div>
            <div class="b_caption"><p class="b_lineclamp3">Kotlin is concise.</p></div></li>
            <li class="b_algo"><h2><a href="https://example.com/a?x=1&amp;y=2">Example</a></h2>
            <div class="b_caption"><p>Snippet here</p></div></li>
            </ol>
        """.trimIndent()
        val hits = BingHtml.parse(html)
        assertEquals(2, hits.size)
        assertEquals("Kotlin Language", hits[0].title)
        assertEquals("https://kotlinlang.org/", hits[0].url)
        assertEquals("Kotlin is concise.", hits[0].snippet)
        assertEquals("https://example.com/a?x=1&y=2", hits[1].url)
    }

    @Test
    fun `duckduckgo lite unwraps redirects and pairs snippets`() {
        val html = """
            <table>
            <tr><td><a rel="nofollow" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2F&amp;rut=x" class='result-link'>Kotlin</a></td></tr>
            <tr><td class='result-snippet'>Kotlin is a language.</td></tr>
            </table>
        """.trimIndent()
        val hits = DuckDuckGoLite.parse(html)
        assertEquals(1, hits.size)
        assertEquals("https://kotlinlang.org/", hits[0].url)
        assertEquals("Kotlin is a language.", hits[0].snippet)
    }

    @Test
    fun `duckduckgo html still parses`() {
        val html = """
            <div class="result results_links result__body">
            <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2F">Example</a>
            <a class="result__snippet">About example</a>
            </div>
        """.trimIndent()
        val hits = DuckDuckGoHtml.parse(html)
        assertEquals(1, hits.size)
        assertEquals("https://example.com/", hits[0].url)
    }

    @Test
    fun `rss feed parses lenta style and atom style`() {
        val rss = """
            <rss version="2.0"><channel>
            <item><title><![CDATA[Headline one]]></title><link>https://lenta.ru/news/1</link>
            <pubDate>Sun, 27 Dec 2026 05:30:00 GMT</pubDate></item>
            </channel></rss>
        """.trimIndent()
        val items = RssFeed.parse(rss)
        assertEquals(1, items.size)
        assertEquals("Headline one", items[0].title)
        assertEquals("https://lenta.ru/news/1", items[0].link)

        val atom = """
            <feed><entry><title>Atom headline</title><link href="https://example.com/post"/>
            <updated>2026-12-27T05:30:00Z</updated></entry></feed>
        """.trimIndent()
        val atomItems = RssFeed.parse(atom)
        assertEquals(1, atomItems.size)
        assertEquals("https://example.com/post", atomItems[0].link)
    }
}

class ToolCacheTest {
    @Test
    fun `entries expire by ttl and errors are not cached`() {
        var now = 1_000L
        val cache = ToolCache { now }
        cache.put("a", ToolOutcome("ok"), ttlMs = 5_000)
        assertEquals("ok", cache.get("a")?.content)
        now += 5_001
        assertEquals(null, cache.get("a"))

        cache.put("b", ToolOutcome.error("boom"), ttlMs = 5_000)
        assertEquals(null, cache.get("b"))
        cache.put("c", ToolOutcome("never"), ttlMs = 0)
        assertEquals(null, cache.get("c"))
    }
}

package dev.omma.md3agent.tools

import dev.omma.md3agent.net.HttpStatusException
import dev.omma.md3agent.tools.utility.RssFeed
import dev.omma.md3agent.tools.web.BingHtml
import dev.omma.md3agent.tools.web.BingRss
import dev.omma.md3agent.tools.web.DuckDuckGoHtml
import dev.omma.md3agent.tools.web.DuckDuckGoLite
import dev.omma.md3agent.tools.web.GitHubRepoSearch
import dev.omma.md3agent.tools.web.HackerNewsSearch
import dev.omma.md3agent.tools.web.MwmblSearch
import dev.omma.md3agent.tools.web.SearchHit
import dev.omma.md3agent.tools.web.SearchQueryText
import dev.omma.md3agent.tools.web.SearchRelevance
import dev.omma.md3agent.tools.web.SearchSuggestions
import dev.omma.md3agent.tools.web.SearxngJson
import dev.omma.md3agent.tools.web.StackExchangeSearch
import dev.omma.md3agent.tools.web.WikidataSearch
import dev.omma.md3agent.tools.web.WikipediaOpenSearch
import dev.omma.md3agent.tools.web.WikipediaRestSearch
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
    fun `bing html survives attribute order and extra classes`() {
        val html = """
            <ol id="b_results">
            <li data-id iid=SERP.1 class="b_algo"><h2><a href="https://example.com/one">One</a></h2>
            <div class="b_caption b_snippet"><p>First</p></div></li>
            <li class='b_algo b_algoBorder' data-id="SERP.2"><a data-id="x" href="https://example.com/two"><h2>Two</h2></a>
            <div data-id="y" class="b_caption"><p>Second</p></div></li>
            <li class="b_ad"><h2><a href="https://ads.example.com/">Ad</a></h2></li>
            </ol>
        """.trimIndent()
        val hits = BingHtml.parse(html)
        assertEquals(2, hits.size)
        assertEquals("https://example.com/one", hits[0].url)
        assertEquals("First", hits[0].snippet)
        assertEquals("Two", hits[1].title)
        assertEquals("Second", hits[1].snippet)
    }

    @Test
    fun `wikipedia opensearch arrays become hits`() {
        val body = """["six seven meme",["Six seven meme","Six or Seven Times"],["",""],""" +
            """["https://en.wikipedia.org/wiki/Six_seven_meme","https://en.wikipedia.org/wiki/Six_or_Seven_Times"]]"""
        val hits = WikipediaOpenSearch.parse(body)
        assertEquals(2, hits.size)
        assertEquals("Six seven meme", hits[0].title)
        assertEquals("https://en.wikipedia.org/wiki/Six_seven_meme", hits[0].url)
        assertEquals("", hits[0].snippet)
        assertTrue(WikipediaOpenSearch.parse("""["сикс севен",[],[],[]]""").isEmpty())
        assertTrue(WikipediaOpenSearch.parse("<html>not json</html>").isEmpty())
    }

    @Test
    fun `http errors never carry raw markup`() {
        val captcha = HttpStatusException(
            403,
            "<!DOCTYPE html><html><head><title>Captcha</title></head><body>Solve it</body></html>",
        )
        assertEquals("HTTP 403", captcha.message)
        assertEquals("HTTP 429", HttpStatusException(429, "  <html>slow down</html>").message)
        assertEquals("HTTP 500", HttpStatusException(500, "").message)
        assertEquals("HTTP 502: Bad gateway", HttpStatusException(502, "Bad gateway").message)
        val json = HttpStatusException(401, """{"detail":{"message":"Invalid API key"}}""")
        assertEquals("""HTTP 401: {"detail":{"message":"Invalid API key"}}""", json.message)
        val long = HttpStatusException(400, "x".repeat(300))
        assertEquals("HTTP 400: " + "x".repeat(80), long.message)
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

class SearchFallbackParsersTest {
    @Test
    fun `relevance filter drops bing junk and keeps topical hits`() {
        val junk = listOf(
            SearchHit("Microsoft Corporation (MSFT) - Yahoo Finance", "https://finance.yahoo.com/quote/MSFT/", "stock quote"),
            SearchHit("Китайская Республика (Тайвань) — Википедия", "https://ru.wikipedia.org/wiki/Тайвань", "остров"),
        )
        assertTrue(SearchRelevance.filter("сикс севен что это", junk).isEmpty())
        val good = junk + SearchHit("Мем «Сикс Севен»: что значит", "https://example.com/meme", "про мем 6-7")
        val kept = SearchRelevance.filter("сикс севен что это", good)
        assertEquals(1, kept.size)
        assertEquals("https://example.com/meme", kept[0].url)
        // Stem matching: «новости» query matches «новостей» text.
        assertEquals(
            1,
            SearchRelevance.filter(
                "новости спорта",
                listOf(SearchHit("Лента новостей", "https://example.com/news")),
            ).size,
        )
        // All-stopword query keeps everything.
        assertEquals(junk, SearchRelevance.filter("что это", junk))
    }

    @Test
    fun `simplified query strips question filler`() {
        assertEquals("сикс севен", SearchQueryText.simplified("сикс севен что это"))
        assertEquals("six seven meme", SearchQueryText.simplified("six seven meme what is it"))
        assertEquals("kotlin coroutines", SearchQueryText.simplified("kotlin coroutines"))
    }

    @Test
    fun `wikipedia rest full text search becomes hits`() {
        val body = """{"pages":[{"id":11293169,"key":"6-7","title":"6-7",""" +
            """"excerpt":"«6-7» (произносится «<span class=\"searchmatch\">сикс</span> сэ́вэн») — интернет-мем",""" +
            """"description":"интернет-мем"}]}"""
        val hits = WikipediaRestSearch.parse(body, "ru")
        assertEquals(1, hits.size)
        assertEquals("6-7", hits[0].title)
        assertEquals("https://ru.wikipedia.org/wiki/6-7", hits[0].url)
        assertTrue(hits[0].snippet.contains("интернет-мем"))
        assertTrue(hits[0].snippet.contains("сикс"))
        assertTrue(WikipediaRestSearch.parse("""{"pages":[]}""", "en").isEmpty())
    }

    @Test
    fun `searxng json and mwmbl fragments become hits`() {
        val searx = """{"query":"сикс севен","results":[{"title":"6-7","url":"https://ru.wikipedia.org/wiki/6-7","content":"мем","engine":"wikipedia"}]}"""
        assertEquals("https://ru.wikipedia.org/wiki/6-7", SearxngJson.parse(searx)[0].url)
        val mwmbl = """[{"url":"https://hi-tech.mail.ru/news/147871-six-seven/",""" +
            """"title":[{"value":"«","is_bold":false},{"value":"Сикс","is_bold":true},{"value":" Севен»","is_bold":false}],""" +
            """"extract":[{"value":"Разбираем мем","is_bold":false}],"source":"mwmbl"}]"""
        val hits = MwmblSearch.parse(mwmbl)
        assertEquals(1, hits.size)
        assertEquals("«Сикс Севен»", hits[0].title)
        assertEquals("Разбираем мем", hits[0].snippet)
    }

    @Test
    fun `bing news redirect unwraps to the article`() {
        val xml = """<rss><channel><item><title>«Сикс севен» исчезнет</title>""" +
            """<link>http://www.bing.com/news/apiclick.aspx?ref=FexRss&amp;url=https%3a%2f%2fura.news%2fnews%2f1053155656&amp;c=1</link>""" +
            """<description>Фраза</description></item></channel></rss>"""
        val hits = BingRss.parse(xml)
        assertEquals(1, hits.size)
        assertEquals("https://ura.news/news/1053155656", hits[0].url)
    }

    @Test
    fun `wikidata hn github stackexchange parsers`() {
        val wikidata = """{"search":[{"id":"Q50663","concepturi":"http://www.wikidata.org/entity/Q50663","label":"six seven","description":"meme"}]}"""
        assertEquals("six seven", WikidataSearch.parse(wikidata)[0].title)
        val hn = """{"hits":[{"title":"Show HN: Kotlin","url":"https://example.com/k","objectID":"1"},""" +
            """{"title":"Ask HN","objectID":"42"}]}"""
        val hnHits = HackerNewsSearch.parse(hn)
        assertEquals(2, hnHits.size)
        assertEquals("https://news.ycombinator.com/item?id=42", hnHits[1].url)
        val github = """{"items":[{"full_name":"JetBrains/kotlin","html_url":"https://github.com/JetBrains/kotlin","description":"language"}]}"""
        assertEquals("JetBrains/kotlin", GitHubRepoSearch.parse(github)[0].title)
        val se = """{"items":[{"title":"Kotlin &amp; coroutines","link":"https://stackoverflow.com/q/1","tags":["kotlin"]}]}"""
        val seHits = StackExchangeSearch.parse(se)
        assertEquals("Kotlin & coroutines", seHits[0].title)
        assertEquals("kotlin", seHits[0].snippet)
    }

    @Test
    fun `suggestions become labelled rewording hits`() {
        val body = """["сикс севен что это",["сикс севен что это","сикс севен мем звук","в чём прикол сикс севен"],[],[]]"""
        val suggestions = SearchSuggestions.parse(body)
        assertEquals(3, suggestions.size)
        val hits = SearchSuggestions.hits("сикс севен что это", suggestions)
        assertEquals(2, hits.size)
        assertEquals("сикс севен мем звук", hits[0].title)
        assertTrue(hits[0].url.startsWith("https://www.bing.com/search?q="))
        assertTrue(hits[0].snippet.contains("web_search"))
    }
}

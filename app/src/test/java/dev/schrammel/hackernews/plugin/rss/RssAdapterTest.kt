package dev.schrammel.hackernews.plugin.rss

import dev.schrammel.hackernews.news.NewsAggregator
import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsPluginRegistry
import dev.schrammel.hackernews.news.NewsRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.xml.sax.SAXException

class RssAdapterTest {

    private class FakeFetcher : NewsFetcher {
        val requestedUrls = mutableListOf<String>()

        override fun get(url: String): String {
            requestedUrls += url
            return if (url.contains("one.example")) {
                """
                <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <channel>
                    <title>One</title>
                    <item>
                      <guid>guid-1</guid>
                      <title>First story</title>
                      <link>https://example.com/first</link>
                      <pubDate>Mon, 01 Jan 2026 00:00:00 GMT</pubDate>
                      <dc:creator>alice</dc:creator>
                    </item>
                  </channel>
                </rss>
                """.trimIndent()
            } else {
                """
                <rss version="2.0">
                  <channel>
                    <title>Two</title>
                    <item>
                      <guid>guid-2</guid>
                      <title>Second story</title>
                      <link>https://example.com/second</link>
                    </item>
                  </channel>
                </rss>
                """.trimIndent()
            }
        }
    }

    @Test
    fun oneRssPluginServicesMultipleSources() {
        val fetcher = FakeFetcher()
        val plugin = RssPlugin(fetcher)
        val first = RssPlugin.source(
            id = "one",
            name = "One feed",
            feedUrl = "https://one.example/feed.xml"
        )
        val second = RssPlugin.source(
            id = "two",
            name = "Two feed",
            feedUrl = "https://two.example/feed.xml"
        )
        val aggregator = NewsAggregator(
            sources = listOf(first, second),
            registry = NewsPluginRegistry(listOf(plugin))
        )

        val result = aggregator.fetch(NewsRequest())

        assertEquals(listOf(first.url, second.url), fetcher.requestedUrls)
        assertEquals(listOf("s:one:guid-1", "s:two:guid-2"), result.items.map { it.key })
        assertEquals("First story", result.items[0].title)
        assertEquals("alice", result.items[0].author)
        assertEquals("One feed", result.items[0].sourceName)
        assertNull(result.items[0].points)
    }

    @Test
    fun fetchPaginatesFeedItems() {
        val xml = """
            <rss version="2.0"><channel>
              <item><guid>1</guid><title>First</title></item>
              <item><guid>2</guid><title>Second</title></item>
              <item><guid>3</guid><title>Third</title></item>
            </channel></rss>
        """.trimIndent()
        val adapter = RssAdapter(NewsFetcher { xml })
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")

        val result = adapter.fetch(source, NewsRequest(page = 1, pageSize = 2))

        assertEquals(1, result.items.size)
        assertEquals("Third", result.items[0].title)
        assertEquals(2, result.totalPages)
    }

    @Test
    fun fetchFiltersFeedItemsByQuery() {
        val xml = """
            <rss version="2.0"><channel>
              <item><guid>1</guid><title>First</title></item>
              <item><guid>2</guid><title>Second</title></item>
              <item><guid>3</guid><title>Third</title></item>
            </channel></rss>
        """.trimIndent()
        val adapter = RssAdapter(NewsFetcher { xml })
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")

        val result = adapter.fetch(source, NewsRequest(query = "second"))

        assertEquals(listOf("Second"), result.items.map { it.title })
        assertEquals(1, result.totalPages)
    }

    @Test
    fun parseRejectsOversizedXml() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = "<rss><channel><title>" + "x".repeat(1024 * 1024) + "</title></channel></rss>"

        assertThrows(IllegalArgumentException::class.java) { RssAdapter.parse(xml, source) }
    }

    @Test
    fun fetchRejectsNonHttpFeedUrlBeforeFetching() {
        var fetched = false
        val adapter = RssAdapter(NewsFetcher {
            fetched = true
            ""
        })
        val source = RssPlugin.source("feed", "Feed", "file:///tmp/feed.xml")

        assertThrows(IllegalArgumentException::class.java) { adapter.fetch(source, NewsRequest()) }
        assertFalse(fetched)
    }

    @Test
    fun parseRejectsExcessiveNesting() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = "<rss><channel>" + "<a>".repeat(101) + "</a>".repeat(101) + "</channel></rss>"

        assertThrows(SAXException::class.java) { RssAdapter.parse(xml, source) }
    }

    @Test
    fun parseRejectsExcessiveItemCount() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = buildString {
            append("<rss><channel>")
            repeat(RssAdapter.MAX_ITEMS + 1) { index ->
                append("<item><guid>$index</guid></item>")
            }
            append("</channel></rss>")
        }

        assertThrows(SAXException::class.java) { RssAdapter.parse(xml, source) }
    }

    @Test
    fun parseRejectsDoctypeEntityDeclarations() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = """
            <!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <rss><channel><item><guid>&xxe;</guid><title>bad</title></item></channel></rss>
        """.trimIndent()

        assertThrows(SAXException::class.java) { RssAdapter.parse(xml, source) }
    }

    @Test
    fun fetchHandlesLargePageRequestsWithoutOverflow() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = "<rss><channel><item><guid>1</guid><title>One</title></item></channel></rss>"
        val adapter = RssAdapter(NewsFetcher { xml })

        val result = adapter.fetch(
            source,
            NewsRequest(page = 2, pageSize = Int.MAX_VALUE)
        )

        assertEquals(0, result.items.size)
        assertEquals(1, result.totalPages)
        assertEquals(1, result.totalItems)
    }

    @Test
    fun parseRejectsItemWithoutStableIdentifier() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = "<rss><channel><item><title>No identifier</title></item></channel></rss>"

        assertThrows(SAXException::class.java) { RssAdapter.parse(xml, source) }
    }

    @Test
    fun parseRejectsDuplicateIdentifiers() {
        val source = RssPlugin.source("feed", "Feed", "https://example.com/feed.xml")
        val xml = """
            <rss><channel>
              <item><guid>same</guid><title>One</title></item>
              <item><guid>same</guid><title>Two</title></item>
            </channel></rss>
        """.trimIndent()

        assertThrows(SAXException::class.java) { RssAdapter.parse(xml, source) }
    }
}

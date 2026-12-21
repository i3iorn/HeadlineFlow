package dev.schrammel.hackernews.plugin.rss

import dev.schrammel.hackernews.news.NewsFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedDiscoveryClientTest {

    @Test
    fun searchBuildsRequestAndParsesDiscoveredFeeds() {
        var requestedUrl: String? = null
        val fetcher = NewsFetcher { url ->
            requestedUrl = url
            """
            [
              {
                "title": "Example News",
                "url": "https://example.com/feed.xml",
                "site_name": "Example"
              },
              {"title": "Missing URL"},
              {"title": "Wrong scheme", "url": "file:///tmp/feed.xml"}
            ]
            """.trimIndent()
        }
        val client = FeedDiscoveryClient(fetcher = fetcher)

        val result = client.search("example.com")

        assertTrue(requestedUrl!!.startsWith(FeedDiscoveryClient.DEFAULT_ENDPOINT))
        assertTrue(requestedUrl!!.contains("url=https%3A%2F%2Fexample.com"))
        assertTrue(requestedUrl!!.contains("info=true"))
        assertEquals(1, result.size)
        assertEquals("Example News", result[0].title)
        assertEquals("https://example.com/feed.xml", result[0].url)
        assertEquals("Example", result[0].siteName)
    }

    @Test
    fun searchDeduplicatesFeedUrls() {
        val fetcher = NewsFetcher {
            """
            [
              {"title": "One", "url": "https://example.com/feed.xml"},
              {"title": "Duplicate", "url": "https://example.com/feed.xml"},
              {"title": "Two", "url": "https://example.com/other.xml"}
            ]
            """.trimIndent()
        }
        val client = FeedDiscoveryClient(fetcher = fetcher)

        val result = client.search("example.com")

        assertEquals(2, result.size)
        assertEquals(
            listOf("https://example.com/feed.xml", "https://example.com/other.xml"),
            result.map { it.url }
        )
    }
}

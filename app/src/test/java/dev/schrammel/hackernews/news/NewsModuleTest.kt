package dev.schrammel.hackernews.news

import dev.schrammel.hackernews.plugin.hackernews.HackerNewsPlugin
import dev.schrammel.hackernews.plugin.rss.RssPlugin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsModuleTest {

    @Test
    fun aggregatorCombinesHackerNewsAndRssSources() {
        val fetcher = NewsFetcher { url ->
            if (url.contains("hn.algolia.com")) {
                """
                {
                  "nbPages": 1,
                  "hits": [{
                    "objectID": "hn-1",
                    "title": "Hacker News story",
                    "url": "https://example.com/hn",
                    "points": 10,
                    "num_comments": 1
                  }]
                }
                """.trimIndent()
            } else {
                """
                <rss version="2.0"><channel>
                  <item>
                    <guid>rss-1</guid>
                    <title>RSS story</title>
                    <link>https://example.com/rss</link>
                  </item>
                </channel></rss>
                """.trimIndent()
            }
        }
        val aggregator = NewsModule.createAggregator(
            sources = listOf(
                HackerNewsPlugin.source(),
                RssPlugin.source("rss", "RSS", "https://example.com/feed.xml")
            ),
            fetcher = fetcher
        )

        val result = aggregator.fetch(NewsRequest())

        assertTrue(result.errors.isEmpty())
        assertEquals(2, result.items.size)
        assertEquals(listOf("hacker-news", "rss"), result.items.map { it.sourceId })
    }

    @Test
    fun defaultSourcesIncludesConfiguredRssFeeds() {
        val firstUrl = "https://one.example/feed.xml"
        val secondUrl = "https://two.example/feed.xml"

        val sources = NewsModule.defaultSources("$firstUrl\n\n$secondUrl")

        assertEquals(3, sources.size)
        assertEquals(listOf("hackernews", "rss", "rss"), sources.map { it.type })
        assertEquals(listOf(firstUrl, secondUrl), sources.drop(1).map { it.url })
    }
}

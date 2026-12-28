package dev.schrammel.hackernews.news

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsAggregatorRefreshTest {

    private class FakeAdapter(
        override val sourceType: String,
        private val fetchPage: (NewsSource, NewsRequest) -> NewsPage
    ) : NewsAdapter {
        override fun fetch(source: NewsSource, request: NewsRequest): NewsPage =
            fetchPage(source, request)
    }

    private class FakePlugin(
        override val id: String,
        override val adapters: List<NewsAdapter>
    ) : NewsPlugin

    @Test
    fun clearCacheRetriesFailedSource() {
        var attempts = 0
        val adapter = FakeAdapter("feed") { _, _ ->
            attempts++
            if (attempts == 1) throw IllegalStateException("offline")
            NewsPage(
                items = listOf(NewsItem(id = "recovered", title = "Recovered")),
                totalItems = 1
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(NewsSource("source", "Source", "feed", "https://example.com/feed")),
            registry = NewsPluginRegistry(listOf(FakePlugin("plugin", listOf(adapter))))
        )

        val first = aggregator.fetch(NewsRequest())
        assertEquals(1, first.errors.size)

        aggregator.clearCache()
        val second = aggregator.fetch(NewsRequest())

        assertEquals(0, second.errors.size)
        assertEquals(listOf("recovered"), second.items.map { it.id })
        assertEquals(2, attempts)
    }
}

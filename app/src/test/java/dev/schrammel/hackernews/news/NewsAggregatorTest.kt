package dev.schrammel.hackernews.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NewsAggregatorTest {

    private fun source(id: String, type: String = "feed") =
        NewsSource(id = id, name = id, type = type, url = "https://example.com/$id")

    private fun item(id: String, sourceId: String) = NewsItem(
        id = id,
        title = id,
        sourceId = sourceId,
        sourceName = sourceId
    )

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
    fun aggregatorCombinesSourcesInSourceOrder() {
        val adapter = FakeAdapter("feed") { source, _ ->
            NewsPage(
                items = listOf(
                    item("shared", source.id),
                    item("${source.id}-only", source.id)
                ),
                totalPages = 1,
                totalItems = 2
            )
        }
        val registry = NewsPluginRegistry(
            listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
        )
        val aggregator = NewsAggregator(
            sources = listOf(source("one"), source("two")),
            registry = registry
        )

        val result = aggregator.fetch(NewsRequest())

        assertEquals(
            listOf("s:one:shared", "s:one:one-only", "s:two:shared", "s:two:two-only"),
            result.items.map { it.key }
        )
        // Four unique items fit in one global page of 30.
        assertEquals(1, result.totalPages)
        assertEquals(4, result.totalItems)
    }

    @Test
    fun aggregatorUsesGlobalPagesAcrossSourceBoundaries() {
        val itemsBySource = mapOf(
            "one" to listOf(item("1", "one"), item("2", "one"), item("3", "one")),
            "two" to listOf(item("1", "two"), item("2", "two"), item("3", "two"))
        )
        val adapter = FakeAdapter("feed") { source, request ->
            val all = itemsBySource.getValue(source.id)
            val fromIndex = request.page * request.pageSize
            NewsPage(
                items = all.drop(fromIndex).take(request.pageSize),
                totalPages = (all.size + request.pageSize - 1) / request.pageSize
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("one"), source("two")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val first = aggregator.fetch(NewsRequest(page = 0, pageSize = 2))
        val second = aggregator.fetch(NewsRequest(page = 1, pageSize = 2))
        val third = aggregator.fetch(NewsRequest(page = 2, pageSize = 2))

        assertEquals(listOf("s:one:1", "s:one:2"), first.items.map { it.key })
        assertEquals(listOf("s:one:3", "s:two:1"), second.items.map { it.key })
        assertEquals(listOf("s:two:2", "s:two:3"), third.items.map { it.key })
        assertEquals(3, first.totalPages)
        assertEquals(3, second.totalPages)
        assertEquals(3, third.totalPages)
        assertEquals(6, first.totalItems)
    }

    @Test
    fun aggregatorUsesDeclaredTotalsWithoutFetchingUnrelatedPages() {
        val itemsBySource = mapOf(
            "one" to listOf(item("1", "one"), item("2", "one"), item("3", "one")),
            "two" to listOf(item("1", "two"), item("2", "two"), item("3", "two"))
        )
        val requestedPages = mutableListOf<Pair<String, Int>>()
        val adapter = FakeAdapter("feed") { source, request ->
            requestedPages += source.id to request.page
            val all = itemsBySource.getValue(source.id)
            val fromIndex = request.page * request.pageSize
            NewsPage(
                items = all.drop(fromIndex).take(request.pageSize),
                totalPages = (all.size + request.pageSize - 1) / request.pageSize,
                totalItems = all.size
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("one"), source("two")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest(page = 1, pageSize = 2))

        assertEquals(listOf("s:one:3", "s:two:1"), result.items.map { it.key })
        assertEquals(3, result.totalPages)
        assertEquals(listOf("one" to 0, "two" to 0, "one" to 1), requestedPages)
    }

    @Test
    fun aggregatorRejectsAmbiguousPartialPages() {
        val adapter = FakeAdapter("feed") { source, request ->
            if (source.id == "ambiguous") {
                NewsPage(
                    items = listOf(item(if (request.page == 0) "first" else "last", source.id)),
                    totalPages = 2
                )
            } else {
                NewsPage(items = listOf(item("ok", source.id)))
            }
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("ambiguous"), source("good")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest(pageSize = 2))

        assertEquals(listOf("s:good:ok"), result.items.map { it.key })
        assertEquals(1, result.errors.size)
        assertEquals("ambiguous", result.errors.single().sourceId)
    }

    @Test
    fun aggregatorKeepsSuccessfulSourcesWhenAnotherFails() {
        val adapter = FakeAdapter("feed") { source, _ ->
            if (source.id == "bad") throw IllegalStateException("offline")
            NewsPage(items = listOf(item("ok", source.id)))
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("good"), source("bad")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest())

        assertEquals(listOf("s:good:ok"), result.items.map { it.key })
        assertEquals(1, result.errors.size)
        assertEquals("bad", result.errors[0].sourceId)
        assertEquals("offline", result.errors[0].message)
    }

    @Test
    fun aggregatorRecomputesPagesAfterSourcePageFailure() {
        var failedPageAttempts = 0
        val itemsBySource = mapOf(
            "bad" to listOf("1", "2", "3", "4").map { item(it, "bad") },
            "good" to listOf("1", "2", "3", "4").map { item(it, "good") }
        )
        val adapter = FakeAdapter("feed") { source, request ->
            if (source.id == "bad" && request.page == 1) {
                failedPageAttempts++
                throw IllegalStateException("offline")
            }
            val all = itemsBySource.getValue(source.id)
            val fromIndex = request.page * request.pageSize
            NewsPage(
                items = all.drop(fromIndex).take(request.pageSize),
                totalPages = 2,
                totalItems = all.size
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("bad"), source("good")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val first = aggregator.fetch(NewsRequest(page = 0, pageSize = 2))
        val second = aggregator.fetch(NewsRequest(page = 1, pageSize = 2))
        val third = aggregator.fetch(NewsRequest(page = 2, pageSize = 2))

        assertEquals(listOf("1", "2"), first.items.map { it.id })
        assertEquals(0, second.items.size)
        assertEquals(1, second.errors.count { it.sourceId == "bad" })
        assertEquals(
            listOf("good:1", "good:2"),
            third.items.map { "${it.sourceId}:${it.id}" }
        )
        assertEquals(1, failedPageAttempts)
    }

    @Test
    fun singleSourceRejectsInconsistentPaginationMetadata() {
        val adapter = FakeAdapter("feed") { _, _ ->
            NewsPage(
                items = listOf(item("1", "one"), item("2", "one")),
                totalPages = 1,
                totalItems = 3
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("one")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest(pageSize = 2))

        assertEquals(0, result.items.size)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun multiSourceRejectsShortPageWithDeclaredTotal() {
        val adapter = FakeAdapter("feed") { source, _ ->
            if (source.id == "bad") {
                NewsPage(
                    items = listOf(item("1", "bad")),
                    totalPages = 2,
                    totalItems = 3
                )
            } else {
                NewsPage(
                    items = listOf(item("1", "good")),
                    totalPages = 1,
                    totalItems = 1
                )
            }
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("bad"), source("good")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest(pageSize = 2))

        assertEquals(listOf("good"), result.items.map { it.sourceId })
        assertEquals(1, result.errors.count { it.sourceId == "bad" })
    }

    @Test
    fun singleSourceRejectsOversizedAdapterPage() {
        val adapter = FakeAdapter("feed") { _, _ ->
            NewsPage(
                items = listOf(item("1", "one"), item("2", "one"), item("3", "one")),
                totalItems = 3
            )
        }
        val aggregator = NewsAggregator(
            sources = listOf(source("one")),
            registry = NewsPluginRegistry(
                listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
            )
        )

        val result = aggregator.fetch(NewsRequest(pageSize = 2))

        assertEquals(0, result.items.size)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun aggregatorRejectsDuplicateSourceIds() {
        val adapter = FakeAdapter("feed") { _, _ -> NewsPage(items = emptyList()) }
        val registry = NewsPluginRegistry(
            listOf(FakePlugin(id = "feed-plugin", adapters = listOf(adapter)))
        )

        assertThrows(IllegalArgumentException::class.java) {
            NewsAggregator(
                sources = listOf(source("same"), source("same")),
                registry = registry
            ).fetch(NewsRequest())
        }
    }
}

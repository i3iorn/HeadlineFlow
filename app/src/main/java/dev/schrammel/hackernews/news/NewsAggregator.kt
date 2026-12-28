package dev.schrammel.hackernews.news

import java.io.IOException

/** Fetches sources in configuration order and exposes one global, source-ordered page. */
class NewsAggregator(
    private val sources: List<NewsSource>,
    private val registry: NewsPluginRegistry
) {
    private val statesByKey = mutableMapOf<AggregationKey, List<SourceState>>()

    init {
        require(sources.map { it.id }.distinct().size == sources.size) {
            "Source IDs must be unique"
        }
    }

    @Synchronized
    fun fetch(request: NewsRequest): NewsPage {
        require(request.page >= 0) { "page must be non-negative" }
        require(request.pageSize > 0) { "pageSize must be positive" }
        if (sources.isEmpty()) return NewsPage(items = emptyList(), totalItems = 0)

        val key = AggregationKey(request.query, request.pageSize)
        val states = statesByKey.getOrPut(key) { sources.map { loadSource(it, request) } }
        while (true) {
            try {
                return buildPage(states, request)
            } catch (e: SourcePageException) {
                val state = states.firstOrNull { it.source.id == e.source.id } ?: throw e
                if (state.failed) throw e
                state.fail(e.failure)
            }
        }
    }

    @Synchronized
    fun clearCache() {
        statesByKey.clear()
    }

    private fun buildPage(states: List<SourceState>, request: NewsRequest): NewsPage {
        val totalItems = states.sumOf { it.totalItems }
        val totalPages = pageCount(totalItems, request.pageSize)
        val fromIndex = request.page.toLong() * request.pageSize.toLong()
        val items = mutableListOf<NewsItem>()

        if (fromIndex < totalItems) {
            val endIndex = minOf(totalItems, fromIndex + request.pageSize.toLong())
            var sourceStart = 0L
            for (state in states) {
                val sourceEnd = sourceStart + state.totalItems
                val start = maxOf(fromIndex, sourceStart)
                val end = minOf(endIndex, sourceEnd)
                if (start < end) {
                    items += state.itemsForRange(start - sourceStart, end - sourceStart, request.pageSize)
                }
                sourceStart = sourceEnd
            }
        }

        return NewsPage(
            items = items,
            totalPages = totalPages,
            errors = states.flatMap { it.errors }.distinct(),
            totalItems = totalItems.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
    }

    private fun loadSource(source: NewsSource, request: NewsRequest): SourceState {
        try {
            val adapter = registry.adapterFor(source)
            val firstRequest = request.copy(page = 0)
            val first = fetchPage(adapter, source, firstRequest)
            val state = SourceState(
                source = source,
                adapter = adapter,
                request = request,
                pages = mutableMapOf(0 to first)
            )
            val sourcePages = first.totalPages.coerceAtLeast(1)
            val declaredTotal = first.totalItems

            when {
                declaredTotal != null -> {
                    if (declaredTotal < first.items.size) {
                        throw IOException("Source totalItems is smaller than its first page")
                    }
                    val expectedPages = pageCount(declaredTotal.toLong(), request.pageSize)
                    if (sourcePages != expectedPages) {
                        throw IOException("Source returned inconsistent pagination metadata")
                    }
                    state.totalItems = declaredTotal.toLong()
                }
                sourcePages == 1 -> {
                    state.allItems = first.items
                    state.totalItems = first.items.size.toLong()
                }
                first.items.size == request.pageSize -> {
                    val lastPageNumber = sourcePages - 1
                    val last = fetchPage(adapter, source, firstRequest.copy(page = lastPageNumber))
                    state.pages[lastPageNumber] = last
                    state.totalItems =
                        (sourcePages - 1).toLong() * request.pageSize.toLong() + last.items.size
                }
                else -> throw IOException("Source must provide totalItems for partial pages")
            }
            validatePage(first, 0, request, state.totalItems)
            if (sourcePages > 1) {
                state.pages[sourcePages - 1]?.let {
                    validatePage(it, sourcePages - 1, request, state.totalItems)
                }
            }
            return state
        } catch (e: Exception) {
            return SourceState(
                source = source,
                adapter = null,
                request = request,
                pages = mutableMapOf(),
                errors = mutableListOf(errorFor(source, e)),
                totalItems = 0,
                allItems = emptyList(),
                failed = true
            )
        }
    }

    private fun fetchPage(adapter: NewsAdapter, source: NewsSource, request: NewsRequest): NewsPage {
        val page = adapter.fetch(source, request)
        if (page.items.size > request.pageSize) {
            throw IOException("Adapter returned more items than the requested page size")
        }
        if (page.errors.isNotEmpty()) {
            throw IOException(page.errors.joinToString("; ") { it.message })
        }
        return page
    }

    private fun validatePage(
        page: NewsPage,
        pageNumber: Int,
        request: NewsRequest,
        totalItems: Long
    ) {
        val start = pageNumber.toLong() * request.pageSize.toLong()
        val expected = if (start >= totalItems) {
            0
        } else {
            minOf(request.pageSize.toLong(), totalItems - start).toInt()
        }
        if (page.items.size != expected) {
            throw IOException("Source returned an inconsistent page size")
        }
    }

    private fun pageCount(totalItems: Long, pageSize: Int): Int {
        if (totalItems <= 0) return 1
        val pages = (totalItems - 1) / pageSize.toLong() + 1
        return pages.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun errorFor(source: NewsSource, error: Exception) = NewsError(
        sourceId = source.id,
        sourceName = source.name,
        message = error.message ?: error.javaClass.simpleName
    )

    private inner class SourceState(
        val source: NewsSource,
        var adapter: NewsAdapter?,
        val request: NewsRequest,
        val pages: MutableMap<Int, NewsPage>,
        val errors: MutableList<NewsError> = mutableListOf(),
        var totalItems: Long = 0,
        var allItems: List<NewsItem>? = null,
        var failed: Boolean = false
    ) {
        fun itemsForRange(fromIndex: Long, endIndex: Long, pageSize: Int): List<NewsItem> {
            if (failed) return emptyList()
            val completeItems = allItems
            if (completeItems != null) {
                return completeItems.subList(fromIndex.toInt(), endIndex.toInt())
            }

            val result = mutableListOf<NewsItem>()
            var itemIndex = fromIndex
            while (itemIndex < endIndex) {
                val pageNumber = itemIndex / pageSize.toLong()
                if (pageNumber > Int.MAX_VALUE) {
                    throw IOException("Source page index is too large")
                }
                val page = page(pageNumber.toInt())
                val indexInPage = (itemIndex % pageSize.toLong()).toInt()
                if (indexInPage >= page.items.size) {
                    throw IOException("Source page is missing an item")
                }
                result += page.items[indexInPage]
                itemIndex++
            }
            return result
        }

        private fun page(pageNumber: Int): NewsPage {
            pages[pageNumber]?.let { return it }
            try {
                val currentAdapter = adapter ?: throw IOException("Source is unavailable")
                val result = fetchPage(currentAdapter, source, request.copy(page = pageNumber))
                validatePage(result, pageNumber, request, totalItems)
                pages[pageNumber] = result
                return result
            } catch (e: Exception) {
                pages[pageNumber] = NewsPage(
                    items = emptyList(),
                    errors = listOf(errorFor(source, e))
                )
                throw SourcePageException(source, e)
            }
        }

        fun fail(error: Exception) {
            if (failed) return
            failed = true
            adapter = null
            // Keep totalItems so later sources retain their global offsets.
            allItems = emptyList()
            errors += errorFor(source, error)
        }
    }
}

private class SourcePageException(
    val source: NewsSource,
    val failure: Exception
) : IOException(failure.message, failure)

private data class AggregationKey(
    val query: String,
    val pageSize: Int
)

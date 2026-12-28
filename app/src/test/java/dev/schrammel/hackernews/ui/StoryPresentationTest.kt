package dev.schrammel.hackernews.ui

import dev.schrammel.hackernews.filter.FilterList
import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryPresentationTest {

    @Test
    fun pointsModeFiltersAndSortsWithoutTreatingUnknownAsZero() {
        val low = NewsItem(id = "low", title = "Low", points = 10)
        val high = NewsItem(id = "high", title = "High", points = 100)
        val unknown = NewsItem(id = "unknown", title = "Unknown", points = null)

        val result = visibleStories(
            stories = listOf(low, unknown, high),
            minPoints = 50,
            sortMode = "POINTS",
            filters = FilterList(),
            readTracker = null
        )

        assertEquals(listOf("high", "unknown"), result.map { it.id })
    }

    @Test
    fun newestModePreservesSourceOrder() {
        val first = NewsItem(id = "first", title = "First", points = 1)
        val second = NewsItem(id = "second", title = "Second", points = 100)

        val result = visibleStories(
            stories = listOf(first, second),
            minPoints = 0,
            sortMode = "NEWEST",
            filters = FilterList(),
            readTracker = null
        )

        assertEquals(listOf("first", "second"), result.map { it.id })
    }
}

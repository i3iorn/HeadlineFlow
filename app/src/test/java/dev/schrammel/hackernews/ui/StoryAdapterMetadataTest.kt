package dev.schrammel.hackernews.ui

import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryAdapterMetadataTest {

    @Test
    fun metadataJoinsOnlyNonBlankSegments() {
        val item = NewsItem(
            id = "rss-1",
            title = "RSS",
            author = "alice",
            points = null,
            sourceName = "Example feed"
        )

        assertEquals("alice · Example feed", storyMetadata(item))
    }

    @Test
    fun metadataOmitsBlankAndUnknownSegments() {
        val item = NewsItem(
            id = "rss-2",
            title = "RSS",
            author = " ",
            points = null,
            comments = null,
            sourceName = ""
        )

        assertEquals("", storyMetadata(item))
    }
}

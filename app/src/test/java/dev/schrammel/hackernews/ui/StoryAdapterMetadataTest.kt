package dev.schrammel.hackernews.ui

import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun readToggleLabelDescribesTheAction() {
        assertEquals("Mark read", storyReadLabel(false))
        assertEquals("Mark unread", storyReadLabel(true))
    }

    @Test
    fun readToggleRequiresTrackerAndCallback() {
        assertFalse(shouldShowReadToggle(false, false))
        assertFalse(shouldShowReadToggle(true, false))
        assertFalse(shouldShowReadToggle(false, true))
        assertTrue(shouldShowReadToggle(true, true))
    }
}

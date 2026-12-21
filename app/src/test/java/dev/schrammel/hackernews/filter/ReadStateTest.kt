package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.plugin.rss.RssAdapter
import dev.schrammel.hackernews.plugin.rss.RssPlugin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadStateTest {

    private class Tracker : ReadTracker {
        val values = mutableMapOf<String, Boolean>()

        override fun isRead(storyId: String): Boolean = values[storyId] == true

        override fun toggleRead(storyId: String): Boolean {
            val next = !isRead(storyId)
            values[storyId] = next
            return next
        }
    }

    @Test
    fun readFilterUsesQualifiedKey() {
        val item = NewsItem(
            id = "1",
            title = "story",
            sourceId = "hacker-news",
            legacyReadKey = "1"
        )
        val tracker = Tracker().apply { values[item.key] = true }

        assertTrue(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(item, tracker))
        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_NOT_READ, "").matches(item, tracker))
    }

    @Test
    fun togglingItemDoesNotWriteLegacyRawMarker() {
        val item = NewsItem(
            id = "1",
            title = "story",
            sourceId = "hacker-news",
            legacyReadKey = "1"
        )
        val tracker = Tracker().apply {
            values[item.key] = true
            values["1"] = true
        }

        assertFalse(tracker.toggleRead(item))
        assertFalse(tracker.isRead(item.key))
        assertTrue(tracker.isRead("1"))
    }

    @Test
    fun legacyRawMarkerDoesNotLeakIntoRssItems() {
        val source = RssPlugin.source("rss", "RSS", "https://example.com/feed.xml")
        val item = RssAdapter.parse(
            "<rss><channel><item><guid>1</guid><title>RSS</title></item></channel></rss>",
            source
        ).single()
        val tracker = Tracker().apply { values["1"] = true }

        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(item, tracker))
    }

    @Test
    fun legacyRawMarkerDoesNotLeakIntoOtherSources() {
        val item = NewsItem(id = "1", title = "story", sourceId = "other")
        val tracker = Tracker().apply { values["1"] = true }

        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(item, tracker))
    }

    @Test
    fun unqualifiedItemDoesNotUseLegacyRawMarker() {
        val item = NewsItem(id = "1", title = "story")
        val tracker = Tracker().apply { values["1"] = true }

        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(item, tracker))
    }
}

package dev.schrammel.hackernews.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsModelsTest {

    @Test
    fun keyEscapesSourceAndIdDelimiters() {
        val first = NewsItem(id = "c", title = "first", sourceId = "a:b")
        val second = NewsItem(id = "b:c", title = "second", sourceId = "a")

        assertNotEquals(first.key, second.key)
    }

    @Test
    fun keySeparatesUnqualifiedAndQualifiedItems() {
        val unqualified = NewsItem(id = "a:b", title = "unqualified")
        val qualified = NewsItem(id = "b", title = "qualified", sourceId = "a")

        assertNotEquals(unqualified.key, qualified.key)
    }

    @Test
    fun keyEscapesLiteralPercentSequences() {
        val literal = NewsItem(id = "c", title = "literal", sourceId = "a%3Ab")
        val delimiter = NewsItem(id = "c", title = "delimiter", sourceId = "a:b")

        assertNotEquals(literal.key, delimiter.key)
    }

    @Test
    fun keyLeavesOrdinarySourceQualifiedIdsReadable() {
        val item = NewsItem(id = "shared", title = "story", sourceId = "one")

        assertEquals("s:one:shared", item.key)
    }

    @Test
    fun unknownPointsRemainVisibleInsteadOfBeingTreatedAsZero() {
        val unknown = NewsItem(id = "rss", title = "RSS", points = null)
        val below = NewsItem(id = "hn-low", title = "HN", points = 99)
        val atThreshold = NewsItem(id = "hn-ok", title = "HN", points = 100)

        assertTrue(unknown.meetsMinimumPoints(100))
        assertFalse(below.meetsMinimumPoints(100))
        assertTrue(atThreshold.meetsMinimumPoints(100))
    }

    @Test
    fun unqualifiedKeyDoesNotReuseRawLegacyId() {
        val item = NewsItem(id = "1", title = "story")

        assertNotEquals("1", item.key)
    }

    @Test
    fun httpUrlRejectsNonHttpAndMalformedLinks() {
        fun item(url: String) = NewsItem(id = "1", title = "story", url = url)

        assertEquals("https://example.com/story", item("https://example.com/story").httpUrl)
        assertNull(item("javascript:alert(1)").httpUrl)
        assertNull(item("file:///tmp/story").httpUrl)
        assertNull(item(":not a url").httpUrl)
    }
}

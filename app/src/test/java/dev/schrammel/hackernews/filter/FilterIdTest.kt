package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterIdTest {

    @Test
    fun idFilterUsesRawIdForSourceQualifiedItems() {
        val item = NewsItem(id = "raw:1", title = "story", sourceId = "source")

        assertTrue(Filter.Condition(Field.ID, Operator.EQUALS, "raw:1").matches(item))
        assertFalse(Filter.Condition(Field.ID, Operator.EQUALS, item.key).matches(item))
    }
}

package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertFalse
import org.junit.Test

class FilterNullMetricTest {

    @Test
    fun unknownPointsDoNotBehaveAsZeroInNumericComparisons() {
        val item = NewsItem(id = "rss", title = "RSS", points = null)

        assertFalse(Filter.Condition(Field.POINTS, Operator.LESS_THAN, "1").matches(item))
        assertFalse(Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "-1").matches(item))
    }
}

package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.news.NewsItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterValidationTest {

    private val story = NewsItem(
        id = "1",
        title = "Story",
        url = "https://example.com/story",
        points = 100
    )

    @Test
    fun regexValidationAcceptsValidPattern() {
        assertTrue(isValidRegex("https://example\\.com/.*"))
    }

    @Test
    fun regexValidationRejectsInvalidPattern() {
        assertFalse(isValidRegex("["))
    }

    @Test
    fun invalidRegexDoesNotMatchOrThrow() {
        val condition = Filter.Condition(Field.URL, Operator.URL_REGEX, "[")

        assertFalse(condition.matches(story))
    }

    @Test
    fun numericComparisonRejectsNonNumericFilterValue() {
        val condition = Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "not-a-number")

        assertFalse(condition.matches(story))
    }

    @Test
    fun numericComparisonRejectsNonNumericStoryValue() {
        val condition = Filter.Condition(Field.TITLE, Operator.LESS_THAN, "50")

        assertFalse(condition.matches(story))
    }
}

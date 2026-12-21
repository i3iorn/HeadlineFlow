package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.api.Story
import dev.schrammel.hackernews.filter.Filter.Condition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterTest {

    private val story = Story(
        id = "1",
        title = "Hello World",
        url = "https://example.com",
        author = "user1",
        points = 100,
        comments = 5,
        createdAt = "2026-01-01"
    )

    @Test
    fun condition_equals_matches() {
        assertTrue(Filter.Condition(Field.TITLE, Operator.EQUALS, "hello world").matches(story))
    }

    @Test
    fun condition_equals_case_insensitive() {
        assertTrue(Filter.Condition(Field.TITLE, Operator.EQUALS, "HELLO WORLD").matches(story))
    }

    @Test
    fun condition_equals_does_not_match() {
        assertFalse(Filter.Condition(Field.TITLE, Operator.EQUALS, "Goodbye").matches(story))
    }

    @Test
    fun condition_contains_matches() {
        assertTrue(Filter.Condition(Field.TITLE, Operator.CONTAINS, "world").matches(story))
    }

    @Test
    fun condition_not_contains_matches() {
        assertTrue(Filter.Condition(Field.TITLE, Operator.NOT_CONTAINS, "xyz").matches(story))
    }

    @Test
    fun condition_greater_than_matches() {
        assertTrue(Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50").matches(story))
    }

    @Test
    fun condition_less_than_matches() {
        assertTrue(Filter.Condition(Field.COMMENTS, Operator.LESS_THAN, "10").matches(story))
    }

    @Test
    fun condition_is_empty_matches() {
        val empty = Story("2", "X", "", "u", 0, 0, null)
        assertTrue(Filter.Condition(Field.URL, Operator.IS_EMPTY, "").matches(empty))
        assertTrue(Filter.Condition(Field.CREATED_AT, Operator.IS_EMPTY, "").matches(empty))
    }

    @Test
    fun condition_is_not_empty_matches() {
        assertTrue(Filter.Condition(Field.URL, Operator.IS_NOT_EMPTY, "").matches(story))
    }

    @Test
    fun group_and_matches_when_all_match() {
        val g = Filter.Group(Logic.AND, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50")
        ))
        assertTrue(g.matches(story))
    }

    @Test
    fun group_and_does_not_match_when_any_fails() {
        val g = Filter.Group(Logic.AND, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50")
        ))
        assertFalse(g.matches(story))
    }

    @Test
    fun group_or_matches_when_any_match() {
        val g = Filter.Group(Logic.OR, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "xyz"),
            Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50")
        ))
        assertTrue(g.matches(story))
    }

    @Test
    fun group_or_does_not_match_when_none_match() {
        val g = Filter.Group(Logic.OR, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "xyz"),
            Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50")
        ))
        assertFalse(g.matches(story))
    }

    @Test
    fun group_xor_matches_when_exactly_one_matches() {
        val g = Filter.Group(Logic.XOR, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "xyz"),
            Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50")
        ))
        assertTrue(g.matches(story))
    }

    @Test
    fun group_xor_does_not_match_when_both_match() {
        val g = Filter.Group(Logic.XOR, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50")
        ))
        assertFalse(g.matches(story))
    }

    @Test
    fun group_xor_does_not_match_when_none_match() {
        val g = Filter.Group(Logic.XOR, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "xyz"),
            Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50")
        ))
        assertFalse(g.matches(story))
    }

    @Test
    fun nested_group_matches() {
        val g = Filter.Group(Logic.AND, listOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Group(Logic.OR, listOf(
                Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50"),
                Filter.Condition(Field.AUTHOR, Operator.EQUALS, "user1")
            ))
        ))
        assertTrue(g.matches(story))
    }
}

class FilterListTest {

    private fun cond(value: String) = Filter.Condition(Field.TITLE, Operator.CONTAINS, value)

    @Test
    fun add_default_appends() {
        val list = FilterList()
        list.add(cond("a"))
        list.add(cond("b"))
        assertEquals(2, list.size)
        assertEquals("b", (list.all[1] as Filter.Condition).value)
    }

    @Test
    fun add_at_index_inserts() {
        val list = FilterList()
        list.add(cond("a"))
        list.add(cond("c"))
        list.add(cond("b"), 1)
        assertEquals(3, list.size)
        assertEquals("b", (list.all[1] as Filter.Condition).value)
    }

    @Test
    fun remove_at_deletes() {
        val list = FilterList()
        list.add(cond("a"))
        list.add(cond("b"))
        list.add(cond("c"))
        list.removeAt(1)
        assertEquals(2, list.size)
        assertEquals("c", (list.all[1] as Filter.Condition).value)
    }

    @Test
    fun move_reorders() {
        val list = FilterList()
        list.add(cond("a"))
        list.add(cond("b"))
        list.add(cond("c"))
        list.move(0, 2)
        assertEquals("b", (list.all[0] as Filter.Condition).value)
        assertEquals("c", (list.all[1] as Filter.Condition).value)
        assertEquals("a", (list.all[2] as Filter.Condition).value)
    }

    @Test
    fun set_modifies() {
        val list = FilterList()
        list.add(cond("a"))
        list.set(0, cond("z"))
        assertEquals("z", (list.all[0] as Filter.Condition).value)
    }

    @Test
    fun matches_and_logic() {
        val story = Story("1", "Hello", "https://x", "u", 100, 5, "2026-01-01")
        val list = FilterList(Logic.AND, mutableListOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Condition(Field.POINTS, Operator.GREATER_THAN, "50")
        ))
        assertTrue(list.matches(story))

        val list2 = FilterList(Logic.AND, mutableListOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "hello"),
            Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50")
        ))
        assertFalse(list2.matches(story))

        val list3 = FilterList(Logic.OR, mutableListOf(
            Filter.Condition(Field.TITLE, Operator.CONTAINS, "xyz"),
            Filter.Condition(Field.POINTS, Operator.LESS_THAN, "50")
        ))
        assertFalse(list3.matches(story))
    }
}

class TestReadTracker : ReadTracker {
    private val readIds = mutableSetOf<String>()
    fun mark(id: String) = readIds.add(id)
    override fun isRead(storyId: String): Boolean = readIds.contains(storyId)
    override fun toggleRead(storyId: String): Boolean {
        readIds.remove(storyId)
        return false
    }
}

class FilterReadTest {

    private val story = Story("1", "Hello", "https://x", "u", 100, 5, "2026-01-01")

    @Test
    fun is_read_matches_read_story() {
        val tracker = TestReadTracker().apply { mark(story.key) }
        assertTrue(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(story, tracker))
    }

    @Test
    fun is_read_does_not_match_unread_story() {
        val tracker = TestReadTracker()
        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_READ, "").matches(story, tracker))
    }

    @Test
    fun is_not_read_matches_unread_story() {
        val tracker = TestReadTracker()
        assertTrue(Filter.Condition(Field.TITLE, Operator.IS_NOT_READ, "").matches(story, tracker))
    }

    @Test
    fun is_not_read_does_not_match_read_story() {
        val tracker = TestReadTracker().apply { mark(story.key) }
        assertFalse(Filter.Condition(Field.TITLE, Operator.IS_NOT_READ, "").matches(story, tracker))
    }

    @Test
    fun read_filter_excludes_read_stories() {
        val tracker = TestReadTracker().apply { mark(story.key) }
        val list = FilterList(Logic.AND, mutableListOf(
            Condition(Field.TITLE, Operator.IS_NOT_READ, "")
        ))
        assertFalse(list.matches(story, tracker))
    }

    @Test
    fun read_filter_keeps_unread_stories() {
        val tracker = TestReadTracker()
        val list = FilterList(Logic.AND, mutableListOf(
            Condition(Field.TITLE, Operator.IS_NOT_READ, "")
        ))
        assertTrue(list.matches(story, tracker))
    }

    @Test
    fun url_regex_matches_matching_url() {
        assertTrue(Filter.Condition(Field.URL, Operator.URL_REGEX, "https://.*").matches(story, null))
    }

    @Test
    fun url_regex_does_not_match_non_matching_url() {
        assertFalse(Filter.Condition(Field.URL, Operator.URL_REGEX, "https://news\\.com").matches(story, null))
    }

    @Test
    fun url_regex_matches_empty_url_as_false() {
        val noUrl = Story("2", "X", "", "u", 0, 0, null)
        assertFalse(Filter.Condition(Field.URL, Operator.URL_REGEX, ".+").matches(noUrl, null))
    }
}


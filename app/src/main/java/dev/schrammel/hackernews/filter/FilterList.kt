package dev.schrammel.hackernews.filter

import dev.schrammel.hackernews.news.NewsItem

class FilterList(
    val logic: Logic = Logic.AND,
    private val filters: MutableList<Filter> = mutableListOf()
) {
    fun matches(story: NewsItem, readTracker: ReadTracker? = null): Boolean {
        val results = filters.map { it.matches(story, readTracker) }
        return when (logic) {
            Logic.AND -> results.all { it }
            Logic.OR -> results.any { it }
            Logic.XOR -> results.count { it } == 1
        }
    }

    val size: Int get() = filters.size
    val all: List<Filter> get() = filters.toList()

    fun add(filter: Filter, index: Int = filters.size) {
        filters.add(index, filter)
    }

    fun removeAt(index: Int) {
        require(index in filters.indices)
        filters.removeAt(index)
    }

    fun move(fromIndex: Int, toIndex: Int) {
        require(fromIndex in filters.indices)
        require(toIndex in filters.indices)
        val filter = filters.removeAt(fromIndex)
        filters.add(toIndex, filter)
    }

    fun set(index: Int, filter: Filter) {
        require(index in filters.indices)
        filters[index] = filter
    }

    fun clear() {
        filters.clear()
    }
}

package dev.schrammel.hackernews.ui

import dev.schrammel.hackernews.filter.FilterList
import dev.schrammel.hackernews.filter.ReadTracker
import dev.schrammel.hackernews.news.NewsItem

/** Applies the user's display rules without changing the fetched or cached source pages. */
internal fun visibleStories(
    stories: List<NewsItem>,
    minPoints: Int,
    sortMode: String,
    filters: FilterList,
    readTracker: ReadTracker?
): List<NewsItem> = stories
    .filter { it.meetsMinimumPoints(minPoints) }
    .filter { filters.matches(it, readTracker) }
    .let {
        if (sortMode == "POINTS") {
            it.sortedByDescending { item -> item.points ?: Int.MIN_VALUE }
        } else {
            it
        }
    }

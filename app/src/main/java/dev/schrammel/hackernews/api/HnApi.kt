package dev.schrammel.hackernews.api

import dev.schrammel.hackernews.plugin.hackernews.HackerNewsAdapter
import dev.schrammel.hackernews.plugin.hackernews.HackerNewsPlugin

/** Compatibility facade for callers of the original Hacker News API. */
object HnApi {
    data class ApiResult(
        val stories: List<Story>,
        val totalPages: Int
    )

    fun frontPageUrl(page: Int, hitsPerPage: Int): String =
        HackerNewsAdapter.frontPageUrl(page, hitsPerPage)

    fun searchUrl(query: String, page: Int, hitsPerPage: Int): String =
        HackerNewsAdapter.searchUrl(query, page, hitsPerPage)

    fun parse(json: String): ApiResult {
        val result = HackerNewsAdapter.parse(json, HackerNewsPlugin.source())
        return ApiResult(stories = result.items, totalPages = result.totalPages)
    }
}

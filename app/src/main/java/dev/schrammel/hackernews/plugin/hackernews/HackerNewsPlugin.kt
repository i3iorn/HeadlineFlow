package dev.schrammel.hackernews.plugin.hackernews

import dev.schrammel.hackernews.news.HttpNewsFetcher
import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsPlugin
import dev.schrammel.hackernews.news.NewsSource

class HackerNewsPlugin(
    fetcher: NewsFetcher = HttpNewsFetcher()
) : NewsPlugin {
    override val id: String = DEFAULT_SOURCE_ID
    override val adapters = listOf(HackerNewsAdapter(fetcher))

    companion object {
        const val DEFAULT_SOURCE_ID = "hacker-news"
        const val DEFAULT_SOURCE_NAME = "Hacker News"

        fun source(
            id: String = DEFAULT_SOURCE_ID,
            name: String = DEFAULT_SOURCE_NAME,
            apiBaseUrl: String = HackerNewsAdapter.DEFAULT_API_BASE
        ): NewsSource = NewsSource(
            id = id,
            name = name,
            type = HackerNewsAdapter.SOURCE_TYPE,
            url = apiBaseUrl
        )
    }
}

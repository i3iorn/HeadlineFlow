package dev.schrammel.hackernews.plugin.rss

import dev.schrammel.hackernews.news.HttpNewsFetcher
import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsPlugin
import dev.schrammel.hackernews.news.NewsSource

class RssPlugin(
    fetcher: NewsFetcher = HttpNewsFetcher()
) : NewsPlugin {
    override val id: String = "rss"
    override val adapters = listOf(RssAdapter(fetcher))

    companion object {
        fun source(id: String, name: String, feedUrl: String): NewsSource = NewsSource(
            id = id,
            name = name,
            type = RssAdapter.SOURCE_TYPE,
            url = feedUrl
        )
    }
}

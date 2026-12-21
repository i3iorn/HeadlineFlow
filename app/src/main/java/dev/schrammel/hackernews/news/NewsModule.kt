package dev.schrammel.hackernews.news

import dev.schrammel.hackernews.plugin.hackernews.HackerNewsPlugin
import dev.schrammel.hackernews.plugin.rss.RssPlugin

/** Composition root for the app's built-in plugins. */
object NewsModule {
    fun defaultSources(rssFeeds: String = ""): List<NewsSource> {
        val feeds = rssFeeds.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return listOf(HackerNewsPlugin.source()) + feeds.map { url ->
            RssPlugin.source(id = "rss:$url", name = url, feedUrl = url)
        }
    }

    fun createAggregator(
        sources: List<NewsSource> = defaultSources(),
        fetcher: NewsFetcher = HttpNewsFetcher()
    ): NewsAggregator {
        val registry = NewsPluginRegistry(
            listOf(HackerNewsPlugin(fetcher), RssPlugin(fetcher))
        )
        return NewsAggregator(sources = sources, registry = registry)
    }
}

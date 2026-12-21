package dev.schrammel.hackernews.news

/**
 * Converts one kind of source into the source-neutral news format.
 * Implementations must return unique item keys within a source. Partial pages
 * must provide [NewsPage.totalItems] so callers can paginate without data loss.
 */
interface NewsAdapter {
    val sourceType: String

    fun fetch(source: NewsSource, request: NewsRequest): NewsPage
}

/** A plugin groups the adapters for one or more delivery mechanisms. */
interface NewsPlugin {
    val id: String
    val adapters: List<NewsAdapter>
}

/** Resolves a source to the adapter registered for its delivery type. */
class NewsPluginRegistry(plugins: List<NewsPlugin>) {
    private val adaptersBySourceType = plugins
        .flatMap { it.adapters }
        .associateBy { it.sourceType }

    fun adapterFor(source: NewsSource): NewsAdapter =
        adaptersBySourceType[source.type]
            ?: throw IllegalArgumentException("No news adapter for source type '${source.type}'")
}

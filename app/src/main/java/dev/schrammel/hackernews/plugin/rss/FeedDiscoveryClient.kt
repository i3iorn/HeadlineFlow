package dev.schrammel.hackernews.plugin.rss

import dev.schrammel.hackernews.news.HttpNewsFetcher
import dev.schrammel.hackernews.news.NewsFetcher
import org.json.JSONArray
import java.net.URI
import java.net.URLEncoder

data class DiscoveredFeed(
    val title: String,
    val url: String,
    val siteName: String? = null
)

class FeedDiscoveryClient(
    private val fetcher: NewsFetcher = HttpNewsFetcher(),
    private val endpoint: String = DEFAULT_ENDPOINT
) {
    companion object {
        const val DEFAULT_ENDPOINT = "https://origin.feedsearch.dev/api/v1/search"
    }

    fun search(websiteUrl: String): List<DiscoveredFeed> {
        val normalizedUrl = normalizeWebsiteUrl(websiteUrl)
        val encodedUrl = URLEncoder.encode(normalizedUrl, "UTF-8")
        val separator = if (endpoint.contains('?')) '&' else '?'
        val requestUrl = "$endpoint${separator}url=$encodedUrl&info=true&favicon=false&opml=false&skip_crawl=false"
        val root = JSONArray(fetcher.get(requestUrl))
        val feeds = mutableListOf<DiscoveredFeed>()
        for (index in 0 until root.length()) {
            val item = root.optJSONObject(index) ?: continue
            val url = item.optString("url").trim()
            if (!isHttpUrl(url)) continue
            val siteName = item.optString("site_name").trim().ifEmpty { null }
            val title = item.optString("title").trim().ifEmpty { siteName ?: url }
            feeds += DiscoveredFeed(title = title, url = url, siteName = siteName)
        }
        return feeds.distinctBy { it.url }
    }

    private fun normalizeWebsiteUrl(input: String): String {
        val value = input.trim()
        require(value.isNotEmpty()) { "Website URL must not be empty" }
        val withScheme = if (value.contains("://")) value else "https://$value"
        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid website URL", e)
        }
        require(isHttpUri(uri)) { "Website URL must use HTTP(S)" }
        return withScheme
    }

    private fun isHttpUrl(value: String): Boolean = try {
        isHttpUri(URI(value))
    } catch (_: Exception) {
        false
    }

    private fun isHttpUri(uri: URI): Boolean {
        val scheme = uri.scheme
        return !uri.host.isNullOrBlank() &&
            (scheme?.equals("http", ignoreCase = true) == true ||
                scheme?.equals("https", ignoreCase = true) == true)
    }
}

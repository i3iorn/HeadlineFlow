package dev.schrammel.hackernews.plugin.hackernews

import dev.schrammel.hackernews.news.HttpNewsFetcher
import dev.schrammel.hackernews.news.NewsAdapter
import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.news.NewsPage
import dev.schrammel.hackernews.news.NewsRequest
import dev.schrammel.hackernews.news.NewsSource
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class HackerNewsAdapter(
    private val fetcher: NewsFetcher = HttpNewsFetcher()
) : NewsAdapter {
    override val sourceType: String = SOURCE_TYPE

    override fun fetch(source: NewsSource, request: NewsRequest): NewsPage {
        require(source.type == sourceType) { "Expected ${sourceType} source, got ${source.type}" }
        val url = if (request.query.isBlank()) {
            frontPageUrl(request.page, request.pageSize, source.url)
        } else {
            searchUrl(request.query, request.page, request.pageSize, source.url)
        }
        return parse(fetcher.get(url), source)
    }

    companion object {
        const val SOURCE_TYPE = "hackernews"
        const val DEFAULT_API_BASE = "https://hn.algolia.com/api/v1"
        const val DEFAULT_SOURCE_ID = "hacker-news"
        const val DEFAULT_SOURCE_NAME = "Hacker News"

        fun frontPageUrl(
            page: Int,
            hitsPerPage: Int,
            base: String = DEFAULT_API_BASE
        ): String = "${base.trimEnd('/')}/search?tags=front_page&page=$page&hitsPerPage=$hitsPerPage"

        fun searchUrl(
            query: String,
            page: Int,
            hitsPerPage: Int,
            base: String = DEFAULT_API_BASE
        ): String {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            return "${base.trimEnd('/')}/search?query=$encodedQuery&tags=story&page=$page&hitsPerPage=$hitsPerPage"
        }

        fun parse(json: String, source: NewsSource): NewsPage {
            val root = JSONObject(json)
            val hits = root.optJSONArray("hits") ?: JSONArray()
            val items = mutableListOf<NewsItem>()
            for (index in 0 until hits.length()) {
                val hit = hits.optJSONObject(index) ?: continue
                if (hit.isNull("objectID")) {
                    throw IllegalArgumentException("Hacker News hit is missing objectID")
                }
                val id = hit.optString("objectID").trim()
                if (id.isBlank()) {
                    throw IllegalArgumentException("Hacker News hit is missing objectID")
                }
                try {
                    items.add(
                        NewsItem(
                            id = id,
                            title = hit.optString("title").ifEmpty { "(untitled)" },
                            url = hit.optString("url").ifEmpty { null },
                            author = hit.optString("author").ifEmpty { null },
                            points = optionalInt(hit, "points"),
                            comments = optionalInt(hit, "num_comments"),
                            createdAt = hit.optString("created_at").ifEmpty { null },
                            sourceId = source.id,
                            sourceName = source.name,
                            legacyReadKey = if (
                                source.id == DEFAULT_SOURCE_ID &&
                                source.url.trimEnd('/') == DEFAULT_API_BASE
                            ) id else null
                        )
                    )
                } catch (_: Exception) {
                    // Validate the response below instead of returning a partial page.
                }
            }
            val uniqueItems = items.distinctBy { it.key }
            if (uniqueItems.size != items.size || items.size != hits.length()) {
                throw IllegalArgumentException("Hacker News response contained duplicate or malformed hits")
            }
            return NewsPage(
                items = uniqueItems,
                totalPages = root.optInt("nbPages", 1).coerceAtLeast(1),
                totalItems = root.optInt("nbHits", -1).takeIf { it >= 0 }
            )
        }

        private fun optionalInt(json: JSONObject, key: String): Int? {
            if (!json.has(key) || json.isNull(key)) return null
            return when (val value = json.opt(key)) {
                is Number -> value.toInt()
                is String -> value.toIntOrNull()
                else -> null
            }
        }
    }
}

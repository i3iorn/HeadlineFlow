package dev.schrammel.hackernews.news

import java.net.URI

/**
 * Source-neutral representation of a news item.
 *
 * [id] is stable within a source. [key] adds a type tag and percent-encoding so
 * qualified and unqualified items cannot collide. [legacyReadKey] is an opt-in raw ID
 * used only by adapters migrating pre-source-qualified read state.
 */
data class NewsItem(
    val id: String,
    val title: String,
    val url: String? = null,
    val author: String? = null,
    val points: Int? = null,
    val comments: Int? = null,
    val createdAt: String? = null,
    val sourceId: String = "",
    val sourceName: String = "",
    val legacyReadKey: String? = null
) {
    val key: String
        get() = if (sourceId.isEmpty()) {
            "u:${id.encodeKeyPart()}"
        } else {
            "s:${sourceId.encodeKeyPart()}:${id.encodeKeyPart()}"
        }

    val httpUrl: String?
        get() = url?.let { candidate ->
            try {
                val uri = URI(candidate)
                val validScheme = uri.scheme?.equals("http", ignoreCase = true) == true ||
                    uri.scheme?.equals("https", ignoreCase = true) == true
                if (validScheme && !uri.host.isNullOrBlank()) candidate else null
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Null points mean unknown, not zero. Keep unknown-metric items visible so
     * sources such as RSS are not hidden by the Hacker News threshold.
     */
    fun meetsMinimumPoints(minPoints: Int): Boolean = points?.let { it >= minPoints } ?: true
}

/** Percent-encoding keeps both parts unambiguous without changing ordinary keys. */
private fun String.encodeKeyPart(): String = replace("%", "%25").replace(":", "%3A")

data class NewsRequest(
    val query: String = "",
    val page: Int = 0,
    val pageSize: Int = 30
)

data class NewsError(
    val sourceId: String,
    val sourceName: String,
    val message: String
)

data class NewsPage(
    val items: List<NewsItem>,
    val totalPages: Int = 1,
    val errors: List<NewsError> = emptyList(),
    val totalItems: Int? = null
)

/**
 * A configured input to an adapter. [type] identifies the delivery mechanism,
 * while [url] is interpreted by that mechanism's adapter.
 */
data class NewsSource(
    val id: String,
    val name: String,
    val type: String,
    val url: String
)

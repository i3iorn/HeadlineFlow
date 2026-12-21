package dev.schrammel.hackernews.plugin.rss

import dev.schrammel.hackernews.news.HttpNewsFetcher
import dev.schrammel.hackernews.news.NewsAdapter
import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.news.NewsPage
import dev.schrammel.hackernews.news.NewsRequest
import dev.schrammel.hackernews.news.NewsSource
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.net.URI
import javax.xml.parsers.SAXParserFactory

class RssAdapter(
    private val fetcher: NewsFetcher = HttpNewsFetcher()
) : NewsAdapter {
    override val sourceType: String = SOURCE_TYPE

    override fun fetch(source: NewsSource, request: NewsRequest): NewsPage {
        require(source.type == sourceType) { "Expected ${sourceType} source, got ${source.type}" }
        requireHttpUrl(source.url)
        require(request.page >= 0) { "page must be non-negative" }
        require(request.pageSize > 0) { "pageSize must be positive" }
        val allItems = parse(fetcher.get(source.url), source)
        val query = request.query.trim()
        val items = if (query.isEmpty()) allItems else allItems.filter { item ->
            listOf(item.title, item.url, item.author).filterNotNull()
                .any { value -> value.contains(query, ignoreCase = true) }
        }
        val pageSize = request.pageSize.toLong()
        val totalPages = if (items.isEmpty()) 1L else (items.size.toLong() + pageSize - 1) / pageSize
        val fromIndex = request.page.toLong() * pageSize
        val pageItems = if (fromIndex >= items.size.toLong()) {
            emptyList()
        } else {
            items.drop(fromIndex.toInt()).take(request.pageSize)
        }
        return NewsPage(
            items = pageItems,
            totalPages = totalPages.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            totalItems = items.size
        )
    }

    companion object {
        const val SOURCE_TYPE = "rss"
        const val MAX_XML_CHARS = 1024 * 1024
        const val MAX_XML_DEPTH = 100
        const val MAX_ITEMS = 10_000

        fun parse(xml: String, source: NewsSource): List<NewsItem> {
            require(xml.length <= MAX_XML_CHARS) { "XML input exceeds $MAX_XML_CHARS characters" }
            if (xml.contains("<!DOCTYPE", ignoreCase = true)) {
                throw SAXException("DOCTYPE declarations are not allowed")
            }
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                }
                runCatching {
                    setFeature("http://xml.org/sax/features/external-general-entities", false)
                }
                runCatching {
                    setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                }
                runCatching {
                    setFeature("http://javax.xml.XMLConstants/feature/secure-processing", true)
                }
                runCatching {
                    setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
                }
            }
            // DOCTYPE is rejected above and the entity resolver returns empty input,
            // so optional parser features cannot enable external entity resolution.
            val reader = factory.newSAXParser().xmlReader
            reader.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            runCatching {
                reader.setProperty("http://javax.xml.XMLConstants/property/accessExternalDTD", "")
                reader.setProperty("http://javax.xml.XMLConstants/property/accessExternalSchema", "")
            }
            val handler = RssHandler(source)
            reader.setContentHandler(handler)
            reader.parse(InputSource(StringReader(xml)))
            val items = handler.items
            if (items.distinctBy { it.key }.size != items.size) {
                throw SAXException("RSS feed contains duplicate item identifiers")
            }
            return items
        }

        private fun requireHttpUrl(url: String) {
            val scheme = try {
                URI(url).scheme
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid feed URL", e)
            }
            require(
                scheme != null &&
                    (scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true))
            ) { "RSS feed URL must use HTTP(S)" }
        }
    }
}

/** SAX keeps memory bounded by the current item instead of constructing a DOM. */
private class RssHandler(
    private val source: NewsSource
) : DefaultHandler() {
    val items = mutableListOf<NewsItem>()

    private var depth = 0
    private var itemDepth = -1
    private var fieldDepth = -1
    private var fieldName: String? = null
    private var text = StringBuilder()
    private var currentItem: ItemFields? = null

    override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
        depth++
        if (depth > RssAdapter.MAX_XML_DEPTH) {
            throw SAXException("XML nesting exceeds ${RssAdapter.MAX_XML_DEPTH} levels")
        }
        val name = elementName(localName, qName)
        if (name == "item" && currentItem == null) {
            currentItem = ItemFields()
            itemDepth = depth
            return
        }
        if (currentItem == null) return
        if (depth == itemDepth + 1) {
            fieldName = when (name) {
                "title" -> "title"
                "link" -> "link"
                "guid" -> "guid"
                "id" -> "id"
                "creator" -> "creator"
                "author" -> "author"
                "pubDate" -> "pubDate"
                "published" -> "published"
                "updated" -> "updated"
                else -> null
            }
            if (fieldName != null) {
                fieldDepth = depth
                text = StringBuilder()
            }
        }
    }

    override fun characters(ch: CharArray?, start: Int, length: Int) {
        if (ch != null && fieldName != null) text.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        val name = elementName(localName, qName)
        val item = currentItem
        if (item != null && fieldName != null && depth == fieldDepth) {
            item.set(fieldName!!, text.toString().trim().ifEmpty { null })
            fieldName = null
            fieldDepth = -1
            text = StringBuilder()
        }
        if (item != null && name == "item" && depth == itemDepth) {
            if (items.size >= RssAdapter.MAX_ITEMS) {
                throw SAXException("RSS item count exceeds ${RssAdapter.MAX_ITEMS}")
            }
            item.build(source)?.let(items::add)
            currentItem = null
            itemDepth = -1
            fieldName = null
            fieldDepth = -1
        }
        depth--
    }

    private fun elementName(localName: String?, qName: String?): String =
        localName?.takeIf { it.isNotEmpty() } ?: qName?.substringAfter(':').orEmpty()
}

private class ItemFields {
    var title: String? = null
    var link: String? = null
    var guid: String? = null
    var id: String? = null
    var creator: String? = null
    var author: String? = null
    var pubDate: String? = null
    var published: String? = null
    var updated: String? = null

    fun set(name: String, value: String?) {
        when (name) {
            "title" -> title = value
            "link" -> link = value
            "guid" -> guid = value
            "id" -> id = value
            "creator" -> creator = value
            "author" -> author = value
            "pubDate" -> pubDate = value
            "published" -> published = value
            "updated" -> updated = value
        }
    }

    fun build(source: NewsSource): NewsItem? {
        val resolvedId = guid ?: id ?: link
            ?: throw SAXException("RSS item is missing a stable identifier")
        if (resolvedId.isBlank()) {
            throw SAXException("RSS item is missing a stable identifier")
        }
        val resolvedTitle = title ?: "(untitled)"
        return NewsItem(
            id = resolvedId,
            title = resolvedTitle,
            url = link,
            author = creator ?: author,
            createdAt = pubDate ?: published ?: updated,
            sourceId = source.id,
            sourceName = source.name,
            legacyReadKey = null
        )
    }
}

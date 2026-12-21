package dev.schrammel.hackernews.plugin.hackernews

import dev.schrammel.hackernews.news.NewsFetcher
import dev.schrammel.hackernews.news.NewsRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HackerNewsAdapterTest {

    private class FakeFetcher(private val response: String) : NewsFetcher {
        var requestedUrl: String? = null

        override fun get(url: String): String {
            requestedUrl = url
            return response
        }
    }

    private fun response(): String = JSONObject().apply {
        put("nbPages", 4)
        put("hits", JSONArray().apply {
            put(JSONObject().apply {
                put("objectID", "1")
                put("title", "T")
                put("url", "https://example.com/story")
                put("author", "author")
                put("points", 5)
                put("num_comments", 2)
                put("created_at", "2026-01-01")
            })
        })
    }.toString()

    @Test
    fun fetchUsesFrontPageEndpointAndReturnsSourceNeutralItems() {
        val fetcher = FakeFetcher(response())
        val adapter = HackerNewsAdapter(fetcher)
        val source = HackerNewsPlugin.source(apiBaseUrl = "https://hn.example/api/v1")

        val result = adapter.fetch(source, NewsRequest(page = 2, pageSize = 20))

        assertTrue(fetcher.requestedUrl!!.contains("tags=front_page"))
        assertTrue(fetcher.requestedUrl!!.contains("page=2"))
        assertTrue(fetcher.requestedUrl!!.contains("hitsPerPage=20"))
        assertTrue(fetcher.requestedUrl!!.startsWith("https://hn.example/api/v1/"))
        assertEquals(4, result.totalPages)
        assertEquals(1, result.items.size)
        assertEquals("T", result.items[0].title)
        assertEquals(5, result.items[0].points)
        assertEquals(source.id, result.items[0].sourceId)
        assertEquals(source.name, result.items[0].sourceName)
        assertNull(result.items[0].legacyReadKey)
    }

    @Test
    fun parseKeepsMissingAndNullMetricsUnknown() {
        val json = JSONObject().apply {
            put("nbPages", 1)
            put("hits", JSONArray().apply {
                put(JSONObject().apply {
                    put("objectID", "missing")
                    put("title", "Missing metrics")
                })
                put(JSONObject().apply {
                    put("objectID", "null")
                    put("title", "Null metrics")
                    put("points", JSONObject.NULL)
                    put("num_comments", JSONObject.NULL)
                })
            })
        }.toString()

        val items = HackerNewsAdapter.parse(json, HackerNewsPlugin.source()).items

        assertNull(items[0].points)
        assertNull(items[0].comments)
        assertNull(items[1].points)
        assertNull(items[1].comments)
    }

    @Test
    fun parseRejectsDuplicateHitsInsteadOfReportingIncorrectTotal() {
        val hit = JSONObject().apply {
            put("objectID", "same")
            put("title", "Duplicate")
        }
        val json = JSONObject().apply {
            put("nbPages", 1)
            put("nbHits", 2)
            put("hits", JSONArray().apply {
                put(hit)
                put(hit)
            })
        }.toString()

        assertThrows(IllegalArgumentException::class.java) {
            HackerNewsAdapter.parse(json, HackerNewsPlugin.source())
        }
    }

    @Test
    fun parseRejectsMissingObjectId() {
        val json = JSONObject().apply {
            put("nbPages", 1)
            put("hits", JSONArray().apply {
                put(JSONObject().apply { put("title", "Missing ID") })
            })
        }.toString()

        assertThrows(IllegalArgumentException::class.java) {
            HackerNewsAdapter.parse(json, HackerNewsPlugin.source())
        }
    }

    @Test
    fun customSourceDoesNotInheritLegacyReadMarker() {
        val source = HackerNewsPlugin.source(
            id = "custom",
            apiBaseUrl = "https://hn.example/api/v1"
        )

        val result = HackerNewsAdapter.parse(response(), source)

        assertNull(result.items[0].legacyReadKey)
    }

    @Test
    fun defaultSourceRetainsLegacyReadMarker() {
        val result = HackerNewsAdapter.parse(response(), HackerNewsPlugin.source())

        assertEquals("1", result.items[0].legacyReadKey)
    }
}

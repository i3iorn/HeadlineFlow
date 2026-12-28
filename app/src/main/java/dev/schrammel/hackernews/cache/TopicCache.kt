package dev.schrammel.hackernews.cache

import android.content.Context
import dev.schrammel.hackernews.filter.ReadTracker
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.prefs.Preferences
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class TopicCache(
    private val context: Context,
    private val prefs: Preferences
) : ReadTracker {
    private val sp = context.getSharedPreferences("hn_cache", Context.MODE_PRIVATE)
    private companion object {
        const val KEY_ENTRIES = "entries"
    }

    data class Entry(val seenAt: Long, val read: Boolean)

    private val entries = ConcurrentHashMap<String, Entry>()

    init {
        load()
    }

    val ttlMillis: Long
        get() = (prefs.cacheDurationMinutes * 60L * 1000L)

    val maxSize: Int
        get() = prefs.cacheMaxSize

    val entriesSize: Int
        get() = entries.size

    val readCount: Int
        get() = entries.values.count { it.read }

    override fun isRead(storyId: String): Boolean = entries[storyId]?.read ?: false

    override fun toggleRead(storyId: String): Boolean {
        val next = !isRead(storyId)
        markRead(storyId, next)
        return next
    }

    fun recordSeen(storyId: String, now: Long = System.currentTimeMillis()) {
        entries[storyId] = Entry(now, entries[storyId]?.read ?: false)
        save()
        evict()
    }

    /** Migrates a legacy raw-ID read marker when the item is first seen. */
    fun recordSeen(story: NewsItem, now: Long = System.currentTimeMillis()) {
        recordSeen(listOf(story), now)
    }

    /** Records a fetched page with one persistence and eviction pass. */
    fun recordSeen(stories: List<NewsItem>, now: Long = System.currentTimeMillis()) {
        for (story in stories) {
            val legacyKey = story.legacyReadKey
            val read = entries[story.key]?.read
                ?: legacyKey?.let { entries[it]?.read }
                ?: false
            entries[story.key] = Entry(now, read)
            if (legacyKey != null && legacyKey != story.key) entries.remove(legacyKey)
        }
        save()
        evict()
    }

    fun markRead(storyId: String, read: Boolean = true) {
        entries[storyId] = entries[storyId]?.let { Entry(it.seenAt, read) } ?: Entry(System.currentTimeMillis(), read)
        save()
    }

    fun evict() {
        val now = System.currentTimeMillis()
        val expired = entries.entries.asSequence()
            .filter { now - it.value.seenAt >= ttlMillis }
            .map { it.key }
            .toList()
        for (k in expired) entries.remove(k)
        if (entries.size > maxSize) {
            entries.entries.sortedBy { it.value.seenAt }
                .take(entries.size - maxSize)
                .forEach { entries.remove(it.key) }
        }
        save()
    }

    private fun save() {
        val obj = JSONObject()
        for ((id, e) in entries) {
            obj.put(id, JSONObject().put("seenAt", e.seenAt).put("read", e.read))
        }
        sp.edit().putString(KEY_ENTRIES, obj.toString()).apply()
    }

    private fun load() {
        val json = sp.getString(KEY_ENTRIES, "") ?: return
        if (json.isBlank()) return
        try {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val o = obj.getJSONObject(id)
                entries[id] = Entry(o.getLong("seenAt"), o.getBoolean("read"))
            }
        } catch (_: Exception) {
            entries.clear()
        }
    }
}

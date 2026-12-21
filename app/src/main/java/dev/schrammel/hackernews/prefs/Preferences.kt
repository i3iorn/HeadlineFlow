package dev.schrammel.hackernews.prefs

import android.content.Context

class Preferences(context: Context) {
    private val sp = context.getSharedPreferences("hn_prefs", Context.MODE_PRIVATE)

    var minPoints: Int
        get() = PreferenceClamp.minPoints(sp.getInt(KEY_MIN_POINTS, DEFAULT_MIN_POINTS))
        set(v) = sp.edit().putInt(KEY_MIN_POINTS, PreferenceClamp.minPoints(v)).apply()

    var pageSize: Int
        get() = PreferenceClamp.pageSize(sp.getInt(KEY_PAGE_SIZE, DEFAULT_PAGE_SIZE))
        set(v) = sp.edit().putInt(KEY_PAGE_SIZE, PreferenceClamp.pageSize(v)).apply()

    var sortMode: String
        get() = PreferenceClamp.sortMode(sp.getString(KEY_SORT, DEFAULT_SORT))
        set(v) = sp.edit().putString(KEY_SORT, PreferenceClamp.sortMode(v)).apply()

    var query: String
        get() = PreferenceClamp.query(sp.getString(KEY_QUERY, ""))
        set(v) = sp.edit().putString(KEY_QUERY, PreferenceClamp.query(v)).apply()

    var rssFeeds: String
        get() = sp.getString(KEY_RSS_FEEDS, "") ?: ""
        set(v) = sp.edit().putString(KEY_RSS_FEEDS, v).apply()

    var cacheDurationMinutes: Int
        get() = PreferenceClamp.cacheDurationMinutes(sp.getInt(KEY_CACHE_DURATION, DEFAULT_CACHE_DURATION_MINUTES))
        set(v) = sp.edit().putInt(KEY_CACHE_DURATION, PreferenceClamp.cacheDurationMinutes(v)).apply()

    var cacheMaxSize: Int
        get() = PreferenceClamp.cacheMaxSize(sp.getInt(KEY_CACHE_MAX_SIZE, DEFAULT_CACHE_MAX_SIZE))
        set(v) = sp.edit().putInt(KEY_CACHE_MAX_SIZE, PreferenceClamp.cacheMaxSize(v)).apply()

    var themeMode: String
        get() = PreferenceClamp.themeMode(sp.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE))
        set(v) = sp.edit().putString(KEY_THEME_MODE, PreferenceClamp.themeMode(v)).apply()

    var fontSize: Int
        get() = PreferenceClamp.fontSize(sp.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE))
        set(v) = sp.edit().putInt(KEY_FONT_SIZE, PreferenceClamp.fontSize(v)).apply()

    companion object {
        const val DEFAULT_MIN_POINTS = 100
        const val DEFAULT_PAGE_SIZE = 30
        const val DEFAULT_SORT = "NEWEST"
        const val DEFAULT_CACHE_DURATION_MINUTES = 1440
        const val DEFAULT_CACHE_MAX_SIZE = 1000
        const val DEFAULT_THEME_MODE = "LIGHT"
        const val DEFAULT_FONT_SIZE = 16
        private const val KEY_MIN_POINTS = "min_points"
        private const val KEY_PAGE_SIZE = "page_size"
        private const val KEY_SORT = "sort_mode"
        private const val KEY_QUERY = "query"
        private const val KEY_RSS_FEEDS = "rss_feeds"
        private const val KEY_CACHE_DURATION = "cache_duration_minutes"
        private const val KEY_CACHE_MAX_SIZE = "cache_max_size"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_FONT_SIZE = "font_size"
    }
}
package dev.schrammel.hackernews

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.app.AlertDialog
import android.app.Activity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.schrammel.hackernews.R
import dev.schrammel.hackernews.news.NewsAggregator
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.news.NewsModule
import dev.schrammel.hackernews.news.NewsRequest
import dev.schrammel.hackernews.cache.TopicCache
import dev.schrammel.hackernews.filter.Field
import dev.schrammel.hackernews.filter.Filter
import dev.schrammel.hackernews.filter.Filter.Condition
import dev.schrammel.hackernews.filter.FilterList
import dev.schrammel.hackernews.filter.Logic
import dev.schrammel.hackernews.filter.Operator
import dev.schrammel.hackernews.prefs.PreferenceClamp
import dev.schrammel.hackernews.prefs.Preferences
import dev.schrammel.hackernews.ui.ConditionEditorDialog
import dev.schrammel.hackernews.ui.FilterEditorDialog
import dev.schrammel.hackernews.ui.SettingsDialog
import dev.schrammel.hackernews.ui.StoryAdapter
import dev.schrammel.hackernews.filter.FilterStorage
import java.util.concurrent.Executors

private const val MATCH_PARENT = -1
private const val WRAP_CONTENT = -2

private fun Context.themeColor(attr: Int, default: Int): Int {
    val ta = theme.obtainStyledAttributes(intArrayOf(attr))
    val color = ta.getColor(0, default)
    ta.recycle()
    return color
}

class MainActivity : Activity() {

    private lateinit var prefs: Preferences
    private lateinit var cache: TopicCache
    private lateinit var filterStorage: FilterStorage
    private lateinit var filterList: FilterList
    private lateinit var queryInput: EditText
    private lateinit var statusView: TextView
    private lateinit var filterStatusView: TextView
    private lateinit var listView: RecyclerView
    private lateinit var pageBar: LinearLayout
    private lateinit var prevPageBtn: Button
    private lateinit var pageIndicator: TextView
    private lateinit var nextPageBtn: Button
    private lateinit var storyAdapter: StoryAdapter
    private lateinit var newsAggregator: NewsAggregator
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var isLoading = false
    private var currentPage = 0
    private var totalPages = 1
    private var currentStories = emptyList<NewsItem>()
    private val unknownError = "unknown error"

    override fun onCreate(savedInstanceState: Bundle?) {
        val sp = getSharedPreferences("hn_prefs", Context.MODE_PRIVATE)
        val themeMode = PreferenceClamp.themeMode(sp.getString("theme_mode", PreferenceClamp.DEFAULT_THEME_MODE))
        when (themeMode) {
            "DARK" -> setTheme(R.style.Theme_HackerNews_Dark)
            else -> setTheme(R.style.Theme_HackerNews_Light)
        }
        super.onCreate(savedInstanceState)
        try {
            prefs = Preferences(this)
            newsAggregator = NewsModule.createAggregator(
                sources = NewsModule.defaultSources(prefs.rssFeeds)
            )
            cache = TopicCache(this, prefs)
            filterStorage = FilterStorage(this)
            filterList = filterStorage.load()
            setContentView(buildLayout())
            loadStories()
        } catch (e: Exception) {
            main.post {
                try {
                    statusView.text = "Error loading stories: ${e.message ?: unknownError}"
                } finally {
                    isLoading = false
                }
            }
        }
        showPreviousCrashIfAny()
    }

    private fun showPreviousCrashIfAny() {
        val crash = App.lastCrashOnPreviousRun
        if (crash.isNullOrBlank()) return
        AlertDialog.Builder(this)
            .setTitle("Previous crash detected")
            .setMessage("The app crashed last time it started:\n$crash")
            .setPositiveButton("OK") { _, _ -> }
            .setCancelable(false)
            .show()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }

        // App bar
        val appBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 8)
        }
        val title = TextView(this).apply {
            text = "HeadlineFlow"
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }
        val filterBtn = Button(this).apply {
            text = "Filters"
            setOnClickListener { showFilterEditor() }
        }
        val settingsBtn = Button(this).apply {
            text = "Settings"
            setOnClickListener { showSettings() }
        }
        appBar.addView(title)
        appBar.addView(filterBtn)
        appBar.addView(settingsBtn)
        root.addView(appBar)

        // Search row
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 8, 16, 8)
        }
        queryInput = EditText(this).apply {
            hint = "Search stories…"
            setText(prefs.query)
            textSize = prefs.fontSize.toFloat()
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }
        val go = Button(this).apply {
            text = "Go"
            setOnClickListener { loadStories() }
        }
        searchRow.addView(queryInput)
        searchRow.addView(go)
        root.addView(searchRow)

        // Filter status bar
        filterStatusView = TextView(this).apply {
            textSize = 12f
            setPadding(12, 8, 12, 8)
            setTextColor(themeColor(R.attr.statusTextColor, 0xFF666666.toInt()))
        }
        root.addView(filterStatusView)

        // Status text
        statusView = TextView(this).apply {
            textSize = prefs.fontSize.toFloat()
            setPadding(12, 8, 12, 8)
        }
        root.addView(statusView)

        // Story list
        listView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
        storyAdapter = StoryAdapter(
            readTracker = cache,
            fontSize = prefs.fontSize,
            onReadChanged = { id, read ->
                cache.markRead(id, read)
                updateFilterStatus()
                refreshStories()
            },
            onStoryClick = { s ->
                s.httpUrl?.let { url ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW).apply { data = Uri.parse(url) })
                    } catch (_: ActivityNotFoundException) {
                        statusView.text = "No app available to open this link"
                    }
                }
            }
        )
        listView.adapter = storyAdapter
        root.addView(listView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f))

        // Page navigation
        pageBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 8, 16, 8)
            gravity = Gravity.CENTER
        }
        prevPageBtn = Button(this).apply {
            text = "Prev"
            setOnClickListener { if (currentPage > 0) loadPage(currentPage - 1) }
        }
        pageIndicator = TextView(this).apply {
            textSize = 14f
            setPadding(8, 0, 8, 0)
        }
        nextPageBtn = Button(this).apply {
            text = "Next"
            setOnClickListener { if (currentPage < totalPages - 1) loadPage(currentPage + 1) }
        }
        pageBar.addView(prevPageBtn)
        pageBar.addView(pageIndicator)
        pageBar.addView(nextPageBtn)
        root.addView(pageBar)

        updateFilterStatus()
        updatePageBar()
        return root
    }

    private fun showSettings() {
        val snapshot = SettingsDialog.SettingsSnapshot(
            prefs.minPoints,
            prefs.pageSize,
            prefs.cacheDurationMinutes,
            prefs.cacheMaxSize,
            prefs.themeMode,
            prefs.fontSize,
            prefs.rssFeeds
        )
        SettingsDialog(this, snapshot) { updated ->
            prefs.minPoints = updated.minPoints
            prefs.pageSize = updated.pageSize
            prefs.cacheDurationMinutes = updated.cacheDurationMinutes
            prefs.cacheMaxSize = updated.cacheMaxSize
            prefs.themeMode = updated.themeMode
            prefs.fontSize = updated.fontSize
            prefs.rssFeeds = updated.rssFeeds
            newsAggregator = NewsModule.createAggregator(
                sources = NewsModule.defaultSources(prefs.rssFeeds)
            )
            cache.evict()
            storyAdapter.fontSize = updated.fontSize
            queryInput.textSize = updated.fontSize.toFloat()
            statusView.textSize = updated.fontSize.toFloat()
            storyAdapter.notifyDataSetChanged()
            recreate()
            loadStories()
        }.show()
    }

    private fun showFilterEditor() {
        FilterEditorDialog(this, filterList) { updated ->
            filterList = updated
            filterStorage.save(updated)
            updateFilterStatus()
            loadStories()
        }.show()
    }

    private fun loadStories() {
        loadPage(0)
    }

    private fun loadPage(page: Int) {
        if (isLoading) return
        isLoading = true
        currentPage = page

        val query = PreferenceClamp.query(queryInput.text.toString())
        prefs.query = query
        statusView.text = "Loading page ${page + 1}…"

        executor.execute {
            try {
                val result = newsAggregator.fetch(
                    NewsRequest(query = query, page = page, pageSize = prefs.pageSize)
                )
                totalPages = result.totalPages
                currentStories = result.items
                cache.evict()
                main.post {
                    try {
                        publishStories(currentStories)
                        statusView.text = buildString {
                            append("${currentStories.size} stories · page ${page + 1} of $totalPages")
                            if (result.errors.isNotEmpty()) {
                                append(" · Errors: ")
                                append(result.errors.joinToString("; ") { "${it.sourceName}: ${it.message}" })
                            }
                        }
                        updatePageBar()
                        updateFilterStatus()
                    } finally {
                        isLoading = false
                    }
                }
            } catch (e: Exception) {
                main.post {
                    try {
                        statusView.text = "Error: ${e.message ?: unknownError}"
                    } finally {
                        isLoading = false
                    }
                }
            }
        }
    }

    private fun refreshStories() {
        main.post {
            try {
                publishStories(currentStories)
                updateFilterStatus()
            } catch (_: Exception) {
            }
        }
    }

    private fun updatePageBar() {
        prevPageBtn.isEnabled = currentPage > 0
        nextPageBtn.isEnabled = currentPage < totalPages - 1
        pageIndicator.text = "Page ${currentPage + 1} of $totalPages"
    }

    private fun publishStories(all: List<NewsItem>) {
        val now = System.currentTimeMillis()
        for (s in all) cache.recordSeen(s, now)

        val filtered = all
            .filter { cache.isRead(it) == false }
            .filter { it.meetsMinimumPoints(prefs.minPoints) }
            .filter { filterList.matches(it, cache) }
            .let {
                if (prefs.sortMode == "POINTS") {
                    it.sortedByDescending { item -> item.points ?: Int.MIN_VALUE }
                } else {
                    it
                }
            }

        main.post {
            try {
                storyAdapter.submitList(filtered)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateFilterStatus() {
        val seenCount = cache.entriesSize
        val readCount = cache.readCount
        val filterDesc = filterList.all.joinToString(", ") { f ->
            when (f) {
                is Filter.Condition -> "${f.field.name[0]}${f.operator.name[0]} '${f.value}'"
                is Filter.Group -> "Group(${f.logic.name[0]})"
            }
        }.takeIf { it.isNotEmpty() } ?: "none"
        main.post {
            filterStatusView.text = "Filters: $filterDesc · Cache: $seenCount seen, $readCount read"
        }
    }

}

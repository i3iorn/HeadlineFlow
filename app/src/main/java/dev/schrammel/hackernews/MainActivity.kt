package dev.schrammel.hackernews

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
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
import dev.schrammel.hackernews.filter.FilterList
import dev.schrammel.hackernews.prefs.PreferenceClamp
import dev.schrammel.hackernews.prefs.Preferences
import dev.schrammel.hackernews.ui.FilterEditorDialog
import dev.schrammel.hackernews.ui.SettingsDialog
import dev.schrammel.hackernews.ui.StoryAdapter
import dev.schrammel.hackernews.ui.Ui
import dev.schrammel.hackernews.ui.visibleStories
import dev.schrammel.hackernews.filter.FilterStorage
import java.util.concurrent.Executors

private const val MATCH_PARENT = -1
private const val WRAP_CONTENT = -2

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
    private lateinit var sortSpinner: Spinner
    private lateinit var emptyView: TextView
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
                val message = "Error loading stories: ${e.message ?: unknownError}"
                if (::statusView.isInitialized) {
                    statusView.text = message
                } else {
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
                isLoading = false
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
            setBackgroundColor(Ui.color(this@MainActivity, R.attr.appBackgroundColor, 0xFFF7F8FA.toInt()))
            setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
        }

        val appBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8))
        }
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }
        titleBlock.addView(Ui.text(this, "HeadlineFlow", size = 22f, bold = true))
        titleBlock.addView(Ui.text(this, "News from your sources", size = 12f, colorAttr = R.attr.storyMetaColor))
        appBar.addView(titleBlock)
        appBar.addView(Ui.button(this, "Filters") { showFilterEditor() }.apply {
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = Ui.dp(this@MainActivity, 8)
            }
        })
        appBar.addView(Ui.button(this, "Settings") { showSettings() }.apply {
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = Ui.dp(this@MainActivity, 8)
            }
        })
        root.addView(appBar)

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8))
        }
        queryInput = EditText(this).apply {
            hint = "Search stories…"
            contentDescription = "Search stories"
            setText(prefs.query)
            textSize = prefs.fontSize.toFloat()
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    loadStories()
                    true
                } else {
                    false
                }
            }
        }
        searchRow.addView(queryInput)
        searchRow.addView(Ui.button(this, "Search") { loadStories() }.apply {
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = Ui.dp(this@MainActivity, 8)
            }
        })
        root.addView(searchRow)

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4))
        }
        controlsRow.addView(Ui.text(this, "Sort", size = 14f, colorAttr = R.attr.storyMetaColor))
        sortSpinner = Spinner(this).apply {
            val adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_item,
                listOf("Newest", "Top points")
            )
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            setSelection(if (prefs.sortMode == "POINTS") 1 else 0)
            setMinimumHeight(Ui.dp(this@MainActivity, 48))
            contentDescription = "Sort stories"
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>, view: View?, position: Int, id: Long) {
                    val mode = if (position == 1) "POINTS" else "NEWEST"
                    if (prefs.sortMode != mode) {
                        prefs.sortMode = mode
                        refreshStories()
                    }
                }

                override fun onNothingSelected(parent: android.widget.AdapterView<*>) {}
            }
        }
        controlsRow.addView(sortSpinner)
        controlsRow.addView(Ui.button(this, "Refresh") { loadStories(refresh = true) }.apply {
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = Ui.dp(this@MainActivity, 8)
            }
        })
        root.addView(controlsRow)

        filterStatusView = Ui.text(this, "", size = 12f, colorAttr = R.attr.statusTextColor).apply {
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4))
        }
        root.addView(filterStatusView)

        statusView = Ui.text(this, "", size = prefs.fontSize.toFloat()).apply {
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8))
        }
        root.addView(statusView)

        val listContainer = FrameLayout(this)
        listView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            clipToPadding = false
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 8))
        }
        storyAdapter = StoryAdapter(
            readTracker = cache,
            fontSize = prefs.fontSize,
            onReadChanged = { id, read ->
                cache.markRead(id, read)
                storyAdapter.notifyDataSetChanged()
                updateFilterStatus()
                refreshStories()
            },
            onStoryClick = { story ->
                story.httpUrl?.let { url ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW).apply { data = Uri.parse(url) })
                    } catch (_: ActivityNotFoundException) {
                        statusView.text = "No app available to open this link"
                    }
                }
            }
        )
        listView.adapter = storyAdapter
        listContainer.addView(listView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        emptyView = Ui.text(this, "No stories found\nTry a different search or filter.", colorAttr = R.attr.storyMetaColor).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(Ui.dp(this@MainActivity, 32), Ui.dp(this@MainActivity, 32), Ui.dp(this@MainActivity, 32), Ui.dp(this@MainActivity, 32))
        }
        listContainer.addView(emptyView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(listContainer, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        pageBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 8))
        }
        prevPageBtn = Ui.button(this, "Previous") { if (currentPage > 0) loadPage(currentPage - 1) }
        pageIndicator = Ui.text(this, "", size = 14f, colorAttr = R.attr.storyMetaColor).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@MainActivity, 8), 0, Ui.dp(this@MainActivity, 8), 0)
        }
        nextPageBtn = Ui.button(this, "Next") { if (currentPage < totalPages - 1) loadPage(currentPage + 1) }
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

    private fun loadStories(refresh: Boolean = false) {
        if (isLoading) return
        if (refresh) newsAggregator.clearCache()
        loadPage(0)
    }

    private fun loadPage(page: Int) {
        if (isLoading) return
        isLoading = true
        currentPage = page

        val query = PreferenceClamp.query(queryInput.text.toString())
        prefs.query = query
        statusView.text = "Loading stories…"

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
                            append("${currentStories.size} stories loaded")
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
            renderStories(currentStories)
        }
    }

    private fun updatePageBar() {
        prevPageBtn.isEnabled = currentPage > 0
        nextPageBtn.isEnabled = currentPage < totalPages - 1
        pageIndicator.text = "Page ${currentPage + 1} of $totalPages"
        pageBar.visibility = if (totalPages <= 1) View.GONE else View.VISIBLE
    }

    private fun publishStories(all: List<NewsItem>) {
        cache.recordSeen(all)
        renderStories(all)
    }

    private fun renderStories(all: List<NewsItem>) {
        val filtered = visibleStories(
            stories = all,
            minPoints = prefs.minPoints,
            sortMode = prefs.sortMode,
            filters = filterList,
            readTracker = cache
        )

        storyAdapter.submitList(filtered)
        val isEmpty = filtered.isEmpty()
        emptyView.visibility = if (isEmpty) View.VISIBLE else View.GONE
        listView.visibility = if (isEmpty) View.GONE else View.VISIBLE
        updateFilterStatus(filtered.size)
    }

    private fun updateFilterStatus(visibleCount: Int = storyAdapter.itemCount) {
        val filterCount = filterList.size
        val readCount = cache.readCount
        main.post {
            filterStatusView.text = buildString {
                append(
                    if (filterCount == 0) "No filters" else
                        "$filterCount active filter${if (filterCount == 1) "" else "s"}"
                )
                append(" · $visibleCount shown")
                if (readCount > 0) append(" · $readCount read")
            }
        }
    }

}

package dev.schrammel.hackernews.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.schrammel.hackernews.R
import dev.schrammel.hackernews.plugin.rss.DiscoveredFeed
import dev.schrammel.hackernews.plugin.rss.FeedDiscoveryClient
import java.util.concurrent.Executors

private const val MATCH_PARENT = -1

class FeedDiscoveryDialog(
    context: Context,
    private val client: FeedDiscoveryClient = FeedDiscoveryClient(),
    private val onFeedSelected: (String) -> Unit
) : Dialog(context) {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var statusView: TextView
    private lateinit var resultsContainer: LinearLayout
    private lateinit var resultsScroll: ScrollView
    private lateinit var searchButton: Button

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle("Discover RSS feeds")
        setCanceledOnTouchOutside(true)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 24), Ui.dp(context, 16), Ui.dp(context, 24), Ui.dp(context, 24))
        }
        val websiteInput = EditText(context).apply {
            hint = "Website URL (e.g. https://example.com)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            contentDescription = "Website URL"
        }
        container.addView(websiteInput)
        statusView = Ui.text(context, "Enter a website to discover its feeds.", size = 14f, colorAttr = R.attr.storyMetaColor).apply {
            setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 12))
        }
        container.addView(statusView)
        searchButton = Ui.button(context, "Search") { search(websiteInput.text.toString()) }
        container.addView(searchButton)
        resultsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        resultsScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                MATCH_PARENT,
                Ui.dp(context, 360)
            )
            visibility = View.GONE
            addView(resultsContainer)
        }
        container.addView(resultsScroll)
        container.addView(attributionView())
        container.addView(Ui.button(context, "Close") { dismiss() })
        setContentView(container)
    }

    private fun search(websiteUrl: String) {
        if (websiteUrl.isBlank()) {
            statusView.text = "Enter a website URL."
            return
        }
        searchButton.isEnabled = false
        resultsContainer.removeAllViews()
        resultsScroll.visibility = View.GONE
        statusView.text = "Searching…"
        executor.execute {
            try {
                val feeds = client.search(websiteUrl)
                main.post {
                    if (isShowing) showResults(feeds)
                }
            } catch (e: Exception) {
                main.post {
                    if (isShowing) {
                        statusView.text = "Discovery failed: ${e.message ?: "unknown error"}"
                        searchButton.isEnabled = true
                    }
                }
            }
        }
    }

    private fun showResults(feeds: List<DiscoveredFeed>) {
        resultsContainer.removeAllViews()
        statusView.text = if (feeds.isEmpty()) {
            "No feeds found."
        } else {
            "${feeds.size} feeds found. Tap one to add it."
        }
        resultsScroll.visibility = if (feeds.isEmpty()) View.GONE else View.VISIBLE
        for (feed in feeds) {
            resultsContainer.addView(Ui.button(context, "${feed.title}\n${feed.url}") {
                onFeedSelected(feed.url)
                dismiss()
            }.apply {
                gravity = Gravity.START
                setPadding(Ui.dp(context, 12), Ui.dp(context, 8), Ui.dp(context, 12), Ui.dp(context, 8))
            })
        }
        searchButton.isEnabled = true
    }

    private fun attributionView(): TextView = Ui.text(
        context,
        "powered by Feedsearch",
        size = 12f,
        colorAttr = R.attr.accentColor
    ).apply {
        setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 12))
        isClickable = true
        contentDescription = "Feedsearch attribution"
        setOnClickListener {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://feedsearch.dev"))
                )
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    override fun dismiss() {
        executor.shutdownNow()
        main.removeCallbacksAndMessages(null)
        super.dismiss()
    }
}

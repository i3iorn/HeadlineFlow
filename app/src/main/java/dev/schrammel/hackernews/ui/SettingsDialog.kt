package dev.schrammel.hackernews.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import dev.schrammel.hackernews.App
import dev.schrammel.hackernews.prefs.PreferenceClamp

class SettingsDialog(
    context: Context,
    private val current: SettingsSnapshot,
    private val onSave: (SettingsSnapshot) -> Unit
) : Dialog(context) {

    data class SettingsSnapshot(
        val minPoints: Int,
        val pageSize: Int,
        val cacheDurationMinutes: Int,
        val cacheMaxSize: Int,
        val themeMode: String,
        val fontSize: Int,
        val rssFeeds: String = ""
    )

    private var isShowing = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setCanceledOnTouchOutside(true)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
            fitsSystemWindows = true
        }
        val minPointsField = editField("Minimum points", current.minPoints)
        val pageSizeField = editField("Page size", current.pageSize)
        val cacheDurationField = editField("Cache duration (min)", current.cacheDurationMinutes)
        val cacheSizeField = editField("Cache max size", current.cacheMaxSize)
        val rssFeedsField = EditText(context).apply {
            setText(current.rssFeeds)
            hint = "RSS feed URLs (one per line)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        container.addView(label("Minimum points"))
        container.addView(minPointsField)
        container.addView(label("Page size"))
        container.addView(pageSizeField)
        container.addView(label("Cache duration (min)"))
        container.addView(cacheDurationField)
        container.addView(label("Cache max size"))
        container.addView(cacheSizeField)
        container.addView(label("RSS feeds"))
        container.addView(rssFeedsField)
        container.addView(Button(context).apply {
            text = "Discover RSS feeds"
            setOnClickListener {
                FeedDiscoveryDialog(context) { feedUrl ->
                    val existingFeeds = rssFeedsField.text.toString().lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (feedUrl !in existingFeeds) {
                        rssFeedsField.setText((existingFeeds + feedUrl).joinToString("\n"))
                    }
                }.show()
            }
        })

        // Theme toggle
        container.addView(label("Theme"))
        val themeBtn = Button(context).apply {
            text = current.themeMode
            setOnClickListener {
                val next = if (current.themeMode == "LIGHT") "DARK" else "LIGHT"
                text = next
            }
        }
        container.addView(themeBtn)

        // Font size slider
        val fontSizeLabel = label("Font size (sp): ${current.fontSize}")
        container.addView(fontSizeLabel)
        val fontSizeBar = SeekBar(context).apply {
            max = PreferenceClamp.fontSize(40) - PreferenceClamp.fontSize(10)
            progress = current.fontSize - 10
        }
        fontSizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                val size = progress + 10
                fontSizeLabel.text = "Font size (sp): $size"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        container.addView(fontSizeBar)

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(context).apply { text = "Cancel"; setOnClickListener { dismiss() } })
        row.addView(Button(context).apply { text = "OK"; setOnClickListener { save(minPointsField, pageSizeField, cacheDurationField, cacheSizeField, rssFeedsField, themeBtn, fontSizeBar) } })
        container.addView(row)

        // View Crash Log button
        val crashLogBtn = Button(context).apply {
            text = "View Crash Log"
            setOnClickListener { showCrashLog() }
        }
        container.addView(crashLogBtn)

        setContentView(container)
    }

    private fun label(text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 14f
    }

    private fun editField(label: String, value: Int): EditText = EditText(context).apply {
        setText(value.toString())
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        this.hint = label
    }

    private fun save(
        minPointsField: EditText,
        pageSizeField: EditText,
        cacheDurationField: EditText,
        cacheSizeField: EditText,
        rssFeedsField: EditText,
        themeBtn: Button,
        fontSizeBar: SeekBar
    ) {
        val minPoints = PreferenceClamp.minPoints(
            minPointsField.text.toString().toIntOrNull() ?: current.minPoints
        )
        val pageSize = PreferenceClamp.pageSize(
            pageSizeField.text.toString().toIntOrNull() ?: current.pageSize
        )
        val cacheDurationMinutes = PreferenceClamp.cacheDurationMinutes(
            cacheDurationField.text.toString().toIntOrNull() ?: current.cacheDurationMinutes
        )
        val cacheMaxSize = PreferenceClamp.cacheMaxSize(
            cacheSizeField.text.toString().toIntOrNull() ?: current.cacheMaxSize
        )
        val themeMode = themeBtn.text.toString()
        val fontSize = fontSizeBar.progress + 10
        onSave(
            SettingsSnapshot(
                minPoints,
                pageSize,
                cacheDurationMinutes,
                cacheMaxSize,
                themeMode,
                fontSize,
                rssFeedsField.text.toString()
            )
        )
        dismiss()
    }

    private fun showCrashLog() {
        val log = App.readCrashLog(context)
        val scrollView = ScrollView(context)
        val textView = TextView(context).apply {
            text = log ?: "No crash log found."
            textSize = 13f
            setPadding(16, 16, 16, 16)
        }
        scrollView.addView(textView)
        AlertDialog.Builder(context)
            .setTitle("Crash Log")
            .setView(scrollView)
            .setPositiveButton("OK") { _, _ -> }
            .setCancelable(true)
            .show()
    }
}

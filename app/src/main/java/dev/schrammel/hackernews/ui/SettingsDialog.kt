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
import dev.schrammel.hackernews.R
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

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setCanceledOnTouchOutside(true)
        setTitle("Settings")
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 24), Ui.dp(context, 16), Ui.dp(context, 24), Ui.dp(context, 24))
        }

        container.addView(Ui.sectionLabel(context, "Reading"))
        val minPointsField = editField("0–1000", current.minPoints)
        val pageSizeField = editField("10–50 stories", current.pageSize)
        container.addView(label("Minimum points"))
        container.addView(minPointsField)
        container.addView(label("Stories per page"))
        container.addView(pageSizeField)

        container.addView(Ui.sectionLabel(context, "Cache"))
        val cacheDurationField = editField("Minutes", current.cacheDurationMinutes)
        val cacheSizeField = editField("Items", current.cacheMaxSize)
        container.addView(label("Cache duration"))
        container.addView(cacheDurationField)
        container.addView(label("Maximum cached items"))
        container.addView(cacheSizeField)

        container.addView(Ui.sectionLabel(context, "Sources"))
        container.addView(label("RSS feeds"))
        val rssFeedsField = EditText(context).apply {
            setText(current.rssFeeds)
            hint = "https://example.com/feed.xml"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        container.addView(rssFeedsField)
        container.addView(Ui.button(context, "Discover RSS feeds") {
            FeedDiscoveryDialog(context) { feedUrl ->
                val existingFeeds = rssFeedsField.text.toString().lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (feedUrl !in existingFeeds) {
                    rssFeedsField.setText((existingFeeds + feedUrl).joinToString("\n"))
                }
            }.show()
        })

        container.addView(Ui.sectionLabel(context, "Appearance"))
        var selectedTheme = PreferenceClamp.themeMode(current.themeMode)
        val themeBtn = Ui.button(context, selectedTheme) {}
        themeBtn.setOnClickListener {
            selectedTheme = PreferenceClamp.toggleThemeMode(selectedTheme)
            themeBtn.text = selectedTheme
        }
        container.addView(label("Theme"))
        container.addView(themeBtn)

        val fontSizeLabel = label("Font size (sp): ${current.fontSize}")
        container.addView(fontSizeLabel)
        val fontSizeBar = SeekBar(context).apply {
            max = PreferenceClamp.fontSize(40) - PreferenceClamp.fontSize(10)
            progress = current.fontSize - 10
            contentDescription = "Font size"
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

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(context, 12), 0, 0)
        }
        row.addView(Ui.button(context, "Cancel") { dismiss() }.themedButtonLayout())
        row.addView(Ui.button(context, "Save") {
            save(minPointsField, pageSizeField, cacheDurationField, cacheSizeField, rssFeedsField, themeBtn, fontSizeBar)
        }.themedButtonLayout())
        container.addView(row)

        container.addView(Ui.sectionLabel(context, "Diagnostics"))
        container.addView(Ui.button(context, "View crash log") { showCrashLog() })

        val scroll = ScrollView(context).apply {
            setFillViewport(true)
            addView(container)
        }
        setContentView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.82).toInt()
            )
        )
    }

    private fun Button.themedButtonLayout(): Button = apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun label(text: String): TextView = Ui.text(context, text, size = 14f, colorAttr = R.attr.storyMetaColor).apply {
        setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 4))
    }

    private fun editField(hint: String, value: Int): EditText = EditText(context).apply {
        setText(value.toString())
        inputType = android.text.InputType.TYPE_CLASS_NUMBER
        this.hint = hint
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
        val textView = Ui.text(context, log ?: "No crash log found.", size = 13f).apply {
            setPadding(Ui.dp(context, 16), Ui.dp(context, 16), Ui.dp(context, 16), Ui.dp(context, 16))
        }
        scrollView.addView(textView)
        AlertDialog.Builder(context)
            .setTitle("Crash log")
            .setView(scrollView)
            .setPositiveButton("Close") { _, _ -> }
            .setCancelable(true)
            .show()
    }
}

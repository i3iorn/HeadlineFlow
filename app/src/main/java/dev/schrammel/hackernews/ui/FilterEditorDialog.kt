package dev.schrammel.hackernews.ui

import android.app.Dialog
import android.content.Context
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import dev.schrammel.hackernews.filter.Filter
import dev.schrammel.hackernews.filter.FilterList
import dev.schrammel.hackernews.filter.Logic

class FilterEditorDialog(
    context: Context,
    private val initial: FilterList,
    private val onSave: (FilterList) -> Unit
) : Dialog(context) {

    private val filters = initial.all.toMutableList()
    private var logic = initial.logic

    init {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 24), Ui.dp(context, 16), Ui.dp(context, 24), Ui.dp(context, 24))
        }

        container.addView(Ui.sectionLabel(context, "Filter logic"))
        val logicSpinner = Spinner(context).apply {
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, Logic.values().map { it.name })
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            setSelection(Logic.values().indexOf(logic))
            setMinimumHeight(Ui.dp(context, 48))
            contentDescription = "Filter logic"
        }
        logicSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>, view: android.view.View?, position: Int, id: Long) {
                logic = Logic.values()[position]
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>) {}
        }
        container.addView(logicSpinner)

        val listContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        container.addView(listContainer)

        fun refresh() {
            listContainer.removeAllViews()
            if (filters.isEmpty()) {
                listContainer.addView(Ui.text(context, "No conditions yet. Add one to filter stories.", colorAttr = dev.schrammel.hackernews.R.attr.storyMetaColor).apply {
                    setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 12))
                })
            }
            for (index in filters.indices) {
                listContainer.addView(buildFilterRow(index, context, ::refresh))
            }
        }

        refresh()
        container.addView(Ui.button(context, "+ Add condition") {
            ConditionEditorDialog(context, null) { updated ->
                filters.add(updated)
                refresh()
            }.show()
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(context, 12), 0, 0)
        }
        row.addView(Ui.button(context, "Cancel") { dismiss() }.weightedButton())
        row.addView(Ui.button(context, "Save") {
            onSave(FilterList(logic, filters))
            dismiss()
        }.weightedButton(marginStart = Ui.dp(context, 8)))
        container.addView(row)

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
        setTitle("Manage filters")
    }

    private fun buildFilterRow(index: Int, ctx: Context, refreshFn: () -> Unit): LinearLayout {
        val filter = filters[index]
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8))
            background = Ui.cardBackground(ctx)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, Ui.dp(ctx, 4), 0, Ui.dp(ctx, 4))
            }
        }
        val summary = Ui.text(
            ctx,
            when (filter) {
                is Filter.Condition -> "${filter.field.name} ${filter.operator.name} '${filter.value}'"
                is Filter.Group -> "Group(${filter.logic.name}) [${filter.children.size}]"
            },
            size = 14f
        )
        card.addView(summary)

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
        }
        val moveUp = styledButton(ctx, "↑", "Move filter up") {
            if (index > 0) {
                val item = filters.removeAt(index)
                filters.add(index - 1, item)
                refreshFn()
            }
        }.apply { isEnabled = index > 0 }
        val moveDown = styledButton(ctx, "↓", "Move filter down") {
            if (index < filters.size - 1) {
                val item = filters.removeAt(index)
                filters.add(index + 1, item)
                refreshFn()
            }
        }.apply { isEnabled = index < filters.size - 1 }
        actions.addView(moveUp.weightedButton())
        actions.addView(moveDown.weightedButton())
        if (filter is Filter.Condition) {
            actions.addView(styledButton(ctx, "Edit", "Edit condition") {
                ConditionEditorDialog(ctx, filter) { updated ->
                    filters[index] = updated
                    refreshFn()
                }.show()
            }.weightedButton())
        }
        actions.addView(styledButton(ctx, "Delete", "Delete filter") {
            filters.removeAt(index)
            refreshFn()
        }.weightedButton())
        card.addView(actions)
        return card
    }

    private fun styledButton(
        context: Context,
        text: String,
        contentDescription: String,
        onClick: () -> Unit
    ) = Ui.button(context, text, onClick).apply {
        this.contentDescription = contentDescription
        textSize = 12f
        setPadding(Ui.dp(context, 8), Ui.dp(context, 6), Ui.dp(context, 8), Ui.dp(context, 6))
    }

    private fun android.widget.Button.weightedButton(marginStart: Int = 0) = apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            this.marginStart = marginStart
        }
    }
}

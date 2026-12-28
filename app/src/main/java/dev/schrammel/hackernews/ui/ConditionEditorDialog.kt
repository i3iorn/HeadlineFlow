package dev.schrammel.hackernews.ui

import android.app.Dialog
import android.content.Context
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import dev.schrammel.hackernews.R
import dev.schrammel.hackernews.filter.Field
import dev.schrammel.hackernews.filter.Filter
import dev.schrammel.hackernews.filter.isValidRegex
import dev.schrammel.hackernews.filter.Operator

class ConditionEditorDialog(
    context: Context,
    private val initial: Filter.Condition?,
    private val onSave: (Filter.Condition) -> Unit
) : Dialog(context) {

    private val fieldSpinner: Spinner
    private val operatorSpinner: Spinner
    private val valueField: EditText

    init {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 24), Ui.dp(context, 16), Ui.dp(context, 24), Ui.dp(context, 24))
        }

        container.addView(label(context, "Field"))
        fieldSpinner = spinner(context, Field.values().map { it.name }, initial?.field?.name ?: Field.TITLE.name, "Filter field")
        container.addView(fieldSpinner)

        container.addView(label(context, "Operator"))
        operatorSpinner = spinner(context, Operator.values().map { it.name }, initial?.operator?.name ?: Operator.CONTAINS.name, "Filter operator")
        container.addView(operatorSpinner)

        container.addView(label(context, "Value"))
        valueField = EditText(context).apply {
            setText(initial?.value ?: "")
            hint = "Enter a value"
            contentDescription = "Filter value"
        }
        container.addView(valueField)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(context, 12), 0, 0)
        }
        row.addView(Ui.button(context, "Cancel") { dismiss() }.weightedButton())
        row.addView(Ui.button(context, "Save") {
            val operator = Operator.valueOf(operatorSpinner.selectedItem.toString())
            val value = valueField.text.toString()
            if (operator == Operator.URL_REGEX && !isValidRegex(value)) {
                valueField.error = "Invalid regular expression"
            } else {
                valueField.error = null
                onSave(Filter.Condition(
                    field = Field.valueOf(fieldSpinner.selectedItem.toString()),
                    operator = operator,
                    value = value
                ))
                dismiss()
            }
        }.weightedButton(marginStart = Ui.dp(context, 8)))
        container.addView(row)

        setContentView(container)
        setTitle(if (initial == null) "Add filter condition" else "Edit filter condition")
    }

    private fun label(context: Context, text: String): TextView =
        Ui.text(context, text, size = 14f, colorAttr = R.attr.storyMetaColor).apply {
            setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 4))
        }

    private fun spinner(
        context: Context,
        items: List<String>,
        selected: String,
        description: String
    ): Spinner = Spinner(context).apply {
        val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, items)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        this.adapter = adapter
        setSelection(items.indexOf(selected).coerceAtLeast(0))
        setMinimumHeight(Ui.dp(context, 48))
        contentDescription = description
    }

    private fun Button.weightedButton(marginStart: Int = 0) = apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            this.marginStart = marginStart
        }
    }
}

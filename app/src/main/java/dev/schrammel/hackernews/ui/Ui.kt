package dev.schrammel.hackernews.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.TextView
import dev.schrammel.hackernews.R

object Ui {
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun color(context: Context, attr: Int, default: Int): Int {
        val attributes = context.theme.obtainStyledAttributes(intArrayOf(attr))
        val color = attributes.getColor(0, default)
        attributes.recycle()
        return color
    }

    fun text(
        context: Context,
        value: String,
        size: Float = 16f,
        colorAttr: Int = R.attr.primaryTextColor,
        bold: Boolean = false
    ): TextView = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color(context, colorAttr, 0xFF17202A.toInt()))
        setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun button(context: Context, value: String, onClick: () -> Unit): Button = Button(context).apply {
        text = value
        setOnClickListener { onClick() }
        minHeight = dp(context, 48)
        setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8))
        textSize = 14f
        setTextColor(color(context, R.attr.buttonTextColor, 0xFF17202A.toInt()))
        setAllCaps(false)
    }

    fun sectionLabel(context: Context, value: String): TextView = text(
        context = context,
        value = value,
        size = 14f,
        colorAttr = R.attr.storyMetaColor
    ).apply {
        setPadding(0, dp(context, 12), 0, dp(context, 4))
    }

    fun cardBackground(context: Context, pressed: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, 16).toFloat()
            setColor(
                color(
                    context,
                    if (pressed) R.attr.storyCardPressedColor else R.attr.storyCardColor,
                    if (pressed) 0xFFFFE0B2.toInt() else 0xFFFFFFFF.toInt()
                )
            )
            setStroke(dp(context, 1), color(context, R.attr.storyCardStrokeColor, 0xFFE0E4EA.toInt()))
        }
}

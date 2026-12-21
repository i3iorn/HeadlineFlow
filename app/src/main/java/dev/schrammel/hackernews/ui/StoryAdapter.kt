package dev.schrammel.hackernews.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.schrammel.hackernews.R
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.cache.TopicCache
import dev.schrammel.hackernews.filter.ReadTracker

private const val MATCH_PARENT = -1
private const val WRAP_CONTENT = -2

private fun Context.themeColor(attr: Int, default: Int): Int {
    val ta = theme.obtainStyledAttributes(intArrayOf(attr))
    val color = ta.getColor(0, default)
    ta.recycle()
    return color
}

internal fun storyMetadata(item: NewsItem): String = listOfNotNull(
    item.points?.let { "$it pts" },
    item.author?.takeIf { it.isNotBlank() },
    item.comments?.takeIf { it > 0 }?.let { "$it comments" },
    item.sourceName.takeIf { it.isNotBlank() }
).joinToString(" · ")

class StoryAdapter(
    private val readTracker: ReadTracker? = null,
    var fontSize: Int = 16,
    private val onReadChanged: ((String, Boolean) -> Unit)? = null,
    private val onStoryClick: ((NewsItem) -> Unit)? = null
) : ListAdapter<NewsItem, StoryAdapter.VH>(storyDiff) {

    companion object {
        private val storyDiff = object : DiffUtil.ItemCallback<NewsItem>() {
            override fun areItemsTheSame(oldItem: NewsItem, newItem: NewsItem): Boolean =
                oldItem.key == newItem.key

            override fun areContentsTheSame(oldItem: NewsItem, newItem: NewsItem): Boolean =
                oldItem == newItem
        }
    }

    class VH(val container: LinearLayout, val title: TextView, val meta: TextView, val readBadge: TextView) :
        RecyclerView.ViewHolder(container)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            setPadding(20, 16, 20, 16)
            isClickable = true
            setBackgroundResource(R.drawable.story_item_background)
        }
        val title = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }
        val meta = TextView(ctx).apply {
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }
        val readBadge = TextView(ctx).apply {
            text = "READ"
            textSize = 10f
            setPadding(6, 2, 6, 2)
            setBackgroundResource(R.drawable.read_badge_background)
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        }
        container.addView(title)
        container.addView(readBadge)
        container.addView(meta)
        return VH(container, title, meta, readBadge)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = getItem(position)
        val ctx = holder.itemView.context
        val isRead = readTracker?.isRead(s) == true

        holder.title.text = s.title
        holder.title.textSize = fontSize.toFloat()
        holder.title.setTextColor(ctx.themeColor(R.attr.storyTitleColor, -0x1000000))

        holder.meta.text = storyMetadata(s)
        holder.meta.textSize = (fontSize - 4).coerceAtLeast(8).toFloat()
        holder.meta.setTextColor(ctx.themeColor(R.attr.storyMetaColor, -0x99999A))

        holder.readBadge.visibility = if (isRead) android.view.View.VISIBLE else android.view.View.GONE
        holder.readBadge.setBackgroundColor(ctx.themeColor(R.attr.readBadgeBgColor, 0xFFE0E0E0.toInt()))
        holder.readBadge.setTextColor(ctx.themeColor(R.attr.readBadgeTextColor, 0xFF333333.toInt()))

        holder.itemView.setOnClickListener {
            onStoryClick?.invoke(s)
        }
        holder.readBadge.setOnClickListener {
            val next = readTracker?.toggleRead(s) ?: false
            onReadChanged?.invoke(s.key, next)
        }
        holder.readBadge.isClickable = true
    }
}

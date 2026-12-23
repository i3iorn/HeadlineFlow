package dev.schrammel.hackernews.ui

import android.content.Context
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.schrammel.hackernews.R
import dev.schrammel.hackernews.news.NewsItem
import dev.schrammel.hackernews.cache.TopicCache
import dev.schrammel.hackernews.filter.ReadTracker

private const val MATCH_PARENT = -1
private const val WRAP_CONTENT = -2

internal fun storyMetadata(item: NewsItem): String = listOfNotNull(
    item.points?.let { "$it pts" },
    item.author?.takeIf { it.isNotBlank() },
    item.comments?.takeIf { it > 0 }?.let { "$it comments" },
    item.sourceName.takeIf { it.isNotBlank() }
).joinToString(" · ")

internal fun storyReadLabel(isRead: Boolean): String = if (isRead) "Mark unread" else "Mark read"

internal fun shouldShowReadToggle(hasReadTracker: Boolean, hasReadCallback: Boolean): Boolean =
    hasReadTracker && hasReadCallback

private fun cardBackground(context: Context): StateListDrawable {
    val default = Ui.cardBackground(context)
    val pressed = Ui.cardBackground(context, pressed = true)
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), pressed)
        addState(intArrayOf(), default)
    }
}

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

    class VH(
        val container: LinearLayout,
        val title: TextView,
        val meta: TextView,
        val readBadge: Button
    ) : RecyclerView.ViewHolder(container)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(Ui.dp(ctx, 12), Ui.dp(ctx, 6), Ui.dp(ctx, 12), Ui.dp(ctx, 6))
            }
            setPadding(Ui.dp(ctx, 18), Ui.dp(ctx, 16), Ui.dp(ctx, 18), Ui.dp(ctx, 12))
            isClickable = true
            isFocusable = true
            background = cardBackground(ctx)
        }
        val title = Ui.text(ctx, "").apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            setPadding(0, 0, 0, Ui.dp(ctx, 8))
            setLineSpacing(0f, 1.08f)
        }
        val meta = Ui.text(ctx, "").apply {
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }
        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            setPadding(0, Ui.dp(ctx, 8), 0, 0)
        }
        val readBadge = Ui.button(ctx, "") {}.apply {
            minHeight = Ui.dp(ctx, 48)
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 6), Ui.dp(ctx, 14), Ui.dp(ctx, 6))
            textSize = 12f
            setAllCaps(false)
            background = Ui.cardBackground(ctx)
        }
        actions.addView(readBadge)
        container.addView(title)
        container.addView(meta)
        container.addView(actions)
        return VH(container, title, meta, readBadge)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val story = getItem(position)
        val ctx = holder.itemView.context
        val isRead = readTracker?.isRead(story) == true
        val metadata = storyMetadata(story)

        holder.title.text = story.title.ifBlank { "Untitled" }
        holder.title.textSize = fontSize.toFloat()
        holder.title.setTextColor(Ui.color(ctx, R.attr.storyTitleColor, 0xFF17202A.toInt()))
        holder.title.alpha = if (isRead) 0.65f else 1f

        holder.meta.text = metadata
        holder.meta.visibility = if (metadata.isEmpty()) View.GONE else View.VISIBLE
        holder.meta.textSize = (fontSize - 4).coerceAtLeast(8).toFloat()
        holder.meta.setTextColor(Ui.color(ctx, R.attr.storyMetaColor, 0xFF52606D.toInt()))

        val showReadToggle = shouldShowReadToggle(readTracker != null, onReadChanged != null)
        holder.readBadge.visibility = if (showReadToggle) View.VISIBLE else View.GONE
        holder.readBadge.text = storyReadLabel(isRead)
        holder.readBadge.contentDescription = "${storyReadLabel(isRead)}: ${story.title}"
        holder.readBadge.setTextColor(Ui.color(ctx, R.attr.readBadgeTextColor, 0xFF17202A.toInt()))

        holder.itemView.setOnClickListener { onStoryClick?.invoke(story) }
        if (showReadToggle) {
            holder.readBadge.setOnClickListener {
                val tracker = readTracker
                val callback = onReadChanged
                if (tracker != null && callback != null) {
                    val next = tracker.toggleRead(story)
                    callback(story.key, next)
                }
            }
        } else {
            holder.readBadge.setOnClickListener(null)
        }
    }
}

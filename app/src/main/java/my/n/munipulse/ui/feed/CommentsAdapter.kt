package my.n.munipulse.ui.feed

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import my.n.munipulse.R
import my.n.munipulse.data.model.CommentItem

class CommentsAdapter(
    private val onLikeClick: (CommentItem) -> Unit,
    private val onReplyClick: (CommentItem) -> Unit,
    private val onDeleteClick: (CommentItem) -> Unit
) : ListAdapter<CommentItem, CommentsAdapter.CommentViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_comment, parent, false)
        return CommentViewHolder(view)
    }

    override fun onBindViewHolder(holder: CommentViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class CommentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvAvatar: TextView = itemView.findViewById(R.id.tv_comment_avatar)
        private val tvAuthor: TextView = itemView.findViewById(R.id.tv_comment_author)
        private val tvBadge: TextView = itemView.findViewById(R.id.tv_comment_badge)
        private val tvTime: TextView = itemView.findViewById(R.id.tv_comment_time)
        private val tvText: TextView = itemView.findViewById(R.id.tv_comment_text)
        private val tvReply: TextView = itemView.findViewById(R.id.tv_comment_reply)
        private val tvDelete: TextView = itemView.findViewById(R.id.tv_comment_delete)
        private val btnLike: View = itemView.findViewById(R.id.btn_comment_like)
        private val ivLike: ImageView = itemView.findViewById(R.id.iv_comment_like)
        private val tvLikeCount: TextView = itemView.findViewById(R.id.tv_comment_like_count)

        fun bind(item: CommentItem) {
            val ctx = itemView.context
            val density = ctx.resources.displayMetrics.density

            // Visually indent nested replies beneath their parent comment
            val startPad = ((if (item.isReply) 52 else 16) * density).toInt()
            val endPad = (16 * density).toInt()
            val vertPad = ((if (item.isReply) 6 else 10) * density).toInt()
            itemView.setPadding(startPad, vertPad, endPad, vertPad)

            val avatarSize = ((if (item.isReply) 28 else 36) * density).toInt()
            tvAvatar.layoutParams = tvAvatar.layoutParams.apply {
                width = avatarSize
                height = avatarSize
            }
            tvAvatar.textSize = if (item.isReply) 10f else 12f
            tvAvatar.text = item.authorInitials
            val avatarColor = if (item.isOfficial) R.color.mp_green else R.color.mp_blue
            tvAvatar.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, avatarColor))

            tvAuthor.text = item.authorName
            tvBadge.visibility = if (item.isOfficial) View.VISIBLE else View.GONE
            tvTime.text = item.timeLabel
            tvText.text = item.text

            tvLikeCount.text = if (item.likes > 0) item.likes.toString() else ""
            if (item.isLiked) {
                ivLike.setImageResource(R.drawable.ic_heart_filled)
                ivLike.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.mp_orange))
                tvLikeCount.setTextColor(ContextCompat.getColor(ctx, R.color.mp_orange))
            } else {
                ivLike.setImageResource(R.drawable.ic_heart_outline)
                ivLike.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.text_hint))
                tvLikeCount.setTextColor(ContextCompat.getColor(ctx, R.color.text_hint))
            }

            // Everyone can reply to any comment
            tvReply.setOnClickListener { onReplyClick(item) }

            // Delete visible ONLY to comment/reply owner or post owner
            if (item.canDelete) {
                tvDelete.visibility = View.VISIBLE
                tvDelete.setOnClickListener { onDeleteClick(item) }
            } else {
                tvDelete.visibility = View.GONE
                tvDelete.setOnClickListener(null)
            }

            btnLike.setOnClickListener { onLikeClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<CommentItem>() {
        override fun areItemsTheSame(oldItem: CommentItem, newItem: CommentItem): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: CommentItem, newItem: CommentItem): Boolean =
            oldItem == newItem
    }
}

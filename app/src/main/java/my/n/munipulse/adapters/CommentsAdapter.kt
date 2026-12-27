package my.n.munipulse.adapters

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
import my.n.munipulse.models.CommentItem

class CommentsAdapter(
    private val onLikeClick: (CommentItem) -> Unit,
    private val onReplyClick: (CommentItem) -> Unit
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
        private val btnLike: View = itemView.findViewById(R.id.btn_comment_like)
        private val ivLike: ImageView = itemView.findViewById(R.id.iv_comment_like)
        private val tvLikeCount: TextView = itemView.findViewById(R.id.tv_comment_like_count)

        fun bind(item: CommentItem) {
            val ctx = itemView.context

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

            btnLike.setOnClickListener { onLikeClick(item) }
            tvReply.setOnClickListener { onReplyClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<CommentItem>() {
        override fun areItemsTheSame(oldItem: CommentItem, newItem: CommentItem): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: CommentItem, newItem: CommentItem): Boolean =
            oldItem == newItem
    }
}

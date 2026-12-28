package my.n.munipulse.ui.profile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import my.n.munipulse.R
import my.n.munipulse.data.model.Post

class ProfilePostGridAdapter(
    private val onPostClick: (Post) -> Unit
) : ListAdapter<Post, ProfilePostGridAdapter.GridViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_post_thumbnail, parent, false)
        return GridViewHolder(view)
    }

    override fun onBindViewHolder(holder: GridViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class GridViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivThumb: ImageView = itemView.findViewById(R.id.iv_thumbnail)
        private val tvLabel: TextView = itemView.findViewById(R.id.tv_category_icon)

        fun bind(post: Post) {
            if (post.imageUrl.isNotBlank()) {
                Glide.with(itemView.context)
                    .load(post.imageUrl)
                    .centerCrop()
                    .into(ivThumb)
                tvLabel.text = post.status
                tvLabel.textSize = 11f
            } else {
                Glide.with(itemView.context).clear(ivThumb)
                ivThumb.setImageDrawable(null)
                ivThumb.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.mp_blue_light))
                tvLabel.text = post.title.ifBlank { post.category.ifBlank { "Report" } }
                tvLabel.maxLines = 2
                tvLabel.textSize = 11f
            }

            itemView.setOnClickListener { onPostClick(post) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<Post>() {
        override fun areItemsTheSame(oldItem: Post, newItem: Post): Boolean =
            oldItem.postId == newItem.postId

        override fun areContentsTheSame(oldItem: Post, newItem: Post): Boolean =
            oldItem == newItem
    }
}

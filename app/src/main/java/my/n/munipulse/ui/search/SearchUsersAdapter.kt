package my.n.munipulse.ui.search

import my.n.munipulse.data.model.User
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import my.n.munipulse.R

class SearchUsersAdapter(
    private val onUserClick: (PublicUserItem) -> Unit
) : ListAdapter<SearchUsersAdapter.PublicUserItem, SearchUsersAdapter.UserViewHolder>(DiffCallback()) {

    data class PublicUserItem(
        val uid: String,
        val displayName: String,
        val initials: String,
        val role: String,
        val location: String,
        val bio: String,
        val profession: String,
        val civicScore: Int
    ) {
        companion object {
            fun from(uid: String, user: User, fallbackName: String): PublicUserItem {
                val resolvedName = user.displayName().ifBlank { fallbackName }.trim()
                val parts = resolvedName.split(Regex("\\s+")).filter { it.isNotBlank() }
                val initials = when {
                    parts.isEmpty() -> "?"
                    parts.size == 1 -> parts[0].first().uppercaseChar().toString()
                    else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                }
                return PublicUserItem(
                    uid = uid,
                    displayName = resolvedName,
                    initials = initials,
                    role = user.role.replaceFirstChar { it.uppercase() }.ifBlank { "Citizen" },
                    location = user.location.trim(),
                    bio = user.bio.trim(),
                    profession = user.profession.trim(),
                    civicScore = user.civicScore
                )
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_user, parent, false)
        return UserViewHolder(view, onUserClick)
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class UserViewHolder(
        itemView: View,
        private val onUserClick: (PublicUserItem) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvAvatar: TextView = itemView.findViewById(R.id.tv_user_avatar)
        private val tvName: TextView = itemView.findViewById(R.id.tv_user_display_name)
        private val tvRole: TextView = itemView.findViewById(R.id.tv_user_role)
        private val tvMeta: TextView = itemView.findViewById(R.id.tv_user_meta)

        fun bind(item: PublicUserItem) {
            tvAvatar.text = item.initials
            tvName.text = item.displayName
            tvRole.text = item.role
            val detailParts = buildList {
                if (item.location.isNotEmpty()) add(item.location)
                if (item.profession.isNotEmpty()) add(item.profession)
                add("${item.civicScore} pts")
            }
            tvMeta.text = detailParts.joinToString(" · ")
            itemView.setOnClickListener { onUserClick(item) }
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<PublicUserItem>() {
        override fun areItemsTheSame(oldItem: PublicUserItem, newItem: PublicUserItem): Boolean =
            oldItem.uid == newItem.uid

        override fun areContentsTheSame(oldItem: PublicUserItem, newItem: PublicUserItem): Boolean =
            oldItem == newItem
    }
}

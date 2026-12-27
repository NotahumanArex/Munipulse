package my.n.munipulse.adapters

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import my.n.munipulse.R
import my.n.munipulse.fragments.CommentsBottomSheetDialogFragment
import my.n.munipulse.models.Post
import java.util.Date

class FeedAdapter : ListAdapter<Post, FeedAdapter.PostViewHolder>(PostDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PostViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_feed_post, parent, false)
        return PostViewHolder(view)
    }

    override fun onBindViewHolder(holder: PostViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class PostViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val db = FirebaseFirestore.getInstance()

        // Header
        private val tvAvatar: TextView = itemView.findViewById(R.id.tv_avatar)
        private val tvUserName: TextView = itemView.findViewById(R.id.tv_user_name)
        private val tvRoleBadge: TextView = itemView.findViewById(R.id.badge_role)
        private val tvMeta: TextView = itemView.findViewById(R.id.tv_post_meta)
        private val btnMenu: ImageButton = itemView.findViewById(R.id.btn_post_menu)

        // Content
        private val ivPostImage: ImageView = itemView.findViewById(R.id.iv_post_image)
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_post_title)
        private val tvDesc: TextView = itemView.findViewById(R.id.tv_post_desc)

        // Status & Admin
        private val chipStatus: Chip = itemView.findViewById(R.id.chip_status)
        private val adminReplyContainer: View = itemView.findViewById(R.id.cv_admin_reply)
        private val tvAdminReplyText: TextView = itemView.findViewById(R.id.tv_admin_reply_text)

        // Action Buttons
        private val btnLike: View = itemView.findViewById(R.id.btn_like)
        private val ivLikeIcon: ImageView = itemView.findViewById(R.id.iv_like_icon)
        private val tvLikeCount: TextView = itemView.findViewById(R.id.tv_like_count)
        private val btnComment: View = itemView.findViewById(R.id.btn_comment)
        private val tvCommentCount: TextView = itemView.findViewById(R.id.tv_comment_count)
        private val btnShare: View = itemView.findViewById(R.id.btn_share)
        private val btnFlag: View = itemView.findViewById(R.id.btn_flag)

        fun bind(post: Post) {
            val activeUserId = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

            tvTitle.text = post.title
            tvDesc.text = post.description
            tvUserName.text = "Citizen"
            tvAvatar.text = "C"
            tvRoleBadge.text = "Citizen"

            val timeText = formatRelativeTime(post.timestamp)
            tvMeta.text = if (post.location.isNotBlank()) {
                "${post.location} · $timeText"
            } else {
                timeText
            }

            // Image visibility (clear stale recycled Glide bitmaps cleanly)
            if (post.imageUrl.isNotEmpty()) {
                ivPostImage.visibility = View.VISIBLE
                Glide.with(itemView.context)
                    .load(post.imageUrl)
                    .centerCrop()
                    .into(ivPostImage)
            } else {
                Glide.with(itemView.context).clear(ivPostImage)
                ivPostImage.setImageDrawable(null)
                ivPostImage.visibility = View.GONE
            }

            tvCommentCount.text = "Comment"

            // Status pill colors
            chipStatus.text = post.status
            val (bgRes, textRes) = when (post.status) {
                "Resolved" -> R.color.mp_green_light to R.color.mp_green
                "In Progress" -> R.color.mp_blue_light to R.color.mp_blue
                else -> R.color.mp_yellow_light to R.color.mp_yellow
            }
            chipStatus.setChipBackgroundColorResource(bgRes)
            chipStatus.setTextColor(ContextCompat.getColor(itemView.context, textRes))

            // Admin reply
            if (!post.adminReply.isNullOrBlank()) {
                adminReplyContainer.visibility = View.VISIBLE
                tvAdminReplyText.text = post.adminReply
            } else {
                adminReplyContainer.visibility = View.GONE
            }

            // Atomic Firestore Like state & count
            var isLiked = activeUserId.isNotEmpty() && post.likedBy.contains(activeUserId)
            var count = post.likeCount.coerceAtLeast(0L)
            renderLikeState(isLiked, count)

            btnLike.setOnClickListener {
                if (activeUserId.isEmpty()) {
                    Toast.makeText(itemView.context, "Please sign in to like posts", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (post.postId.isEmpty()) return@setOnClickListener

                val previousLiked = isLiked
                val previousCount = count
                isLiked = !isLiked
                count = (count + if (isLiked) 1L else -1L).coerceAtLeast(0L)
                renderLikeState(isLiked, count)
                btnLike.isEnabled = false

                val postRef = db.collection("posts").document(post.postId)
                db.runTransaction { transaction ->
                    val snapshot = transaction.get(postRef)
                    val currentCount = (snapshot.getLong("likeCount") ?: 0L).coerceAtLeast(0L)
                    @Suppress("UNCHECKED_CAST")
                    val currentLikedBy = (snapshot.get("likedBy") as? List<String>).orEmpty()
                    val alreadyLiked = currentLikedBy.contains(activeUserId)

                    val updatedLikedBy = if (alreadyLiked) {
                        currentLikedBy - activeUserId
                    } else {
                        currentLikedBy + activeUserId
                    }
                    val updatedCount = (currentCount + if (alreadyLiked) -1L else 1L).coerceAtLeast(0L)

                    transaction.update(
                        postRef,
                        mapOf(
                            "likeCount" to updatedCount,
                            "likedBy" to updatedLikedBy
                        )
                    )
                    Pair(!alreadyLiked, updatedCount)
                }.addOnSuccessListener { (serverLiked, serverCount) ->
                    isLiked = serverLiked
                    count = serverCount
                    renderLikeState(isLiked, count)
                    btnLike.isEnabled = true
                }.addOnFailureListener { e ->
                    isLiked = previousLiked
                    count = previousCount
                    renderLikeState(isLiked, count)
                    btnLike.isEnabled = true
                    Toast.makeText(itemView.context, "Couldn't update like: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }

            btnComment.setOnClickListener {
                val activity = itemView.context as? FragmentActivity
                if (activity != null) {
                    CommentsBottomSheetDialogFragment
                        .newInstance(post.postId, post.title)
                        .show(activity.supportFragmentManager, CommentsBottomSheetDialogFragment.TAG)
                } else {
                    Toast.makeText(itemView.context, "Unable to open comments", Toast.LENGTH_SHORT).show()
                }
            }

            btnShare.setOnClickListener { sharePost(post, itemView.context) }
            btnFlag.setOnClickListener { reportPost(post, itemView.context) }
            btnMenu.setOnClickListener { view -> showPopupMenu(view, post, view.context) }
        }

        private fun renderLikeState(isLiked: Boolean, count: Long) {
            val ctx = itemView.context
            tvLikeCount.text = count.toString()
            if (isLiked) {
                ivLikeIcon.setImageResource(R.drawable.ic_heart_filled)
                val coral = ContextCompat.getColor(ctx, R.color.mp_orange)
                ivLikeIcon.imageTintList = ColorStateList.valueOf(coral)
                tvLikeCount.setTextColor(coral)
            } else {
                ivLikeIcon.setImageResource(R.drawable.ic_heart_outline)
                val secondary = ContextCompat.getColor(ctx, R.color.text_secondary)
                ivLikeIcon.imageTintList = ColorStateList.valueOf(secondary)
                tvLikeCount.setTextColor(secondary)
            }
        }

        private fun showPopupMenu(view: View, post: Post, context: Context) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            val popupMenu = PopupMenu(context, view)
            popupMenu.menuInflater.inflate(R.menu.popup_menu_post, popupMenu.menu)

            val isOwner = uid.isNotEmpty() && post.userId == uid
            popupMenu.menu.findItem(R.id.action_edit_post)?.isVisible = isOwner
            popupMenu.menu.findItem(R.id.action_delete_post)?.isVisible = isOwner

            // Show Follow vs Unfollow label based on live post state
            val isFollowing = uid.isNotEmpty() && post.followers.contains(uid)
            popupMenu.menu.findItem(R.id.action_follow_issue)?.title =
                if (isFollowing) "Unfollow Issue" else context.getString(R.string.menu_follow_issue)

            // Show clean vector icons inside PopupMenu (no emojis)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                popupMenu.setForceShowIcon(true)
            } else {
                runCatching {
                    val field = PopupMenu::class.java.getDeclaredField("mPopup")
                    field.isAccessible = true
                    val popupHelper = field.get(popupMenu)
                    popupHelper.javaClass.getDeclaredMethod("setForceShowIcon", Boolean::class.javaPrimitiveType)
                        .invoke(popupHelper, true)
                }
            }

            popupMenu.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_save_post -> toggleSavePost(post, context)
                    R.id.action_follow_issue -> toggleFollowIssue(post, context)
                    R.id.action_share_post -> sharePost(post, context)
                    R.id.action_report_post -> reportPost(post, context)
                    R.id.action_edit_post -> showEditPostDialog(post, context)
                    R.id.action_delete_post -> confirmDeletePost(post, context)
                    else -> return@setOnMenuItemClickListener false
                }
                true
            }
            popupMenu.show()
        }

        private fun toggleSavePost(post: Post, context: Context) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            if (uid.isEmpty()) {
                Toast.makeText(context, "Please sign in to save posts", Toast.LENGTH_SHORT).show()
                return
            }
            if (post.postId.isEmpty()) return

            val docRef = db.collection("users").document(uid)
                .collection("saved_posts").document(post.postId)

            docRef.get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.exists()) {
                        docRef.delete()
                            .addOnSuccessListener {
                                Toast.makeText(context, "Removed from saved posts", Toast.LENGTH_SHORT).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                    } else {
                        docRef.set(mapOf("savedAt" to System.currentTimeMillis(), "postId" to post.postId))
                            .addOnSuccessListener {
                                Toast.makeText(context, "Post saved", Toast.LENGTH_SHORT).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
        }

        private fun toggleFollowIssue(post: Post, context: Context) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            if (uid.isEmpty()) {
                Toast.makeText(context, "Please sign in to follow issues", Toast.LENGTH_SHORT).show()
                return
            }
            if (post.postId.isEmpty()) return

            val isFollowing = post.followers.contains(uid)
            val updateValue = if (isFollowing) {
                FieldValue.arrayRemove(uid)
            } else {
                FieldValue.arrayUnion(uid)
            }

            db.collection("posts").document(post.postId)
                .update("followers", updateValue)
                .addOnSuccessListener {
                    val msg = if (isFollowing) "Unfollowed issue updates" else "Following issue updates"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
        }

        private fun sharePost(post: Post, context: Context) {
            val locationLine = if (post.location.isNotBlank()) "\nLocation: ${post.location}" else ""
            val shareMessage = buildString {
                append(post.title)
                append(locationLine)
                append("\nStatus: ${post.status}")
                if (post.description.isNotBlank()) {
                    append("\n\n${post.description}")
                }
                append("\n\nShared via MuniPulse")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "MuniPulse: ${post.title}")
                putExtra(Intent.EXTRA_TEXT, shareMessage)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share post via"))
        }

        private fun reportPost(post: Post, context: Context) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            if (uid.isEmpty()) {
                Toast.makeText(context, "Please sign in to report posts", Toast.LENGTH_SHORT).show()
                return
            }
            if (post.postId.isEmpty()) return

            val reasons = arrayOf("Spam", "Duplicate issue", "Misleading information", "Inappropriate content")
            MaterialAlertDialogBuilder(context)
                .setTitle("Report post")
                .setItems(reasons) { _, which ->
                    val reportData = hashMapOf(
                        "postId" to post.postId,
                        "reportedBy" to uid,
                        "reason" to reasons[which],
                        "timestamp" to System.currentTimeMillis()
                    )
                    db.collection("reports").add(reportData)
                        .addOnSuccessListener {
                            Toast.makeText(context, "Post reported for review", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        private fun showEditPostDialog(post: Post, context: Context) {
            if (post.postId.isEmpty()) return

            val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_edit_post, null)
            val tilTitle = dialogView.findViewById<TextInputLayout>(R.id.til_edit_post_title)
            val tilDesc = dialogView.findViewById<TextInputLayout>(R.id.til_edit_post_desc)
            val etTitle = dialogView.findViewById<TextInputEditText>(R.id.et_edit_post_title)
            val etDesc = dialogView.findViewById<TextInputEditText>(R.id.et_edit_post_desc)
            val etLocation = dialogView.findViewById<TextInputEditText>(R.id.et_edit_post_location)

            etTitle.setText(post.title)
            etDesc.setText(post.description)
            etLocation.setText(post.location)

            val dialog = MaterialAlertDialogBuilder(context)
                .setTitle("Edit post")
                .setView(dialogView)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create()

            dialog.setOnShowListener {
                val saveBtn = dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                saveBtn.setOnClickListener {
                    val newTitle = etTitle.text?.toString()?.trim().orEmpty()
                    val newDesc = etDesc.text?.toString()?.trim().orEmpty()
                    val newLocation = etLocation.text?.toString()?.trim().orEmpty()

                    tilTitle.error = if (newTitle.isEmpty()) "Title is required" else null
                    tilDesc.error = if (newDesc.isEmpty()) "Description is required" else null
                    if (newTitle.isEmpty() || newDesc.isEmpty()) return@setOnClickListener

                    saveBtn.isEnabled = false
                    db.collection("posts").document(post.postId)
                        .update(
                            mapOf(
                                "title" to newTitle,
                                "description" to newDesc,
                                "location" to newLocation
                            )
                        )
                        .addOnSuccessListener {
                            dialog.dismiss()
                            Toast.makeText(context, "Post updated", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            saveBtn.isEnabled = true
                            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                }
            }
            dialog.show()
        }

        private fun confirmDeletePost(post: Post, context: Context) {
            if (post.postId.isEmpty()) {
                Toast.makeText(context, "Cannot delete: missing post ID", Toast.LENGTH_SHORT).show()
                return
            }

            MaterialAlertDialogBuilder(context)
                .setTitle("Delete post?")
                .setMessage("This report will be permanently removed from the feed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    db.collection("posts").document(post.postId).delete()
                        .addOnSuccessListener {
                            Toast.makeText(context, "Report deleted", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                }
                .show()
        }

        private fun formatRelativeTime(date: Date?): String {
            if (date == null) return "Just now"
            val diff = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
            val minute = 60_000L
            val hour = 3_600_000L
            val day = 86_400_000L
            return when {
                diff < minute -> "Just now"
                diff < hour -> "${diff / minute}m ago"
                diff < day -> "${diff / hour}h ago"
                diff < 2 * day -> "Yesterday"
                diff < 30 * day -> "${diff / day}d ago"
                else -> "${diff / (30 * day)}mo ago"
            }
        }
    }

    class PostDiffCallback : DiffUtil.ItemCallback<Post>() {
        override fun areItemsTheSame(oldItem: Post, newItem: Post): Boolean = oldItem.postId == newItem.postId
        override fun areContentsTheSame(oldItem: Post, newItem: Post): Boolean = oldItem == newItem
    }
}

package my.n.munipulse.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import my.n.munipulse.data.model.CommentItem

/**
 * Single source of truth for real-time post comments and replies under `posts/{postId}/comments`.
 *
 * Permissions:
 * - Anyone signed in can comment and reply to any comment.
 * - Only the **comment/reply owner** (`authorId == currentUserId`) OR the **post owner**
 *   (`postOwnerId == currentUserId`) may delete a comment or reply.
 */
class CommentRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    fun observeComments(
        postId: String,
        postOwnerId: String,
        currentUserId: String,
        onUpdate: (List<CommentItem>) -> Unit,
        onError: (Throwable) -> Unit
    ): ListenerRegistration {
        return db.collection(COLLECTION_POSTS)
            .document(postId)
            .collection(SUBCOLLECTION_COMMENTS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }

                val rawEntries = snapshot?.documents
                    ?.mapNotNull { doc ->
                        val text = doc.getString("text").orEmpty()
                        if (text.isBlank()) return@mapNotNull null

                        val authorId = doc.getString("authorId").orEmpty()
                        val authorName = doc.getString("authorName").orEmpty().ifBlank { "Citizen" }
                        val createdAt = doc.getLong("timestamp") ?: 0L
                        val parentId = doc.getString("parentId")?.takeIf { it.isNotBlank() }
                        @Suppress("UNCHECKED_CAST")
                        val likedBy = (doc.get("likedBy") as? List<String>).orEmpty()

                        val canDelete = currentUserId.isNotEmpty() && (
                            (authorId.isNotEmpty() && authorId == currentUserId) ||
                                (postOwnerId.isNotEmpty() && postOwnerId == currentUserId)
                            )

                        CommentItem(
                            id = doc.id,
                            authorId = authorId,
                            authorName = authorName,
                            authorInitials = doc.getString("authorInitials").orEmpty().ifBlank {
                                UserRepository.computeInitials(authorName).ifEmpty { "C" }
                            },
                            text = text,
                            timeLabel = formatRelative(createdAt),
                            likes = (doc.getLong("likes") ?: likedBy.size.toLong()).toInt().coerceAtLeast(0),
                            isLiked = currentUserId.isNotEmpty() && likedBy.contains(currentUserId),
                            parentId = parentId,
                            canDelete = canDelete
                        ) to createdAt
                    }
                    ?.sortedBy { it.second }
                    ?.map { it.first }
                    .orEmpty()

                // Group replies directly underneath their parent comment (preserving chronological order)
                val parentIdsPresent = rawEntries.map { it.id }.toSet()
                val topLevel = rawEntries.filter { it.parentId == null || it.parentId !in parentIdsPresent }
                val repliesByParent = rawEntries
                    .filter { it.parentId != null && it.parentId in parentIdsPresent }
                    .groupBy { it.parentId!! }

                val ordered = mutableListOf<CommentItem>()
                for (comment in topLevel) {
                    ordered.add(comment.copy(isReply = false))
                    repliesByParent[comment.id]?.forEach { reply ->
                        ordered.add(reply.copy(isReply = true))
                    }
                }
                onUpdate(ordered)
            }
    }

    fun addComment(
        postId: String,
        authorId: String,
        authorName: String,
        authorInitials: String,
        text: String,
        parentId: String? = null,
        onResult: (Result<Unit>) -> Unit
    ) {
        val data = hashMapOf<String, Any>(
            "authorId" to authorId,
            "authorName" to authorName,
            "authorInitials" to authorInitials,
            "text" to text,
            "timestamp" to System.currentTimeMillis(),
            "likes" to 0L,
            "likedBy" to emptyList<String>()
        )
        if (!parentId.isNullOrBlank()) {
            data["parentId"] = parentId
        }
        db.collection(COLLECTION_POSTS)
            .document(postId)
            .collection(SUBCOLLECTION_COMMENTS)
            .add(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun deleteComment(
        postId: String,
        comment: CommentItem,
        currentUserId: String,
        postOwnerId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val isAllowed = currentUserId.isNotEmpty() && (
            (comment.authorId.isNotEmpty() && comment.authorId == currentUserId) ||
                (postOwnerId.isNotEmpty() && postOwnerId == currentUserId)
            )
        if (!isAllowed) {
            onResult(Result.failure(SecurityException("Only the post owner or comment owner can delete this.")))
            return
        }

        val commentsRef = db.collection(COLLECTION_POSTS)
            .document(postId)
            .collection(SUBCOLLECTION_COMMENTS)

        if (comment.isReply) {
            commentsRef.document(comment.id)
                .delete()
                .addOnSuccessListener { onResult(Result.success(Unit)) }
                .addOnFailureListener { e -> onResult(Result.failure(e)) }
        } else {
            // Deleting a top-level comment also removes its nested replies atomically
            commentsRef.whereEqualTo("parentId", comment.id).get()
                .addOnSuccessListener { childSnap ->
                    val batch = db.batch()
                    batch.delete(commentsRef.document(comment.id))
                    childSnap.documents.forEach { child -> batch.delete(child.reference) }
                    batch.commit()
                        .addOnSuccessListener { onResult(Result.success(Unit)) }
                        .addOnFailureListener { e -> onResult(Result.failure(e)) }
                }
                .addOnFailureListener { e -> onResult(Result.failure(e)) }
        }
    }

    fun toggleCommentLike(
        postId: String,
        commentId: String,
        userId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val ref = db.collection(COLLECTION_POSTS)
            .document(postId)
            .collection(SUBCOLLECTION_COMMENTS)
            .document(commentId)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            @Suppress("UNCHECKED_CAST")
            val likedBy = (snap.get("likedBy") as? List<String>).orEmpty()
            val alreadyLiked = likedBy.contains(userId)
            val updated = if (alreadyLiked) likedBy - userId else likedBy + userId
            tx.update(ref, mapOf("likedBy" to updated, "likes" to updated.size.toLong()))
        }.addOnSuccessListener {
            onResult(Result.success(Unit))
        }.addOnFailureListener { e ->
            onResult(Result.failure(e))
        }
    }

    private fun formatRelative(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Just now"
        val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
        val min = 60_000L
        val hr = 3_600_000L
        val day = 86_400_000L
        return when {
            diff < min -> "Just now"
            diff < hr -> "${diff / min}m ago"
            diff < day -> "${diff / hr}h ago"
            diff < 2 * day -> "Yesterday"
            else -> "${diff / day}d ago"
        }
    }

    companion object {
        private const val COLLECTION_POSTS = "posts"
        private const val SUBCOLLECTION_COMMENTS = "comments"
    }
}

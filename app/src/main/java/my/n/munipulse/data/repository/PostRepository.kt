package my.n.munipulse.data.repository

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await
import my.n.munipulse.data.model.Post

/**
 * Single source of truth for all Firestore post, saved-post, follow, like, and report operations.
 * Keeps Fragments, Adapters, and ViewModels free of raw Firestore queries.
 */
class PostRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    fun observePostById(
        postId: String,
        onUpdate: (Post?) -> Unit,
        onError: (Throwable) -> Unit
    ): ListenerRegistration {
        return db.collection(COLLECTION_POSTS).document(postId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    onUpdate(null)
                    return@addSnapshotListener
                }
                onUpdate(runCatching { snapshot.toObject(Post::class.java) }.getOrNull())
            }
    }

    fun observeAllPosts(
        onUpdate: (List<Post>) -> Unit,
        onError: (Throwable) -> Unit
    ): ListenerRegistration {
        // Avoid Firestore orderBy filtering out older posts missing timestamp; sort safely client-side
        return db.collection(COLLECTION_POSTS)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshots?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toObject(Post::class.java) }.getOrNull() }
                    ?.sortedByDescending { it.timestamp?.time ?: 0L }
                    .orEmpty()
                onUpdate(list)
            }
    }

    fun observeUserPosts(
        userId: String,
        onUpdate: (List<Post>) -> Unit,
        onError: (Throwable) -> Unit = {}
    ): ListenerRegistration {
        return db.collection(COLLECTION_POSTS)
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshots?.documents
                    ?.mapNotNull { doc -> runCatching { doc.toObject(Post::class.java) }.getOrNull() }
                    ?.sortedByDescending { it.timestamp?.time ?: 0L }
                    .orEmpty()
                onUpdate(list)
            }
    }

    fun observeSavedPosts(
        userId: String,
        onUpdate: (List<Post>) -> Unit,
        onError: (Throwable) -> Unit = {}
    ): ListenerRegistration {
        return db.collection(COLLECTION_USERS).document(userId)
            .collection(SUBCOLLECTION_SAVED)
            .addSnapshotListener { savedSnapshots, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val orderedIds = savedSnapshots?.documents
                    ?.sortedByDescending { it.getLong("savedAt") ?: 0L }
                    ?.mapNotNull { doc ->
                        doc.getString("postId")?.takeIf { it.isNotBlank() }
                            ?: doc.id.takeIf { it.isNotBlank() }
                    }
                    .orEmpty()

                if (orderedIds.isEmpty()) {
                    onUpdate(emptyList())
                    return@addSnapshotListener
                }

                val tasks = orderedIds.map { id -> db.collection(COLLECTION_POSTS).document(id).get() }
                Tasks.whenAllComplete(tasks).addOnSuccessListener {
                    val posts = tasks.mapNotNull { task ->
                        if (task.isSuccessful) {
                            val snap = task.result as? DocumentSnapshot
                            snap?.takeIf { it.exists() }?.let {
                                runCatching { it.toObject(Post::class.java) }.getOrNull()
                            }
                        } else {
                            null
                        }
                    }
                    onUpdate(posts)
                }.addOnFailureListener(onError)
            }
    }

    suspend fun getAllPosts(): Result<List<Post>> = runCatching {
        db.collection(COLLECTION_POSTS).get().await().documents
            .mapNotNull { doc -> runCatching { doc.toObject(Post::class.java) }.getOrNull() }
            .sortedByDescending { it.timestamp?.time ?: 0L }
    }

    suspend fun getUserPosts(userId: String): Result<List<Post>> = runCatching {
        db.collection(COLLECTION_POSTS)
            .whereEqualTo("userId", userId)
            .get()
            .await()
            .documents
            .mapNotNull { doc -> runCatching { doc.toObject(Post::class.java) }.getOrNull() }
            .sortedByDescending { it.timestamp?.time ?: 0L }
    }

    fun toggleLike(
        postId: String,
        userId: String,
        onResult: (Result<Pair<Boolean, Long>>) -> Unit
    ) {
        val postRef = db.collection(COLLECTION_POSTS).document(postId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(postRef)
            val currentCount = (snapshot.getLong("likeCount") ?: 0L).coerceAtLeast(0L)
            @Suppress("UNCHECKED_CAST")
            val currentLikedBy = (snapshot.get("likedBy") as? List<String>).orEmpty()
            val alreadyLiked = currentLikedBy.contains(userId)

            val updatedLikedBy = if (alreadyLiked) {
                currentLikedBy - userId
            } else {
                currentLikedBy + userId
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
        }.addOnSuccessListener { pair ->
            onResult(Result.success(pair))
        }.addOnFailureListener { e ->
            onResult(Result.failure(e))
        }
    }

    fun toggleSavePost(
        userId: String,
        postId: String,
        onResult: (Result<Boolean>) -> Unit
    ) {
        val docRef = db.collection(COLLECTION_USERS).document(userId)
            .collection(SUBCOLLECTION_SAVED).document(postId)

        docRef.get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.exists()) {
                    docRef.delete()
                        .addOnSuccessListener { onResult(Result.success(false)) }
                        .addOnFailureListener { e -> onResult(Result.failure(e)) }
                } else {
                    docRef.set(mapOf("savedAt" to System.currentTimeMillis(), "postId" to postId))
                        .addOnSuccessListener { onResult(Result.success(true)) }
                        .addOnFailureListener { e -> onResult(Result.failure(e)) }
                }
            }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun removeSavedPost(
        userId: String,
        postId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection(COLLECTION_USERS).document(userId)
            .collection(SUBCOLLECTION_SAVED).document(postId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun toggleFollowIssue(
        postId: String,
        userId: String,
        currentlyFollowing: Boolean,
        onResult: (Result<Boolean>) -> Unit
    ) {
        val updateValue = if (currentlyFollowing) {
            FieldValue.arrayRemove(userId)
        } else {
            FieldValue.arrayUnion(userId)
        }
        db.collection(COLLECTION_POSTS).document(postId)
            .update("followers", updateValue)
            .addOnSuccessListener { onResult(Result.success(!currentlyFollowing)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun reportPost(
        postId: String,
        reportedBy: String,
        reason: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val reportData = hashMapOf(
            "postId" to postId,
            "reportedBy" to reportedBy,
            "reason" to reason,
            "timestamp" to System.currentTimeMillis()
        )
        db.collection(COLLECTION_REPORTS).add(reportData)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun updatePost(
        postId: String,
        title: String,
        description: String,
        location: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection(COLLECTION_POSTS).document(postId)
            .update(
                mapOf(
                    "title" to title,
                    "description" to description,
                    "location" to location
                )
            )
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun createPost(
        title: String,
        description: String,
        category: String,
        location: String,
        imageUrl: String,
        userId: String,
        isAnonymous: Boolean,
        onResult: (Result<Unit>) -> Unit
    ) {
        val postData = hashMapOf(
            "title" to title,
            "description" to description,
            "category" to category,
            "location" to location,
            "imageUrl" to imageUrl,
            "userId" to userId,
            "status" to "Pending",
            "timestamp" to FieldValue.serverTimestamp(),
            "likeCount" to 0L,
            "likedBy" to emptyList<String>(),
            "isAnonymous" to isAnonymous
        )
        db.collection(COLLECTION_POSTS).add(postData)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun deletePost(
        postId: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection(COLLECTION_POSTS).document(postId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    companion object {
        private const val COLLECTION_POSTS = "posts"
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_REPORTS = "reports"
        private const val SUBCOLLECTION_SAVED = "saved_posts"
    }
}

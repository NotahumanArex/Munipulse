package my.n.munipulse.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import my.n.munipulse.data.model.User

/**
 * Single source of truth for Firestore user profiles, settings sync, and public account queries.
 * Strictly enforces [isPublicProfile] when returning searchable/discoverable accounts.
 */
class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    data class ProfileSnapshot(
        val user: User,
        val displayName: String,
        val initials: String,
        val isPublicProfile: Boolean,
        val showMyReports: Boolean
    )

    fun observeUserProfile(
        userId: String,
        onUpdate: (ProfileSnapshot?) -> Unit,
        onError: (Throwable) -> Unit
    ): ListenerRegistration {
        return db.collection(COLLECTION_USERS).document(userId)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                if (doc == null || !doc.exists()) {
                    onUpdate(null)
                    return@addSnapshotListener
                }
                val user = runCatching { doc.toObject(User::class.java) }.getOrNull()
                if (user == null) {
                    onUpdate(null)
                    return@addSnapshotListener
                }
                val fullName = user.displayName()
                    .ifBlank { doc.getString("name").orEmpty().trim() }
                onUpdate(
                    ProfileSnapshot(
                        user = user,
                        displayName = fullName,
                        initials = computeInitials(fullName),
                        isPublicProfile = doc.getBoolean("isPublicProfile") ?: true,
                        showMyReports = doc.getBoolean("showMyReports") ?: true
                    )
                )
            }
    }

    suspend fun getUserProfile(userId: String): Result<ProfileSnapshot?> = runCatching {
        val doc = db.collection(COLLECTION_USERS).document(userId).get().await()
        if (!doc.exists()) return@runCatching null
        val user = doc.toObject(User::class.java) ?: return@runCatching null
        val fullName = user.displayName()
            .ifBlank { doc.getString("name").orEmpty().trim() }
        ProfileSnapshot(
            user = user,
            displayName = fullName,
            initials = computeInitials(fullName),
            isPublicProfile = doc.getBoolean("isPublicProfile") ?: true,
            showMyReports = doc.getBoolean("showMyReports") ?: true
        )
    }

    suspend fun getPublicUsers(): Result<List<Pair<String, ProfileSnapshot>>> = runCatching {
        db.collection(COLLECTION_USERS).get().await().documents.mapNotNull { doc ->
            val isPublic = doc.getBoolean("isPublicProfile") ?: true
            if (!isPublic) return@mapNotNull null

            val user = runCatching { doc.toObject(User::class.java) }.getOrNull() ?: return@mapNotNull null
            val fullName = user.displayName().ifBlank { doc.getString("name").orEmpty().trim() }
            if (fullName.isBlank()) return@mapNotNull null

            doc.id to ProfileSnapshot(
                user = user,
                displayName = fullName,
                initials = computeInitials(fullName),
                isPublicProfile = true,
                showMyReports = doc.getBoolean("showMyReports") ?: true
            )
        }.sortedBy { it.second.displayName.lowercase() }
    }

    fun updateProfile(
        userId: String,
        updates: Map<String, Any>,
        onResult: (Result<Unit>) -> Unit
    ) {
        db.collection(COLLECTION_USERS).document(userId)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { e -> onResult(Result.failure(e)) }
    }

    fun syncSetting(userId: String, key: String, value: Any) {
        db.collection(COLLECTION_USERS).document(userId)
            .set(mapOf(key to value), SetOptions.merge())
    }

    fun deleteUserDocument(userId: String) {
        db.collection(COLLECTION_USERS).document(userId).delete()
    }

    companion object {
        private const val COLLECTION_USERS = "users"

        fun computeInitials(fullName: String): String {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> ""
                parts.size == 1 -> parts[0].first().uppercaseChar().toString()
                else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            }
        }
    }
}

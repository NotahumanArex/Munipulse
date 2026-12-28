package my.n.munipulse.ui.profile

import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import my.n.munipulse.data.model.Post
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.data.repository.UserRepository

data class ProfileUiState(
    val displayName: String = "",
    val initials: String = "",
    val subtitle: String = "",
    val roleLabel: String = "Citizen",
    val civicScore: Int = 0,
    val reportsCount: Int = 0,
    val resolvedCount: Int = 0,
    val upvotesCount: Long = 0L,
    val successRate: Int = 0,
    val myReports: List<Post> = emptyList(),
    val savedPosts: List<Post> = emptyList(),
    val showingSavedTab: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val message: String? = null
)

class ProfileViewModel(
    private val userRepository: UserRepository = UserRepository(),
    private val postRepository: PostRepository = PostRepository(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var profileListener: ListenerRegistration? = null
    private var myReportsListener: ListenerRegistration? = null
    private var savedPostsListener: ListenerRegistration? = null

    init {
        startListeners(isManualRefresh = false)
    }

    fun selectTab(showSaved: Boolean) {
        _uiState.update { it.copy(showingSavedTab = showSaved) }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        startListeners(isManualRefresh = true)
    }

    fun unsavePost(postId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (postId.isEmpty()) return
        postRepository.removeSavedPost(uid, postId) { result ->
            result.fold(
                onSuccess = { _uiState.update { it.copy(message = "Removed from saved posts") } },
                onFailure = { e -> _uiState.update { it.copy(message = "Error: ${e.localizedMessage}") } }
            )
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun startListeners(isManualRefresh: Boolean) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    message = "User not logged in"
                )
            }
            return
        }

        if (!isManualRefresh) {
            _uiState.update { it.copy(isLoading = true) }
        }

        profileListener?.remove()
        profileListener = userRepository.observeUserProfile(
            userId = uid,
            onUpdate = { snapshot ->
                if (snapshot != null) {
                    val user = snapshot.user
                    val locationText = user.location.ifEmpty { "Location not set" }
                    val emailText = user.email.ifEmpty { auth.currentUser?.email.orEmpty() }
                    val subtitle = if (emailText.isNotEmpty()) "$locationText · $emailText" else locationText

                    _uiState.update {
                        it.copy(
                            displayName = snapshot.displayName,
                            initials = snapshot.initials,
                            subtitle = subtitle,
                            roleLabel = user.role.replaceFirstChar { ch -> ch.uppercase() },
                            civicScore = user.civicScore
                        )
                    }
                }
            },
            onError = { e ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        message = "Error loading profile: ${e.localizedMessage}"
                    )
                }
            }
        )

        myReportsListener?.remove()
        myReportsListener = postRepository.observeUserPosts(
            userId = uid,
            onUpdate = { reports ->
                val total = reports.size
                val resolved = reports.count { it.status.equals("Resolved", ignoreCase = true) }
                val likes = reports.sumOf { it.likeCount.coerceAtLeast(0L) }
                val rate = if (total > 0) (resolved * 100) / total else 0

                _uiState.update {
                    it.copy(
                        myReports = reports,
                        reportsCount = total,
                        resolvedCount = resolved,
                        upvotesCount = likes,
                        successRate = rate,
                        isLoading = false,
                        isRefreshing = false
                    )
                }
            }
        )

        savedPostsListener?.remove()
        savedPostsListener = postRepository.observeSavedPosts(
            userId = uid,
            onUpdate = { saved ->
                _uiState.update {
                    it.copy(
                        savedPosts = saved,
                        isLoading = false,
                        isRefreshing = false
                    )
                }
            }
        )
    }

    override fun onCleared() {
        profileListener?.remove()
        myReportsListener?.remove()
        savedPostsListener?.remove()
        profileListener = null
        myReportsListener = null
        savedPostsListener = null
        super.onCleared()
    }
}

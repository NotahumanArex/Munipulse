package my.n.munipulse.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.n.munipulse.data.model.Post
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.data.repository.UserRepository

data class FeedUiState(
    val posts: List<Post> = emptyList(),
    val publicAuthorNames: Map<String, String> = emptyMap(),
    val locationLabel: String = "Community feed",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class FeedViewModel(
    private val postRepository: PostRepository = PostRepository(),
    private val userRepository: UserRepository = UserRepository(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private var postsListener: ListenerRegistration? = null

    init {
        loadUserLocation()
        loadPublicAuthors()
        startObservingPosts(isManualRefresh = false)
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        loadUserLocation()
        loadPublicAuthors()
        startObservingPosts(isManualRefresh = true)
    }

    private fun loadPublicAuthors() {
        viewModelScope.launch {
            userRepository.getPublicUsers().onSuccess { pairs ->
                val nameMap = pairs.associate { (uid, snap) -> uid to snap.displayName }
                _uiState.update { it.copy(publicAuthorNames = nameMap) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun loadUserLocation() {
        val uid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            userRepository.getUserProfile(uid).onSuccess { snapshot ->
                val savedLocation = snapshot?.user?.location?.trim().orEmpty()
                if (savedLocation.isNotEmpty()) {
                    _uiState.update { it.copy(locationLabel = savedLocation) }
                }
            }
        }
    }

    private fun startObservingPosts(isManualRefresh: Boolean) {
        postsListener?.remove()
        if (!isManualRefresh) {
            _uiState.update { it.copy(isLoading = true) }
        }
        postsListener = postRepository.observeAllPosts(
            onUpdate = { posts ->
                _uiState.update {
                    it.copy(
                        posts = posts,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            },
            onError = { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = error.localizedMessage ?: "Couldn't load feed"
                    )
                }
            }
        )
    }

    override fun onCleared() {
        postsListener?.remove()
        postsListener = null
        super.onCleared()
    }
}

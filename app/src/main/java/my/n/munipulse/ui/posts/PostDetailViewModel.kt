package my.n.munipulse.ui.posts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.n.munipulse.data.model.Post
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.data.repository.UserRepository

data class PostDetailUiState(
    val post: Post? = null,
    val publicAuthorNames: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val isMissing: Boolean = false,
    val errorMessage: String? = null
)

class PostDetailViewModel(
    private val postRepository: PostRepository = PostRepository(),
    private val userRepository: UserRepository = UserRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostDetailUiState())
    val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()

    private var postListener: ListenerRegistration? = null
    private var loadedPostId: String? = null

    fun load(postId: String) {
        if (postId == loadedPostId && postListener != null) return
        loadedPostId = postId

        if (postId.isBlank()) {
            _uiState.value = PostDetailUiState(isLoading = false, isMissing = true)
            return
        }

        _uiState.update { it.copy(isLoading = true, isMissing = false, errorMessage = null) }

        viewModelScope.launch {
            userRepository.getPublicUsers().onSuccess { pairs ->
                val map = pairs.associate { (uid, snap) -> uid to snap.displayName }
                _uiState.update { it.copy(publicAuthorNames = map) }
            }
        }

        postListener?.remove()
        postListener = postRepository.observePostById(
            postId = postId,
            onUpdate = { post ->
                _uiState.update {
                    it.copy(
                        post = post,
                        isLoading = false,
                        isMissing = post == null
                    )
                }
            },
            onError = { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "Couldn't load post"
                    )
                }
            }
        )
    }

    override fun onCleared() {
        postListener?.remove()
        postListener = null
        super.onCleared()
    }
}

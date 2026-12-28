package my.n.munipulse.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.n.munipulse.data.model.Post
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.data.repository.UserRepository
import my.n.munipulse.ui.search.SearchUsersAdapter.PublicUserItem

data class SearchUiState(
    val query: String = "",
    val showingAccountsTab: Boolean = false,
    val isLoading: Boolean = true,
    val matchedPosts: List<Post> = emptyList(),
    val matchedUsers: List<PublicUserItem> = emptyList(),
    val publicAuthorNames: Map<String, String> = emptyMap(),
    val postsTabCount: Int = 0,
    val accountsTabCount: Int = 0,
    val errorMessage: String? = null
)

class SearchViewModel(
    private val postRepository: PostRepository = PostRepository(),
    private val userRepository: UserRepository = UserRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var allPosts: List<Post> = emptyList()
    private var publicUsers: List<PublicUserItem> = emptyList()
    private var publicUserMap: Map<String, PublicUserItem> = emptyMap()
    private var isDataLoaded = false

    init {
        loadData()
    }

    fun onQueryChanged(query: String) {
        _uiState.update { it.copy(query = query) }
        recomputeResults()
    }

    fun selectTab(showAccounts: Boolean) {
        _uiState.update { it.copy(showingAccountsTab = showAccounts) }
        recomputeResults()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val postsDeferred = async { postRepository.getAllPosts() }
            val usersDeferred = async { userRepository.getPublicUsers() }

            val postsResult = postsDeferred.await()
            val usersResult = usersDeferred.await()

            var firstError: String? = null
            postsResult.fold(
                onSuccess = { allPosts = it },
                onFailure = { firstError = "Couldn't load posts: ${it.localizedMessage}" }
            )
            usersResult.fold(
                onSuccess = { pairs ->
                    publicUsers = pairs.map { (uid, snap) ->
                        PublicUserItem.from(uid, snap.user, snap.displayName)
                    }
                    publicUserMap = publicUsers.associateBy { it.uid }
                },
                onFailure = {
                    if (firstError == null) {
                        firstError = "Couldn't load accounts: ${it.localizedMessage}"
                    }
                }
            )

            isDataLoaded = true
            _uiState.update {
                it.copy(
                    isLoading = false,
                    publicAuthorNames = publicUserMap.mapValues { entry -> entry.value.displayName },
                    errorMessage = firstError
                )
            }
            recomputeResults()
        }
    }

    private fun recomputeResults() {
        if (!isDataLoaded) return
        val q = _uiState.value.query.trim().lowercase()

        val matchedUsers = publicUsers.filter { user ->
            q.isEmpty() ||
                user.displayName.lowercase().contains(q) ||
                user.location.lowercase().contains(q) ||
                user.profession.lowercase().contains(q)
        }

        val matchedPosts = if (q.isEmpty()) {
            emptyList()
        } else {
            allPosts.filter { post ->
                val matchesPostText = post.description.lowercase().contains(q) ||
                    post.title.lowercase().contains(q) ||
                    post.location.lowercase().contains(q) ||
                    post.category.lowercase().contains(q)

                // Match author account name ONLY if post is not anonymous and author is public
                val publicAuthorName = if (post.isAnonymous) {
                    ""
                } else {
                    publicUserMap[post.userId]?.displayName.orEmpty().lowercase()
                }
                matchesPostText || (publicAuthorName.isNotEmpty() && publicAuthorName.contains(q))
            }
        }

        _uiState.update {
            it.copy(
                matchedPosts = matchedPosts,
                matchedUsers = matchedUsers,
                postsTabCount = matchedPosts.size,
                accountsTabCount = matchedUsers.size
            )
        }
    }
}

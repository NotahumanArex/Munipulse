package my.n.munipulse.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.n.munipulse.data.model.Post
import my.n.munipulse.data.repository.PostRepository
import my.n.munipulse.data.repository.UserRepository

data class PublicProfileUiState(
    val isLoading: Boolean = true,
    val displayName: String = "",
    val initials: String = "",
    val roleLabel: String = "Citizen",
    val metaLine: String = "",
    val bio: String = "",
    val website: String = "",
    val civicScore: Int = 0,
    val reportsCount: Int = 0,
    val resolvedCount: Int = 0,
    val upvotesCount: Long = 0L,
    val successRate: Int = 0,
    val publicPosts: List<Post> = emptyList(),
    val hiddenTitle: String? = null,
    val hiddenSubtitle: String? = null
)

class PublicProfileViewModel(
    private val userRepository: UserRepository = UserRepository(),
    private val postRepository: PostRepository = PostRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PublicProfileUiState())
    val uiState: StateFlow<PublicProfileUiState> = _uiState.asStateFlow()

    private var loadedUserId: String? = null

    fun load(userId: String) {
        if (userId == loadedUserId && !_uiState.value.isLoading) return
        loadedUserId = userId

        if (userId.isBlank()) {
            _uiState.value = PublicProfileUiState(
                isLoading = false,
                hiddenTitle = "Account unavailable",
                hiddenSubtitle = "Couldn't find this profile."
            )
            return
        }

        _uiState.update { it.copy(isLoading = true, hiddenTitle = null, hiddenSubtitle = null) }

        viewModelScope.launch {
            val profileResult = userRepository.getUserProfile(userId)
            profileResult.fold(
                onSuccess = { snapshot ->
                    if (snapshot == null) {
                        _uiState.value = PublicProfileUiState(
                            isLoading = false,
                            hiddenTitle = "Account not found",
                            hiddenSubtitle = "This profile is no longer available."
                        )
                        return@fold
                    }
                    if (!snapshot.isPublicProfile) {
                        _uiState.value = PublicProfileUiState(
                            isLoading = false,
                            hiddenTitle = "Private account",
                            hiddenSubtitle = "This user has set their account to private."
                        )
                        return@fold
                    }

                    val user = snapshot.user
                    val meta = listOf(user.location.trim(), user.profession.trim())
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")

                    _uiState.update {
                        it.copy(
                            displayName = snapshot.displayName.ifBlank { "Citizen" },
                            initials = snapshot.initials.ifBlank { "?" },
                            roleLabel = user.role.replaceFirstChar { ch -> ch.uppercase() },
                            metaLine = meta,
                            bio = user.bio.trim(),
                            website = user.website.trim(),
                            civicScore = user.civicScore
                        )
                    }

                    if (!snapshot.showMyReports) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                publicPosts = emptyList(),
                                hiddenTitle = "Reports are hidden",
                                hiddenSubtitle = "This user chose not to display their reports publicly."
                            )
                        }
                        return@fold
                    }

                    loadPublicReports(userId)
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            hiddenTitle = "Couldn't load profile",
                            hiddenSubtitle = e.localizedMessage ?: "Please try again."
                        )
                    }
                }
            )
        }
    }

    private suspend fun loadPublicReports(userId: String) {
        postRepository.getUserPosts(userId).fold(
            onSuccess = { allPosts ->
                // Never leak anonymous posts on a user's public profile
                val publicPosts = allPosts.filter { !it.isAnonymous }
                val total = publicPosts.size
                val resolved = publicPosts.count { it.status.equals("Resolved", ignoreCase = true) }
                val likes = publicPosts.sumOf { it.likeCount.coerceAtLeast(0L) }
                val rate = if (total > 0) (resolved * 100) / total else 0

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        publicPosts = publicPosts,
                        reportsCount = total,
                        resolvedCount = resolved,
                        upvotesCount = likes,
                        successRate = rate,
                        hiddenTitle = if (publicPosts.isEmpty()) "No public reports yet" else null,
                        hiddenSubtitle = if (publicPosts.isEmpty()) "This user hasn't shared any public reports." else null
                    )
                }
            },
            onFailure = { e ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hiddenTitle = "Couldn't load reports",
                        hiddenSubtitle = e.localizedMessage ?: "Please try again."
                    )
                }
            }
        )
    }
}

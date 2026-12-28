package my.n.munipulse.data.model

data class CommentItem(
    val id: String,
    val authorId: String = "",
    val authorName: String,
    val authorInitials: String,
    val text: String,
    val timeLabel: String,
    val isOfficial: Boolean = false,
    val likes: Int = 0,
    val isLiked: Boolean = false,
    val parentId: String? = null,
    val isReply: Boolean = false,
    val canDelete: Boolean = false
)

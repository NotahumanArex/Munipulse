package my.n.munipulse.models

data class CommentItem(
    val id: String,
    val authorName: String,
    val authorInitials: String,
    val text: String,
    val timeLabel: String,
    val isOfficial: Boolean = false,
    val likes: Int = 0,
    val isLiked: Boolean = false
)

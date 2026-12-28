package my.n.munipulse.data.model

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class Post(
    @DocumentId
    var postId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "",
    val location: String = "",
    val imageUrl: String = "",
    val userId: String = "",
    val status: String = "Pending",
    @ServerTimestamp val timestamp: Date? = null,
    val adminReply: String? = null,
    val likeCount: Long = 0,
    val likedBy: List<String> = emptyList(),
    val followers: List<String> = emptyList(),
    val isAnonymous: Boolean = false
)

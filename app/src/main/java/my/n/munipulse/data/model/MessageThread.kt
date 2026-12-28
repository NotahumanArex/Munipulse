package my.n.munipulse.data.model

data class MessageThread(
    val threadId: String = "",
    val senderName: String = "",
    val senderRole: String = "citizen", // citizen, official, admin
    val lastMessage: String = "",
    val timestamp: String = "",
    val unreadCount: Int = 0
)
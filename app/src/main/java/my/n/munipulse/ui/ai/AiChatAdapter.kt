package my.n.munipulse.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import my.n.munipulse.R
import my.n.munipulse.data.model.ChatMessage

class AiChatAdapter : ListAdapter<ChatMessage, AiChatAdapter.MessageViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat_message, parent, false)
        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val userBubble: View = itemView.findViewById(R.id.layout_user_bubble)
        private val tvUserMessage: TextView = itemView.findViewById(R.id.tv_user_message)
        private val aiBubble: View = itemView.findViewById(R.id.layout_ai_bubble)
        private val tvAiMessage: TextView = itemView.findViewById(R.id.tv_ai_message)

        fun bind(message: ChatMessage) {
            if (message.isUser) {
                userBubble.visibility = View.VISIBLE
                aiBubble.visibility = View.GONE
                tvUserMessage.text = message.text
                userBubble.setOnLongClickListener { copyText(itemView.context, message.text) }
            } else {
                aiBubble.visibility = View.VISIBLE
                userBubble.visibility = View.GONE
                tvAiMessage.text = message.text
                aiBubble.setOnLongClickListener { copyText(itemView.context, message.text) }
            }
        }

        private fun copyText(context: Context, text: String): Boolean {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("MuniPulse AI", text))
            Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
            return true
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<ChatMessage>() {
        override fun areItemsTheSame(oldItem: ChatMessage, newItem: ChatMessage): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ChatMessage, newItem: ChatMessage): Boolean =
            oldItem == newItem
    }
}
package my.n.munipulse.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import my.n.munipulse.data.model.ChatMessage
import my.n.munipulse.data.repository.AiAssistantRepository
import java.util.UUID

data class AiAssistantUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val isGeminiLive: Boolean = false
)

class AiAssistantViewModel(
    private val repository: AiAssistantRepository = AiAssistantRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AiAssistantUiState(isGeminiLive = repository.isGeminiConfigured)
    )
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isGenerating) return

        val userMsg = ChatMessage(id = UUID.randomUUID().toString(), text = text, isUser = true)
        val updatedHistory = _uiState.value.messages + userMsg
        _uiState.update {
            it.copy(
                messages = updatedHistory,
                isGenerating = true
            )
        }

        viewModelScope.launch {
            val reply = repository.generateReply(text, updatedHistory)
            val aiMsg = ChatMessage(id = UUID.randomUUID().toString(), text = reply, isUser = false)
            _uiState.update {
                it.copy(
                    messages = it.messages + aiMsg,
                    isGenerating = false
                )
            }
        }
    }

    fun clearConversation() {
        _uiState.value = AiAssistantUiState(isGeminiLive = repository.isGeminiConfigured)
    }
}

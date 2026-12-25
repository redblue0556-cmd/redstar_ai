package com.redstar.ai.feature.chat

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.data.local.MessageEntity
import com.redstar.ai.data.local.PreferencesManager
import com.redstar.ai.data.repository.ChatRepository
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.domain.model.ModelCatalog
import com.redstar.ai.domain.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val conversationId: String? = null,
    val conversationTitle: String = "Percakapan Baru",
    val mode: AssistantMode = AssistantMode.CHAT,
    val modelId: String = ModelCatalog.DEFAULT_MODEL_ID,
    val messages: List<MessageEntity> = emptyList(),
    val streamingText: String? = null,
    val isGenerating: Boolean = false,
    val error: String? = null,
    val followUps: List<String> = emptyList(),
    val attachedBitmap: Bitmap? = null,
    val lastUserPrompt: String = ""
)

class ChatViewModel(
    private val ownerId: String,
    private val aiEngine: RedStarAiEngine,
    private val chatRepository: ChatRepository,
    private val preferences: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private var generationJob: Job? = null
    private var currentLanguage = "Indonesia"

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collectLatest { s ->
                currentLanguage = s.language
                if (_uiState.value.conversationId == null) {
                    _uiState.update { it.copy(modelId = s.preferredModelId) }
                }
            }
        }
    }

    fun startNewConversation(mode: AssistantMode = AssistantMode.CHAT) {
        stopGeneration()
        observeJob?.cancel()
        _uiState.update {
            ChatUiState(
                mode = mode,
                modelId = it.modelId
            )
        }
    }

    fun openConversation(conversationId: String, title: String, mode: AssistantMode, modelId: String) {
        stopGeneration()
        observeJob?.cancel()
        _uiState.update {
            ChatUiState(
                conversationId = conversationId,
                conversationTitle = title,
                mode = mode,
                modelId = modelId
            )
        }
        observeJob = viewModelScope.launch {
            chatRepository.observeMessages(conversationId).collectLatest { list ->
                _uiState.update { it.copy(messages = list) }
            }
        }
    }

    fun selectModel(modelId: String) {
        val spec = ModelCatalog.findById(modelId)
        _uiState.update { it.copy(modelId = spec.id) }
        viewModelScope.launch { preferences.setPreferredModel(spec.id) }
    }

    fun selectMode(mode: AssistantMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun attachBitmap(bitmap: Bitmap?) {
        _uiState.update { it.copy(attachedBitmap = bitmap) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun sendMessage(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return
        val stateSnapshot = _uiState.value
        val bitmap = stateSnapshot.attachedBitmap

        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isGenerating = true, error = null, streamingText = "", followUps = emptyList(), lastUserPrompt = prompt)
            }
            try {
                if (!chatRepository.checkAndConsumeGuestQuota(ownerId)) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = null,
                            error = "Batas mode tamu tercapai (${UserSettings.DAILY_GUEST_LIMIT} pesan/hari). Masuk dengan Google untuk akses tanpa batas tamu."
                        )
                    }
                    return@launch
                }

                val isFirst = stateSnapshot.conversationId == null
                val title = if (isFirst) prompt.take(48) else stateSnapshot.conversationTitle
                val conv = chatRepository.createOrUpdateConversation(
                    existingId = stateSnapshot.conversationId,
                    ownerId = ownerId,
                    title = title,
                    modelId = stateSnapshot.modelId,
                    mode = stateSnapshot.mode.id,
                    messageCount = stateSnapshot.messages.size + 1,
                    lastPreview = prompt
                )
                if (isFirst) {
                    _uiState.update { it.copy(conversationId = conv.id, conversationTitle = conv.title) }
                    observeJob?.cancel()
                    observeJob = viewModelScope.launch {
                        chatRepository.observeMessages(conv.id).collectLatest { list ->
                            _uiState.update { it.copy(messages = list) }
                        }
                    }
                }

                val historyPairs = stateSnapshot.messages.takeLast(16).map { it.role to it.content }
                chatRepository.saveMessage(
                    ownerId = ownerId,
                    conversationId = conv.id,
                    role = "user",
                    content = prompt,
                    modelId = stateSnapshot.modelId,
                    hasAttachment = bitmap != null
                )
                _uiState.update { it.copy(attachedBitmap = null) }

                var finalReply = ""
                aiEngine.streamChat(
                    modelId = stateSnapshot.modelId,
                    mode = stateSnapshot.mode,
                    historyPairs = historyPairs,
                    userMessage = prompt,
                    imageBitmap = bitmap,
                    language = currentLanguage
                ).collect { chunk ->
                    finalReply = chunk
                    _uiState.update { it.copy(streamingText = chunk) }
                }

                if (finalReply.isNotBlank()) {
                    chatRepository.saveMessage(
                        ownerId = ownerId,
                        conversationId = conv.id,
                        role = "model",
                        content = finalReply,
                        modelId = stateSnapshot.modelId
                    )
                    chatRepository.createOrUpdateConversation(
                        existingId = conv.id,
                        ownerId = ownerId,
                        title = conv.title,
                        modelId = stateSnapshot.modelId,
                        mode = stateSnapshot.mode.id,
                        messageCount = historyPairs.size + 2,
                        lastPreview = finalReply.take(180)
                    )
                    val suggestions = aiEngine.generateFollowUps(prompt, finalReply)
                    _uiState.update {
                        it.copy(isGenerating = false, streamingText = null, followUps = suggestions)
                    }
                } else {
                    _uiState.update {
                        it.copy(isGenerating = false, streamingText = null, error = "Respons AI kosong.")
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false, streamingText = null) }
                throw e
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Chat inference failed", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = null,
                        error = ErrorMapper.toUserMessage(e)
                    )
                }
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isGenerating = false, streamingText = null) }
    }

    fun regenerateLast() {
        val state = _uiState.value
        val lastUser = state.messages.lastOrNull { it.role == "user" }?.content ?: state.lastUserPrompt
        if (lastUser.isBlank()) return
        viewModelScope.launch {
            val convId = state.conversationId
            val lastModelMsg = state.messages.lastOrNull()
            if (convId != null && lastModelMsg != null && lastModelMsg.role == "model") {
                chatRepository.deleteMessage(ownerId, convId, lastModelMsg.id)
            }
            sendMessage(lastUser)
        }
    }

    fun editMessage(message: MessageEntity, newContent: String) {
        val convId = _uiState.value.conversationId ?: return
        val trimmed = newContent.trim().ifBlank { return }
        viewModelScope.launch {
            chatRepository.editMessage(ownerId, convId, message.id, trimmed)
        }
    }

    fun deleteMessage(message: MessageEntity) {
        val convId = _uiState.value.conversationId ?: return
        viewModelScope.launch {
            chatRepository.deleteMessage(ownerId, convId, message.id)
        }
    }
}

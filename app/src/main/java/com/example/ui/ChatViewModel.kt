package com.example.ui

import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProvider
import com.example.ai.GeminiProvider
import com.example.ai.OpenAiProvider
import com.example.data.ConversationEntity
import com.example.data.LyraRepository
import com.example.data.MessageEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class ChatViewModel(
    application: Application,
    private val repository: LyraRepository
) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val context = application.applicationContext

    // --- Providers ---
    private val geminiProvider = GeminiProvider()
    private val openAiProvider = OpenAiProvider(context)

    // --- State variables ---
    private val _activeConversation = MutableStateFlow<ConversationEntity?>(null)
    val activeConversation: StateFlow<ConversationEntity?> = _activeConversation.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _selectedModel = MutableStateFlow("Gemini 2.5 Flash")
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    private val _isVoiceOutputEnabled = MutableStateFlow(false)
    val isVoiceOutputEnabled: StateFlow<Boolean> = _isVoiceOutputEnabled.asStateFlow()

    // --- TTS Engine ---
    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false

    // --- Jobs ---
    private var streamJob: Job? = null
    private var messagesCollectJob: Job? = null

    val conversations: StateFlow<List<ConversationEntity>> = repository.allConversations
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        tts = TextToSpeech(context, this)
        // Sync conversations from cloud server
        viewModelScope.launch {
            repository.syncConversations()
        }
        // Automatically activate first conversation if available
        viewModelScope.launch {
            conversations.collectLatest { list ->
                if (list.isNotEmpty() && _activeConversation.value == null) {
                    selectConversation(list.first())
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                isTtsInitialized = true
            }
        }
    }

    fun toggleVoiceOutput() {
        _isVoiceOutputEnabled.value = !_isVoiceOutputEnabled.value
        if (!_isVoiceOutputEnabled.value) {
            tts?.stop()
        }
    }

    fun selectModel(model: String) {
        _selectedModel.value = model
        val currentConv = _activeConversation.value
        if (currentConv != null) {
            viewModelScope.launch {
                repository.updateConversationModel(currentConv.id, model)
                _activeConversation.value = currentConv.copy(selectedModel = model)
            }
        }
    }

    fun selectConversation(conversation: ConversationEntity) {
        _activeConversation.value = conversation
        _selectedModel.value = conversation.selectedModel
        
        // Collect messages for this specific conversation
        messagesCollectJob?.cancel()
        messagesCollectJob = viewModelScope.launch {
            repository.getMessagesForConversation(conversation.id).collectLatest { list ->
                _messages.value = list
            }
        }
    }

    fun createNewConversation(title: String = "New Conversation") {
        viewModelScope.launch {
            val newConv = ConversationEntity(
                title = title,
                selectedModel = _selectedModel.value
            )
            repository.insertConversation(newConv)
            selectConversation(newConv)
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_activeConversation.value?.id == id) {
                _activeConversation.value = null
                _messages.value = emptyList()
            }
        }
    }

    fun toggleConversationPin(conversation: ConversationEntity) {
        viewModelScope.launch {
            val updatedPinned = !conversation.isPinned
            repository.updateConversationPin(conversation.id, updatedPinned)
            if (_activeConversation.value?.id == conversation.id) {
                _activeConversation.value = _activeConversation.value?.copy(isPinned = updatedPinned)
            }
        }
    }

    fun sendMessage(
        content: String,
        fileAttachment: String? = null,
        voiceAttachment: String? = null,
        voiceDuration: Int = 0
    ) {
        if (content.isBlank() && fileAttachment == null && voiceAttachment == null) return

        val conv = _activeConversation.value ?: run {
            // Create a conversation on the fly
            val titleText = if (content.isNotBlank()) content.take(20) else (fileAttachment ?: "Voice Memo")
            val newConv = ConversationEntity(title = titleText, selectedModel = _selectedModel.value)
            viewModelScope.launch {
                repository.insertConversation(newConv)
                _activeConversation.value = newConv
                sendMessage(content, fileAttachment, voiceAttachment, voiceDuration)
            }
            return
        }

        viewModelScope.launch {
            // 1. Insert User Message
            val userMsg = MessageEntity(
                conversationId = conv.id,
                groupId = null,
                senderId = "user",
                senderName = "You",
                content = content,
                fileAttachment = fileAttachment,
                voiceAttachment = voiceAttachment,
                voiceDuration = voiceDuration
            )
            repository.insertMessage(userMsg)

            // 2. Insert AI placeholder message
            val aiMsgId = UUID.randomUUID().toString()
            val aiMsgPlaceholder = MessageEntity(
                id = aiMsgId,
                conversationId = conv.id,
                groupId = null,
                senderId = "lyra",
                senderName = "Lyra (AI)",
                content = "",
                isPending = true
            )
            repository.insertMessage(aiMsgPlaceholder)
            _isGenerating.value = true

            // 3. Select Provider
            val provider: AiProvider = if (_selectedModel.value.contains("Gemini")) {
                geminiProvider
            } else {
                openAiProvider
            }

            // 4. Stream response
            streamJob?.cancel()
            var responseAccumulator = ""
            
            streamJob = viewModelScope.launch {
                val history = _messages.value.filter { it.id != aiMsgId }
                provider.generateResponseStream(
                    prompt = content,
                    history = history,
                    modelName = _selectedModel.value,
                    systemInstruction = "You are Lyra, a brilliant software collaborator, startup advisor, and coding mentor. Answer thoughtfully, use markdown formatting and code syntax blocks when relevant."
                ).collect { chunk ->
                    responseAccumulator += chunk
                    // Update current message in Room database
                    repository.insertMessage(
                        aiMsgPlaceholder.copy(
                            content = responseAccumulator,
                            isPending = false
                        )
                    )
                }
                
                _isGenerating.value = false
                
                // Read response if Voice Output is enabled
                if (_isVoiceOutputEnabled.value && isTtsInitialized && responseAccumulator.isNotEmpty()) {
                    tts?.speak(responseAccumulator.take(500), TextToSpeech.QUEUE_FLUSH, null, "lyra_speech")
                }
            }
        }
    }

    fun editMessage(messageId: String, newContent: String) {
        viewModelScope.launch {
            val msg = _messages.value.find { it.id == messageId } ?: return@launch
            if (msg.senderId == "user") {
                // Update user message content
                repository.insertMessage(msg.copy(content = newContent))
                // Regenerate answer starting from this message index
                regenerateResponseAfter(messageId)
            }
        }
    }

    fun addReaction(messageId: String, emoji: String) {
        viewModelScope.launch {
            val msg = _messages.value.find { it.id == messageId } ?: return@launch
            val currentReactions = msg.reactions
            val newReactions = if (currentReactions.isEmpty()) {
                emoji
            } else if (currentReactions.contains(emoji)) {
                currentReactions
            } else {
                "$currentReactions,$emoji"
            }
            repository.insertMessage(msg.copy(reactions = newReactions))
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(messageId)
        }
    }

    fun regenerateResponse() {
        val lastUserMsg = _messages.value.lastOrNull { it.senderId == "user" } ?: return
        regenerateResponseAfter(lastUserMsg.id)
    }

    private fun regenerateResponseAfter(userMsgId: String) {
        val conv = _activeConversation.value ?: return
        viewModelScope.launch {
            // Find index of user message and delete all messages after it
            val list = _messages.value
            val userMsgIndex = list.indexOfFirst { it.id == userMsgId }
            if (userMsgIndex != -1) {
                // Delete trailing AI answers
                for (i in (userMsgIndex + 1) until list.size) {
                    repository.deleteMessage(list[i].id)
                }

                // Trigger generation
                val userMsg = list[userMsgIndex]
                val previousHistory = list.subList(0, userMsgIndex)

                // Insert new AI placeholder
                val aiMsgId = UUID.randomUUID().toString()
                val aiMsgPlaceholder = MessageEntity(
                    id = aiMsgId,
                    conversationId = conv.id,
                    groupId = null,
                    senderId = "lyra",
                    senderName = "Lyra (AI)",
                    content = "",
                    isPending = true
                )
                repository.insertMessage(aiMsgPlaceholder)
                _isGenerating.value = true

                val provider: AiProvider = if (_selectedModel.value.contains("Gemini")) {
                    geminiProvider
                } else {
                    openAiProvider
                }

                streamJob?.cancel()
                var responseAccumulator = ""
                
                streamJob = viewModelScope.launch {
                    provider.generateResponseStream(
                        prompt = userMsg.content,
                        history = previousHistory,
                        modelName = _selectedModel.value,
                        systemInstruction = "You are Lyra, a brilliant software collaborator, startup advisor, and coding mentor. Answer thoughtfully."
                    ).collect { chunk ->
                        responseAccumulator += chunk
                        repository.insertMessage(
                            aiMsgPlaceholder.copy(
                                content = responseAccumulator,
                                isPending = false
                            )
                        )
                    }
                    _isGenerating.value = false
                    
                    if (_isVoiceOutputEnabled.value && isTtsInitialized) {
                        tts?.speak(responseAccumulator.take(500), TextToSpeech.QUEUE_FLUSH, null, "lyra_speech")
                    }
                }
            }
        }
    }

    fun saveOpenAiKey(key: String) {
        context.getSharedPreferences("lyra_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("openai_api_key", key)
            .apply()
    }

    fun getSavedOpenAiKey(): String {
        return context.getSharedPreferences("lyra_prefs", Context.MODE_PRIVATE)
            .getString("openai_api_key", "") ?: ""
    }

    override fun onCleared() {
        super.onCleared()
        tts?.shutdown()
        streamJob?.cancel()
        messagesCollectJob?.cancel()
    }
}

package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.FIREBASE_MISSING_CHAT_NOTICE
import com.example.R
import com.example.isFirebaseConfigured
import com.example.isFirebaseNotInitializedError
import com.example.data.ai.AstraOpusAiEngine
import com.example.data.ai.FileInspector
import com.example.data.ai.FusionStreamEvent
import com.example.data.ai.ImageUtils
import com.example.data.ai.NetworkMonitor
import com.example.data.ai.OfflineUtilityEngine
import com.example.data.local.ChatRepository
import com.example.data.local.PreferencesRepository
import com.example.data.model.AppPreferences
import com.example.data.model.ChatMessageUi
import com.example.data.model.ConversationSummary
import com.example.data.model.DocumentAttachment
import com.example.data.model.EngineMode
import com.example.data.model.FusionStage
import com.example.data.model.PluginItem
import com.example.data.model.TaskFocus
import com.example.data.model.ThemePreference
import com.example.data.model.ThinkingDepth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

data class MainUiState(
    val activeConversationId: Long? = null,
    val selectedMode: EngineMode = EngineMode.FUSION,
    val inputText: String = "",
    val attachedImageUri: String? = null,
    val attachedDocument: DocumentAttachment? = null,
    val searchQuery: String = "",
    val messages: List<ChatMessageUi> = emptyList(),
    val conversations: List<ConversationSummary> = emptyList(),
    val plugins: List<PluginItem> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val isGenerating: Boolean = false,
    val generationStartMs: Long = 0L,
    val streamingDraft: ChatMessageUi? = null,
    val errorMessage: String? = null,
    val isSettingsOpen: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val appContext: Context,
    private val chatRepository: ChatRepository,
    private val preferencesRepository: PreferencesRepository,
    private val aiEngine: AstraOpusAiEngine
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    private val _selectedMode = MutableStateFlow(EngineMode.FUSION)
    private val _inputText = MutableStateFlow("")
    private val _attachedImageUri = MutableStateFlow<String?>(null)
    private val _attachedDocument = MutableStateFlow<DocumentAttachment?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _streamingDraft = MutableStateFlow<ChatMessageUi?>(null)
    private val _isGenerating = MutableStateFlow(false)
    private val _generationStartMs = MutableStateFlow(0L)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isSettingsOpen = MutableStateFlow(false)

    private var generationJob: Job? = null
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedImageUri: String? = null
    private var lastSubmittedDocument: DocumentAttachment? = null
    private var lastSubmittedMode: EngineMode = EngineMode.FUSION

    private val conversationsFlow = _searchQuery
        .flatMapLatest { query -> chatRepository.observeConversations(query) }

    private val messagesFlow = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else chatRepository.observeMessages(id)
        }

    private data class DraftState(
        val input: String,
        val imageUri: String?,
        val document: DocumentAttachment?,
        val searchQuery: String,
        val mode: EngineMode,
        val settingsOpen: Boolean
    )

    private val draftControlsFlow = combine(
        _inputText,
        _attachedImageUri,
        _attachedDocument,
        _searchQuery,
        _selectedMode
    ) { input, imageUri, doc, search, mode ->
        DraftState(input, imageUri, doc, search, mode, false)
    }.combine(_isSettingsOpen) { draft, settingsOpen ->
        draft.copy(settingsOpen = settingsOpen)
    }

    private data class RuntimeState(
        val isGenerating: Boolean,
        val generationStartMs: Long,
        val streamingDraft: ChatMessageUi?,
        val errorMessage: String?,
        val activeConversationId: Long?
    )

    private val runtimeFlow = combine(
        _isGenerating,
        _generationStartMs,
        _streamingDraft,
        _errorMessage,
        _activeConversationId
    ) { generating, startMs, draft, error, activeId ->
        RuntimeState(generating, startMs, draft, error, activeId)
    }

    private val metaAndPluginsFlow = combine(
        conversationsFlow,
        chatRepository.observePlugins(),
        preferencesRepository.preferencesFlow
    ) { convs, plugins, prefs ->
        Triple(convs, plugins, prefs)
    }

    val uiState: StateFlow<MainUiState> = combine(
        messagesFlow,
        metaAndPluginsFlow,
        draftControlsFlow,
        runtimeFlow
    ) { savedMessages, meta, controls, runtime ->
        val (conversations, plugins, prefs) = meta
        val displayMessages = if (runtime.streamingDraft != null &&
            runtime.streamingDraft.conversationId == runtime.activeConversationId
        ) {
            savedMessages + runtime.streamingDraft
        } else {
            savedMessages
        }
        MainUiState(
            activeConversationId = runtime.activeConversationId,
            selectedMode = controls.mode,
            inputText = controls.input,
            attachedImageUri = controls.imageUri,
            attachedDocument = controls.document,
            searchQuery = controls.searchQuery,
            messages = displayMessages,
            conversations = conversations,
            plugins = plugins,
            preferences = prefs,
            isGenerating = runtime.isGenerating,
            generationStartMs = runtime.generationStartMs,
            streamingDraft = runtime.streamingDraft,
            errorMessage = runtime.errorMessage,
            isSettingsOpen = controls.settingsOpen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            chatRepository.ensureBuiltInPluginsSeeded()
        }
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                if (_activeConversationId.value == null && !_isGenerating.value) {
                    _selectedMode.value = prefs.defaultMode
                }
            }
        }
    }

    fun onInputChanged(text: String) {
        _inputText.value = text
    }

    fun onModeSelected(mode: EngineMode) {
        _selectedMode.value = mode
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun setSettingsOpen(open: Boolean) {
        _isSettingsOpen.value = open
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _inputText.value = ""
        _attachedImageUri.value = null
        _attachedDocument.value = null
        _errorMessage.value = null
        _selectedMode.value = uiState.value.preferences.defaultMode
    }

    fun selectConversation(conversationId: Long) {
        if (conversationId == _activeConversationId.value) return
        stopGeneration()
        _activeConversationId.value = conversationId
        _errorMessage.value = null
        val match = uiState.value.conversations.firstOrNull { it.id == conversationId }
        if (match != null) {
            _selectedMode.value = match.lastMode
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            if (conversationId == _activeConversationId.value) {
                stopGeneration()
                _activeConversationId.value = null
            }
            chatRepository.deleteConversation(conversationId)
        }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            val savedPath = ImageUtils.persistAndScaleImage(appContext, uri)
            if (savedPath != null) {
                _attachedImageUri.value = savedPath
            } else {
                _errorMessage.value = appContext.getString(R.string.error_image_load)
            }
        }
    }

    fun removeAttachedImage() {
        _attachedImageUri.value = null
    }

    fun attachDocument(uri: Uri) {
        viewModelScope.launch {
            val result = FileInspector.inspectSelectedFile(appContext, uri)
            result.onSuccess { attachment ->
                if (attachment.isImage) {
                    _attachedImageUri.value = attachment.uriString
                } else {
                    _attachedDocument.value = attachment
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: appContext.getString(R.string.error_file_load)
            }
        }
    }

    fun removeAttachedDocument() {
        _attachedDocument.value = null
    }

    fun appendVoiceText(spoken: String) {
        if (spoken.isBlank()) return
        _inputText.update { current ->
            if (current.isBlank()) spoken.trim() else "$current ${spoken.trim()}"
        }
    }

    fun showErrorMessage(message: String) {
        _errorMessage.value = message
    }

    // --- Plugin CRUD ---

    fun togglePlugin(pluginId: Long, enabled: Boolean) {
        viewModelScope.launch {
            chatRepository.togglePlugin(pluginId, enabled)
        }
    }

    fun createCustomPlugin(name: String, description: String, category: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        viewModelScope.launch {
            chatRepository.createCustomPlugin(name, description, category, instruction)
        }
    }

    fun updateCustomPlugin(plugin: PluginItem, name: String, description: String, category: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        viewModelScope.launch {
            chatRepository.updateCustomPlugin(plugin.id, name, description, category, instruction, plugin.isEnabled)
        }
    }

    fun deleteCustomPlugin(pluginId: Long) {
        viewModelScope.launch {
            chatRepository.deleteCustomPlugin(pluginId)
        }
    }

    // --- Settings ---

    fun updateDefaultMode(mode: EngineMode) {
        viewModelScope.launch {
            preferencesRepository.setDefaultMode(mode)
            _selectedMode.value = mode
        }
    }

    fun updateThinkingDepth(depth: ThinkingDepth) {
        viewModelScope.launch {
            preferencesRepository.setThinkingDepth(depth)
        }
    }

    fun updateTaskFocus(focus: TaskFocus) {
        viewModelScope.launch {
            preferencesRepository.setTaskFocus(focus)
        }
    }

    fun updateThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(theme)
        }
    }

    fun updateShowReasoningByDefault(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowReasoningByDefault(show)
        }
    }

    fun updateWebSearchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWebSearchEnabled(enabled)
        }
    }

    fun updateAutoFixCodeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoFixCodeEnabled(enabled)
        }
    }

    fun updateOfflineModeOnly(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOfflineModeOnly(enabled)
        }
    }

    fun openToolResultInChat(userPrompt: String, assistantReply: String) {
        viewModelScope.launch {
            stopGeneration()
            val mode = uiState.value.preferences.defaultMode
            val newId = chatRepository.createConversation(
                title = userPrompt.take(40).ifBlank { "Hasil Alat AI" },
                mode = mode,
                preview = assistantReply.take(100)
            )
            chatRepository.saveMessage(
                conversationId = newId,
                isUser = true,
                content = userPrompt,
                mode = mode
            )
            chatRepository.saveMessage(
                conversationId = newId,
                isUser = false,
                content = assistantReply,
                mode = mode
            )
            _activeConversationId.value = newId
            _selectedMode.value = mode
        }
    }

    fun requestFixFile(fileName: String, code: String) {
        if (_isGenerating.value) return
        val hint = FileInspector.detectQuickSyntaxIssues("```file:$fileName\n$code\n```").joinToString("; ")
        val fixPrompt = buildString {
            append("Cek & perbaiki semua potensi error pada file `$fileName`.")
            if (hint.isNotBlank()) append(" Catatan cek cepat: $hint.")
            append("\nBerikan file versi sudah diperbaiki dengan format ```file:$fileName.\n\n")
            append("```file:$fileName\n$code\n```")
        }
        _inputText.value = fixPrompt
        sendMessage()
    }

    fun editAndResendMessage(userMessage: ChatMessageUi, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty() || _isGenerating.value || !userMessage.isUser) return
        val conversationId = userMessage.conversationId
        val depth = uiState.value.preferences.thinkingDepth
        val mode = _selectedMode.value
        _errorMessage.value = null

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val allMessages = chatRepository.getMessagesOnce(conversationId)
                val targetIndex = allMessages.indexOfFirst { it.id == userMessage.id }
                if (targetIndex < 0) return@launch
                val priorHistory = allMessages.subList(0, targetIndex)
                chatRepository.deleteMessagesFrom(conversationId, userMessage.id)

                chatRepository.saveMessage(
                    conversationId = conversationId,
                    isUser = true,
                    content = cleaned,
                    mode = mode,
                    imageUri = userMessage.imageUri,
                    attachmentName = userMessage.attachmentName
                )
                chatRepository.updateMeta(conversationId, mode, cleaned)

                lastSubmittedPrompt = cleaned
                lastSubmittedImageUri = userMessage.imageUri
                lastSubmittedDocument = null
                lastSubmittedMode = mode

                runAiGeneration(
                    conversationId = conversationId,
                    prompt = cleaned,
                    history = priorHistory,
                    imageUri = userMessage.imageUri,
                    document = null,
                    mode = mode,
                    depth = depth
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _streamingDraft.value = null
                _isGenerating.value = false
                _generationStartMs.value = 0L
            }
        }
    }

    fun sendStarterPrompt(prompt: String, suggestedMode: EngineMode) {
        _selectedMode.value = suggestedMode
        _inputText.value = prompt
        sendMessage()
    }

    fun sendMessage() {
        if (_isGenerating.value) return
        val trimmedPrompt = _inputText.value.trim()
        val imageUri = _attachedImageUri.value
        val doc = _attachedDocument.value
        if (trimmedPrompt.isEmpty() && imageUri == null && doc == null) return

        val mode = _selectedMode.value
        val depth = uiState.value.preferences.thinkingDepth

        _inputText.value = ""
        _attachedImageUri.value = null
        _attachedDocument.value = null
        _errorMessage.value = null

        val effectivePrompt = when {
            doc != null && doc.isArchive -> {
                val question = trimmedPrompt.ifBlank { "Bongkar dan jelaskan isi arsip ini secara detail, termasuk error/konflik bila ada." }
                "$question\n\n---\n${doc.textContent}"
            }
            doc != null && !doc.isPdf && doc.textContent.isNotBlank() -> {
                val question = trimmedPrompt.ifBlank { "Ringkas dan jelaskan isi file ini secara mendalam." }
                "$question\n\n---\nIsi File (${doc.displayName}):\n```\n${doc.textContent}\n```"
            }
            trimmedPrompt.isBlank() && doc != null -> "Analisis dokumen (${doc.displayName}) ini secara mendalam dan jelas."
            else -> trimmedPrompt
        }

        lastSubmittedPrompt = effectivePrompt
        lastSubmittedImageUri = imageUri
        lastSubmittedDocument = doc
        lastSubmittedMode = mode

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val isNewConversation = _activeConversationId.value == null
                val conversationId = _activeConversationId.value ?: run {
                    val snippetTitle = trimmedPrompt.ifBlank { doc?.displayName ?: "Analisis Gambar" }.take(38)
                    val newId = chatRepository.createConversation(
                        title = snippetTitle,
                        mode = mode,
                        preview = trimmedPrompt.ifBlank { doc?.displayName ?: "Gambar terlampir" }
                    )
                    _activeConversationId.value = newId
                    newId
                }

                val history = chatRepository.getMessagesOnce(conversationId)

                chatRepository.saveMessage(
                    conversationId = conversationId,
                    isUser = true,
                    content = trimmedPrompt.ifBlank {
                        doc?.let {
                            if (it.isArchive) "Bongkar arsip: ${it.displayName} (${it.archiveEntriesCount} file)"
                            else "Analisis file: ${it.displayName}"
                        } ?: "Analisis gambar ini."
                    },
                    mode = mode,
                    imageUri = imageUri,
                    attachmentName = doc?.let {
                        val sizeText = if (it.sizeBytes > 0L) " • ${FileInspector.formatSize(it.sizeBytes)}" else ""
                        "${it.displayName}$sizeText"
                    }
                )
                chatRepository.updateMeta(
                    conversationId = conversationId,
                    mode = mode,
                    preview = trimmedPrompt.ifBlank { doc?.displayName ?: "Gambar terlampir" }
                )

                if (isNewConversation && trimmedPrompt.isNotBlank() &&
                    !uiState.value.preferences.offlineModeOnly &&
                    NetworkMonitor.isOnline(appContext) &&
                    isFirebaseConfigured(appContext)
                ) {
                    launch {
                        val generatedTitle = aiEngine.suggestTitle(trimmedPrompt)
                        if (!generatedTitle.isNullOrBlank()) {
                            chatRepository.updateTitle(conversationId, generatedTitle)
                        }
                    }
                }

                runAiGeneration(
                    conversationId = conversationId,
                    prompt = effectivePrompt,
                    history = history,
                    imageUri = imageUri,
                    document = doc,
                    mode = mode,
                    depth = depth
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _streamingDraft.value = null
                _isGenerating.value = false
                _generationStartMs.value = 0L
            }
        }
    }

    fun regenerateMessage(assistantMessage: ChatMessageUi, newMode: EngineMode) {
        if (_isGenerating.value || assistantMessage.isUser) return
        val conversationId = assistantMessage.conversationId
        val depth = uiState.value.preferences.thinkingDepth
        _selectedMode.value = newMode
        _errorMessage.value = null

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val allMessages = chatRepository.getMessagesOnce(conversationId)
                val targetIndex = allMessages.indexOfFirst { it.id == assistantMessage.id }
                if (targetIndex <= 0) return@launch

                val userMessage = allMessages.subList(0, targetIndex).lastOrNull { it.isUser } ?: return@launch
                val priorHistory = allMessages.subList(0, allMessages.indexOf(userMessage))

                chatRepository.deleteMessagesFrom(conversationId, assistantMessage.id)

                lastSubmittedPrompt = userMessage.content
                lastSubmittedImageUri = userMessage.imageUri
                lastSubmittedDocument = null
                lastSubmittedMode = newMode

                runAiGeneration(
                    conversationId = conversationId,
                    prompt = userMessage.content,
                    history = priorHistory,
                    imageUri = userMessage.imageUri,
                    document = null,
                    mode = newMode,
                    depth = depth
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _streamingDraft.value = null
                _isGenerating.value = false
                _generationStartMs.value = 0L
            }
        }
    }

    fun retryLastRequest() {
        val activeId = _activeConversationId.value ?: return
        if (_isGenerating.value) return
        if (lastSubmittedPrompt.isBlank() && lastSubmittedImageUri == null && lastSubmittedDocument == null) return

        val depth = uiState.value.preferences.thinkingDepth
        _errorMessage.value = null

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val allMessages = chatRepository.getMessagesOnce(activeId)
                val history = if (allMessages.lastOrNull()?.isUser == true) {
                    allMessages.dropLast(1)
                } else {
                    allMessages
                }
                runAiGeneration(
                    conversationId = activeId,
                    prompt = lastSubmittedPrompt,
                    history = history,
                    imageUri = lastSubmittedImageUri,
                    document = lastSubmittedDocument,
                    mode = lastSubmittedMode,
                    depth = depth
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _streamingDraft.value = null
                _isGenerating.value = false
                _generationStartMs.value = 0L
            }
        }
    }

    fun stopGeneration() {
        val draft = _streamingDraft.value
        val startMs = _generationStartMs.value
        val elapsed = if (startMs > 0L) (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L) else 0L
        generationJob?.cancel()
        generationJob = null
        if (draft != null && draft.content.isNotBlank()) {
            viewModelScope.launch {
                chatRepository.saveMessage(
                    conversationId = draft.conversationId,
                    isUser = false,
                    content = draft.content,
                    mode = draft.mode,
                    astraThought = draft.astraThought,
                    opusThought = draft.opusThought,
                    auditThought = draft.auditThought,
                    durationMs = elapsed,
                    usedFallbackModel = draft.usedFallbackModel
                )
                chatRepository.updateMeta(draft.conversationId, draft.mode, draft.content)
            }
        }
        _streamingDraft.value = null
        _isGenerating.value = false
        _generationStartMs.value = 0L
    }

    private suspend fun runAiGeneration(
        conversationId: Long,
        prompt: String,
        history: List<ChatMessageUi>,
        imageUri: String?,
        document: DocumentAttachment?,
        mode: EngineMode,
        depth: ThinkingDepth
    ) {
        val bitmap = ImageUtils.loadBitmapFromUri(appContext, imageUri)
        val pdfBytes = if (document?.isPdf == true) {
            ImageUtils.readPdfBytes(appContext, document.uriString)
        } else {
            null
        }
        val prefs = uiState.value.preferences
        val enabledPlugins = chatRepository.getEnabledPluginsOnce()
        val startMs = SystemClock.elapsedRealtime()
        _generationStartMs.value = startMs

        val initialStage = when {
            mode == EngineMode.FUSION && depth == ThinkingDepth.DEEP -> FusionStage.PARALLEL_ANALYSIS
            else -> FusionStage.THINKING_SINGLE
        }

        _streamingDraft.value = ChatMessageUi(
            id = -1L,
            conversationId = conversationId,
            isUser = false,
            content = "",
            mode = mode,
            timestamp = System.currentTimeMillis(),
            isStreaming = true,
            activeStage = initialStage
        )

        val isOnline = NetworkMonitor.isOnline(appContext)
        val firebaseReady = isFirebaseConfigured(appContext)
        if (prefs.offlineModeOnly || !isOnline || !firebaseReady) {
            val rawOfflineReply = OfflineUtilityEngine.handleOfflineChat(
                prompt = prompt,
                attachmentSummary = document?.textContent.orEmpty()
            )
            val offlineReply = if (!firebaseReady && isOnline && !prefs.offlineModeOnly) {
                FIREBASE_MISSING_CHAT_NOTICE + rawOfflineReply
            } else {
                rawOfflineReply
            }
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(50L)
            chatRepository.saveMessage(
                conversationId = conversationId,
                isUser = false,
                content = offlineReply,
                mode = mode,
                durationMs = elapsed,
                usedFallbackModel = false
            )
            chatRepository.updateMeta(conversationId, mode, offlineReply)
            bitmap?.recycle()
            return
        }

        try {
            val outcome = if (mode == EngineMode.FUSION) {
                aiEngine.generateFusionStream(
                    prompt = prompt,
                    history = history,
                    image = bitmap,
                    pdfBytes = pdfBytes,
                    depth = depth,
                    focus = prefs.taskFocus,
                    activePlugins = enabledPlugins,
                    webSearchEnabled = prefs.webSearchEnabled,
                    autoFixCodeEnabled = prefs.autoFixCodeEnabled
                ) { event ->
                    when (event) {
                        is FusionStreamEvent.AstraCompleted -> {
                            _streamingDraft.update { it?.copy(astraThought = event.text) }
                        }

                        is FusionStreamEvent.OpusCompleted -> {
                            _streamingDraft.update { it?.copy(opusThought = event.text) }
                        }

                        FusionStreamEvent.CrossAuditStarted -> {
                            _streamingDraft.update { it?.copy(activeStage = FusionStage.CROSS_AUDIT) }
                        }

                        is FusionStreamEvent.CrossAuditCompleted -> {
                            _streamingDraft.update { it?.copy(auditThought = event.text) }
                        }

                        FusionStreamEvent.SynthesisStarted -> {
                            _streamingDraft.update { it?.copy(activeStage = FusionStage.SYNTHESIZING) }
                        }

                        FusionStreamEvent.AutoFixingStarted -> {
                            _streamingDraft.update { it?.copy(activeStage = FusionStage.AUTO_FIXING) }
                        }

                        is FusionStreamEvent.Delta -> {
                            _streamingDraft.update {
                                it?.copy(
                                    content = event.accumulatedText,
                                    usedFallbackModel = event.usedFallback,
                                    activeStage = FusionStage.SYNTHESIZING
                                )
                            }
                        }

                        is FusionStreamEvent.Completed -> Unit
                    }
                }
            } else {
                aiEngine.generateSingleModeStream(
                    mode = mode,
                    prompt = prompt,
                    history = history,
                    image = bitmap,
                    pdfBytes = pdfBytes,
                    depth = depth,
                    focus = prefs.taskFocus,
                    activePlugins = enabledPlugins,
                    webSearchEnabled = prefs.webSearchEnabled,
                    autoFixCodeEnabled = prefs.autoFixCodeEnabled,
                    onAutoFixing = {
                        _streamingDraft.update { it?.copy(activeStage = FusionStage.AUTO_FIXING) }
                    }
                ) { accumulated, usedFallback ->
                    _streamingDraft.update {
                        it?.copy(
                            content = accumulated,
                            usedFallbackModel = usedFallback,
                            activeStage = FusionStage.THINKING_SINGLE
                        )
                    }
                }
            }

            val finalDurationMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(100L)
            chatRepository.saveMessage(
                conversationId = conversationId,
                isUser = false,
                content = outcome.text,
                mode = mode,
                astraThought = outcome.astraThought,
                opusThought = outcome.opusThought,
                auditThought = outcome.auditThought,
                durationMs = finalDurationMs,
                usedFallbackModel = outcome.usedFallback
            )
            chatRepository.updateMeta(conversationId, mode, outcome.text)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out", e)
            _errorMessage.value = appContext.getString(R.string.error_timeout)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firebaseMissing = isFirebaseNotInitializedError(e)
            if (NetworkMonitor.isNetworkFailure(e) || firebaseMissing) {
                Log.w(TAG, "Cloud AI unavailable; falling back to local offline utility engine", e)
                val rawOfflineReply = OfflineUtilityEngine.handleOfflineChat(
                    prompt = prompt,
                    attachmentSummary = document?.textContent.orEmpty()
                )
                val offlineReply = if (firebaseMissing) {
                    FIREBASE_MISSING_CHAT_NOTICE + rawOfflineReply
                } else {
                    rawOfflineReply
                }
                val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(100L)
                chatRepository.saveMessage(
                    conversationId = conversationId,
                    isUser = false,
                    content = offlineReply,
                    mode = mode,
                    durationMs = elapsed,
                    usedFallbackModel = false
                )
                chatRepository.updateMeta(conversationId, mode, offlineReply)
            } else {
                Log.e(TAG, "AI generation failed", e)
                val msg = e.localizedMessage.orEmpty()
                _errorMessage.value = when {
                    msg == "EMPTY_RESPONSE" -> appContext.getString(R.string.error_empty_response)
                    "403" in msg || "app check" in msg.lowercase() ->
                        "${appContext.getString(R.string.error_app_check)} ($msg)"
                    msg.isNotBlank() -> msg
                    else -> appContext.getString(R.string.error_empty_response)
                }
            }
        } finally {
            bitmap?.recycle()
        }
    }

    class Factory(
        private val context: Context,
        private val chatRepository: ChatRepository,
        private val preferencesRepository: PreferencesRepository,
        private val aiEngine: AstraOpusAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(
                appContext = context.applicationContext,
                chatRepository = chatRepository,
                preferencesRepository = preferencesRepository,
                aiEngine = aiEngine
            ) as T
        }
    }
}

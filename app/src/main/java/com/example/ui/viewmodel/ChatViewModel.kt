package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.datastore.SettingsDataStore
import com.example.data.network.ProviderEngine
import com.example.data.repository.BranchInfo
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.domain.model.AIModel
import com.example.domain.model.AppSettings
import com.example.domain.model.Chat
import com.example.domain.model.ChatAttachment
import com.example.domain.model.ChatMessageInput
import com.example.domain.model.ChatParams
import com.example.domain.model.ErrorKind
import com.example.domain.model.LocalRouter
import com.example.domain.model.Message
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStats
import com.example.domain.model.MessageStatus
import com.example.domain.model.Provider
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.Tier
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

data class StreamingUiState(
    val chatId: String,
    val messageId: String,
    val content: String,
    val reasoning: String,
    val startedAt: Long
)

data class SearchMatch(
    val chat: Chat,
    val message: Message
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatRepository: ChatRepository,
    private val providerRepository: ProviderRepository,
    private val settingsDataStore: SettingsDataStore,
    private val engine: ProviderEngine
) : ViewModel() {

    private val activeChatIdFlow = MutableStateFlow<String?>(null)

    val providers: StateFlow<List<Provider>> = providerRepository.providersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val models: StateFlow<List<AIModel>> = providerRepository.modelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val routers: StateFlow<List<LocalRouter>> = providerRepository.routersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val chats: StateFlow<List<Chat>> = chatRepository.chatsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val allMessagesInActiveChat: StateFlow<List<Message>> = activeChatIdFlow
        .flatMapLatest { chatId ->
            if (chatId == null) flowOf(emptyList()) else chatRepository.observeMessages(chatId)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeChat: StateFlow<Chat?> = combine(chats, activeChatIdFlow) { list, id ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeThread: StateFlow<List<Message>> = combine(allMessagesInActiveChat, activeChat) { msgs, chat ->
        chatRepository.resolveActiveThread(msgs, chat)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _draftProviderId = MutableStateFlow<String?>(null)
    private val _draftModelId = MutableStateFlow<String?>(null)
    private val _draftReasoningEffort = MutableStateFlow<ReasoningEffort?>(null)

    private val _streamingState = MutableStateFlow<StreamingUiState?>(null)
    val streamingState: StateFlow<StreamingUiState?> = _streamingState.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<ChatAttachment>> = _pendingAttachments.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchMatch>>(emptyList())
    val searchResults: StateFlow<List<SearchMatch>> = _searchResults.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private var activeStreamJob: Job? = null

    fun setActiveChatId(chatId: String?) {
        activeChatIdFlow.value = chatId
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
    }

    fun setDraftReasoningEffort(effort: ReasoningEffort?) {
        _draftReasoningEffort.value = effort
        val chat = activeChat.value
        if (chat != null) {
            viewModelScope.launch {
                chatRepository.setChatParams(chat.id, chat.params.copy(reasoningEffort = effort))
            }
        }
    }

    fun currentReasoningEffort(): ReasoningEffort? =
        activeChat.value?.params?.reasoningEffort ?: _draftReasoningEffort.value

    fun resolveSelectedTarget(): Pair<Provider?, AIModel?> {
        val allProviders = providers.value.filter { it.enabled }
        val allModels = models.value.filter { it.enabled }
        val chat = activeChat.value
        val curSettings = settings.value

        val targetProviderId = chat?.providerId ?: _draftProviderId.value ?: curSettings.defaultProviderId
        val targetModelId = chat?.modelId ?: _draftModelId.value ?: curSettings.defaultModelId

        val exactModel = allModels.firstOrNull {
            (it.id == targetModelId || it.modelId == targetModelId) &&
                (targetProviderId == null || it.providerId == targetProviderId)
        } ?: allModels.firstOrNull { it.id == targetModelId || it.modelId == targetModelId }

        val model = exactModel ?: allModels.firstOrNull { m ->
            allProviders.any { p -> p.id == m.providerId }
        }
        val provider = model?.let { m -> allProviders.firstOrNull { it.id == m.providerId } }
            ?: allProviders.firstOrNull()
        return provider to model
    }

    fun selectModel(providerId: String, modelId: String) {
        _draftProviderId.value = providerId
        _draftModelId.value = modelId
        val chat = activeChat.value
        viewModelScope.launch {
            if (chat != null) {
                chatRepository.setChatModel(chat.id, providerId, modelId)
            }
            settingsDataStore.updateSettings {
                it.copy(defaultProviderId = providerId, defaultModelId = modelId)
            }
        }
    }

    fun selectRouterAsTarget(router: LocalRouter) {
        _draftProviderId.value = "router"
        _draftModelId.value = "router:${router.id}"
        val chat = activeChat.value
        if (chat != null) {
            viewModelScope.launch {
                chatRepository.setChatModel(chat.id, "router", "router:${router.id}")
            }
        }
    }

    fun branchInfoFor(message: Message): BranchInfo =
        chatRepository.branchInfoFor(allMessagesInActiveChat.value, message)

    fun switchBranch(message: Message, delta: Int) {
        val chat = activeChat.value ?: return
        val all = allMessagesInActiveChat.value
        val info = chatRepository.branchInfoFor(all, message)
        if (info.total < 2) return
        val nextIndex = (info.index + delta + info.total) % info.total
        val targetId = info.siblingIds[nextIndex]
        val leafId = chatRepository.findDeepestLeaf(all, targetId)
        viewModelScope.launch {
            chatRepository.setCurrentLeaf(chat.id, leafId)
        }
    }

    fun attachUri(uri: Uri) {
        viewModelScope.launch {
            val attachment = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = context.contentResolver
                    val mime = cr.getType(uri) ?: "application/octet-stream"
                    var name = "attachment"
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) name = c.getString(0) ?: name
                    }
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    if (bytes.size > 10 * 1024 * 1024) return@runCatching null
                    if (mime.startsWith("image/")) {
                        ChatAttachment(
                            name = name,
                            mimeType = mime,
                            base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        )
                    } else {
                        ChatAttachment(
                            name = name,
                            mimeType = mime,
                            textContent = bytes.toString(Charsets.UTF_8).take(40_000)
                        )
                    }
                }.getOrNull()
            }
            if (attachment != null) {
                _pendingAttachments.value = (_pendingAttachments.value + attachment).take(6)
            }
        }
    }

    fun removePendingAttachment(index: Int) {
        _pendingAttachments.value = _pendingAttachments.value.filterIndexed { i, _ -> i != index }
    }

    fun sendMessage(
        rawPrompt: String,
        onChatCreated: (String) -> Unit,
        onErrorNotice: (String) -> Unit
    ) {
        val prompt = rawPrompt.trim()
        val attachments = _pendingAttachments.value
        if (prompt.isEmpty() && attachments.isEmpty()) return
        if (_streamingState.value != null) return

        val (resolvedProvider, resolvedModel) = resolveSelectedTarget()
        val activeChatSnapshot = activeChat.value
        val isRouterTarget = activeChatSnapshot?.providerId == "router" || _draftProviderId.value == "router"
        val routerId = (activeChatSnapshot?.modelId ?: _draftModelId.value)?.removePrefix("router:")
        val router = if (isRouterTarget && routerId != null) routers.value.firstOrNull { it.id == routerId } else null

        if (router == null && (resolvedProvider == null || resolvedModel == null)) {
            onErrorNotice("Add and enable a provider and model first.")
            return
        }

        _composerText.value = ""
        _pendingAttachments.value = emptyList()

        viewModelScope.launch {
            val curSettings = settings.value
            val chat = activeChatSnapshot ?: chatRepository.createChat(
                providerId = if (router != null) "router" else resolvedProvider?.id,
                modelId = if (router != null) "router:${router.id}" else resolvedModel?.id,
                params = ChatParams(
                    temperature = curSettings.temperature,
                    topP = curSettings.topP,
                    maxTokens = curSettings.maxTokens,
                    reasoningEffort = _draftReasoningEffort.value
                ),
                title = prompt.lineSequence().firstOrNull()?.take(48)?.ifBlank { "New chat" } ?: "New chat"
            ).also {
                activeChatIdFlow.value = it.id
                onChatCreated(it.id)
            }

            if (activeChatSnapshot != null && activeChatSnapshot.title == "New chat" && prompt.isNotBlank()) {
                chatRepository.renameChat(chat.id, prompt.lineSequence().firstOrNull()?.take(48) ?: "New chat")
            }

            val existingThread = chatRepository.resolveActiveThread(chatRepository.getMessages(chat.id), chat)
            val parentId = existingThread.lastOrNull()?.id

            val userMsg = Message(
                id = "msg_${UUID.randomUUID().toString().take(12)}",
                chatId = chat.id,
                role = MessageRole.USER,
                content = prompt,
                parentId = parentId,
                status = MessageStatus.COMPLETED
            )
            chatRepository.upsertMessage(userMsg)
            chatRepository.setCurrentLeaf(chat.id, userMsg.id)

            streamAssistantReply(
                chat = chat,
                userMessage = userMsg,
                historyBeforeUser = existingThread,
                attachments = attachments,
                router = router,
                directProvider = resolvedProvider,
                directModel = resolvedModel
            )
        }
    }

    fun editAndResend(userMessage: Message, newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty() || _streamingState.value != null) return
        val chat = activeChat.value ?: return
        val (resolvedProvider, resolvedModel) = resolveSelectedTarget()

        viewModelScope.launch {
            val all = chatRepository.getMessages(chat.id)
            val byId = all.associateBy { it.id }
            val ancestors = mutableListOf<Message>()
            var cursor = userMessage.parentId?.let { byId[it] }
            while (cursor != null) {
                ancestors.add(cursor)
                cursor = cursor.parentId?.let { byId[it] }
            }
            ancestors.reverse()

            val editedUser = Message(
                id = "msg_${UUID.randomUUID().toString().take(12)}",
                chatId = chat.id,
                role = MessageRole.USER,
                content = clean,
                parentId = userMessage.parentId,
                status = MessageStatus.COMPLETED
            )
            chatRepository.upsertMessage(editedUser)
            chatRepository.setCurrentLeaf(chat.id, editedUser.id)

            streamAssistantReply(
                chat = chat,
                userMessage = editedUser,
                historyBeforeUser = ancestors,
                attachments = emptyList(),
                router = null,
                directProvider = resolvedProvider,
                directModel = resolvedModel
            )
        }
    }

    fun regenerateMessage(assistantMessage: Message) {
        if (_streamingState.value != null) return
        val chat = activeChat.value ?: return
        val (resolvedProvider, resolvedModel) = resolveSelectedTarget()

        viewModelScope.launch {
            val all = chatRepository.getMessages(chat.id)
            val byId = all.associateBy { it.id }
            val parentUser = assistantMessage.parentId?.let { byId[it] } ?: return@launch
            val ancestors = mutableListOf<Message>()
            var cursor = parentUser.parentId?.let { byId[it] }
            while (cursor != null) {
                ancestors.add(cursor)
                cursor = cursor.parentId?.let { byId[it] }
            }
            ancestors.reverse()

            streamAssistantReply(
                chat = chat,
                userMessage = parentUser,
                historyBeforeUser = ancestors,
                attachments = emptyList(),
                router = null,
                directProvider = resolvedProvider,
                directModel = resolvedModel
            )
        }
    }

    fun continueInterruptedMessage(assistantMessage: Message) {
        if (_streamingState.value != null) return
        val chat = activeChat.value ?: return
        val (resolvedProvider, resolvedModel) = resolveSelectedTarget()

        viewModelScope.launch {
            val thread = chatRepository.resolveActiveThread(chatRepository.getMessages(chat.id), chat)
            val followUpUser = Message(
                id = "msg_${UUID.randomUUID().toString().take(12)}",
                chatId = chat.id,
                role = MessageRole.USER,
                content = "Please continue seamlessly from where your previous response stopped.",
                parentId = assistantMessage.id,
                status = MessageStatus.COMPLETED
            )
            chatRepository.upsertMessage(followUpUser)
            chatRepository.setCurrentLeaf(chat.id, followUpUser.id)

            streamAssistantReply(
                chat = chat,
                userMessage = followUpUser,
                historyBeforeUser = thread,
                attachments = emptyList(),
                router = null,
                directProvider = resolvedProvider,
                directModel = resolvedModel
            )
        }
    }

    fun stopGeneration() {
        val current = _streamingState.value ?: return
        activeStreamJob?.cancel()
        activeStreamJob = null
        _streamingState.value = null
        viewModelScope.launch {
            val msgs = chatRepository.getMessages(current.chatId)
            val msg = msgs.firstOrNull { it.id == current.messageId } ?: return@launch
            chatRepository.upsertMessage(
                msg.copy(
                    content = current.content,
                    reasoning = current.reasoning.ifBlank { null },
                    status = MessageStatus.INTERRUPTED,
                    errorKind = null,
                    errorMessage = null,
                    stats = MessageStats(latencyMs = System.currentTimeMillis() - current.startedAt)
                )
            )
        }
    }

    fun deleteMessage(message: Message) {
        viewModelScope.launch {
            chatRepository.deleteMessage(message.chatId, message.id)
        }
    }

    fun updateChatParams(params: ChatParams) {
        val chat = activeChat.value ?: return
        viewModelScope.launch { chatRepository.setChatParams(chat.id, params) }
    }

    fun updateSystemPrompt(prompt: String) {
        val chat = activeChat.value ?: return
        viewModelScope.launch { chatRepository.setSystemPrompt(chat.id, prompt) }
    }

    fun searchAllChats(query: String) {
        viewModelScope.launch {
            val clean = query.trim()
            if (clean.isEmpty()) {
                _searchResults.value = emptyList()
                return@launch
            }
            val matches = chatRepository.searchMessages(clean)
            val chatMap = chatRepository.getAllChats().associateBy { it.id }
            _searchResults.value = matches.mapNotNull { msg ->
                val c = chatMap[msg.chatId] ?: return@mapNotNull null
                SearchMatch(c, msg)
            }
        }
    }

    fun exportChatMarkdown(chat: Chat): String {
        val thread = activeThread.value
        return chatRepository.formatChatAsMarkdown(chat, thread)
    }

    private fun streamAssistantReply(
        chat: Chat,
        userMessage: Message,
        historyBeforeUser: List<Message>,
        attachments: List<ChatAttachment>,
        router: LocalRouter?,
        directProvider: Provider?,
        directModel: AIModel?
    ) {
        val assistantMsgId = "msg_${UUID.randomUUID().toString().take(12)}"
        val startedAt = System.currentTimeMillis()

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            val candidates: List<Pair<Provider, AIModel>> = if (router != null) {
                val allProv = providers.value.filter { it.enabled && it.id in router.providerIds }
                val allMod = models.value.filter { it.enabled && it.effectiveTier == Tier.FREE }
                allProv.flatMap { p ->
                    allMod.filter { it.providerId == p.id }.map { m -> p to m }
                }
            } else if (directProvider != null && directModel != null) {
                listOf(directProvider to directModel)
            } else emptyList()

            if (candidates.isEmpty()) {
                val errMsg = Message(
                    id = assistantMsgId,
                    chatId = chat.id,
                    role = MessageRole.ASSISTANT,
                    content = "",
                    parentId = userMessage.id,
                    status = MessageStatus.ERROR,
                    errorKind = ErrorKind.UNKNOWN,
                    errorMessage = "No active provider or model configured."
                )
                chatRepository.upsertMessage(errMsg)
                chatRepository.setCurrentLeaf(chat.id, assistantMsgId)
                return@launch
            }

            val firstTarget = candidates.first()
            val placeholder = Message(
                id = assistantMsgId,
                chatId = chat.id,
                role = MessageRole.ASSISTANT,
                content = "",
                parentId = userMessage.id,
                status = MessageStatus.STREAMING,
                providerId = firstTarget.first.id,
                modelId = firstTarget.second.id,
                modelDisplayName = router?.name ?: firstTarget.second.displayName
            )
            chatRepository.upsertMessage(placeholder)
            chatRepository.setCurrentLeaf(chat.id, assistantMsgId)

            _streamingState.value = StreamingUiState(
                chatId = chat.id,
                messageId = assistantMsgId,
                content = "",
                reasoning = "",
                startedAt = startedAt
            )

            val apiMessages = buildList {
                if (chat.systemPrompt.isNotBlank()) {
                    add(ChatMessageInput(MessageRole.SYSTEM, chat.systemPrompt))
                }
                historyBeforeUser.filter { it.role != MessageRole.SYSTEM && it.content.isNotBlank() }.forEach {
                    add(ChatMessageInput(it.role, it.content))
                }
                add(ChatMessageInput(MessageRole.USER, userMessage.content, attachments))
            }

            var finalError: Pair<ErrorKind, String>? = null
            var succeeded = false
            var usedProvider = firstTarget.first
            var usedModel = firstTarget.second
            var finalUsageIn: Int? = null
            var finalUsageOut: Int? = null
            var finalFinish: String? = null

            for ((candProvider, candModel) in candidates) {
                usedProvider = candProvider
                usedModel = candModel
                val apiKey = runCatching { providerRepository.getActiveKeyForProvider(candProvider) }.getOrElse { err ->
                    finalError = ErrorKind.AUTH to (err.message ?: "Vault locked")
                    break
                }

                val textSb = StringBuilder()
                val reasonSb = StringBuilder()
                var candidateErrored: Pair<ErrorKind, String>? = null

                engine.streamChat(
                    provider = candProvider,
                    apiKey = apiKey,
                    modelId = candModel.modelId,
                    messages = apiMessages,
                    params = chat.params
                ).collect { delta ->
                    if (delta.error != null) {
                        candidateErrored = (delta.errorKind ?: ErrorKind.UNKNOWN) to delta.error
                        return@collect
                    }
                    if (!delta.text.isNullOrEmpty()) textSb.append(delta.text)
                    if (!delta.reasoning.isNullOrEmpty()) reasonSb.append(delta.reasoning)
                    delta.usage?.promptTokens?.let { finalUsageIn = it }
                    delta.usage?.completionTokens?.let { finalUsageOut = it }
                    delta.finishReason?.let { finalFinish = it }

                    _streamingState.value = StreamingUiState(
                        chatId = chat.id,
                        messageId = assistantMsgId,
                        content = textSb.toString(),
                        reasoning = reasonSb.toString(),
                        startedAt = startedAt
                    )
                }

                if (candidateErrored == null && (textSb.isNotEmpty() || reasonSb.isNotEmpty())) {
                    succeeded = true
                    break
                } else {
                    finalError = candidateErrored ?: (ErrorKind.SERVER to "Provider returned an empty response.")
                    // Never retry another router member if partial text was already delivered
                    if (textSb.isNotEmpty()) break
                }
            }

            val finalState = _streamingState.value
            val finalContent = finalState?.content.orEmpty()
            val finalReasoning = finalState?.reasoning.orEmpty()
            val latencyMs = System.currentTimeMillis() - startedAt
            _streamingState.value = null

            val stats = MessageStats(
                latencyMs = latencyMs,
                tokensIn = finalUsageIn,
                tokensOut = finalUsageOut,
                finishReason = finalFinish
            )

            val finishedMessage = placeholder.copy(
                content = finalContent,
                reasoning = finalReasoning.ifBlank { null },
                status = if (succeeded) MessageStatus.COMPLETED else if (finalContent.isNotEmpty()) MessageStatus.INTERRUPTED else MessageStatus.ERROR,
                providerId = usedProvider.id,
                modelId = usedModel.id,
                modelDisplayName = router?.name ?: usedModel.displayName,
                errorKind = if (succeeded) null else finalError?.first,
                errorMessage = if (succeeded) null else finalError?.second,
                stats = stats
            )
            chatRepository.upsertMessage(finishedMessage)

            if (succeeded && (finalUsageIn != null || finalUsageOut != null)) {
                val pricing = usedModel.pricing
                val cost = if (pricing != null) {
                    ((finalUsageIn ?: 0) / 1_000_000.0) * pricing.promptPerMillionUsd +
                        ((finalUsageOut ?: 0) / 1_000_000.0) * pricing.completionPerMillionUsd
                } else null
                chatRepository.recordUsage(chat.id, usedProvider.id, usedModel.modelId, stats, cost)
            }
        }
    }
}

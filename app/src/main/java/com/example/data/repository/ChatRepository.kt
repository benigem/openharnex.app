package com.example.data.repository

import com.example.data.local.ChatEntity
import com.example.data.local.ChatsDao
import com.example.data.local.MessageEntity
import com.example.data.local.MessagesDao
import com.example.data.local.UsageDao
import com.example.data.local.UsageEntity
import com.example.domain.model.Chat
import com.example.domain.model.ChatParams
import com.example.domain.model.ErrorKind
import com.example.domain.model.Message
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStats
import com.example.domain.model.MessageStatus
import com.example.domain.model.UsageRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class BranchInfo(
    val index: Int,
    val total: Int,
    val siblingIds: List<String>
)

@Singleton
class ChatRepository @Inject constructor(
    private val chatsDao: ChatsDao,
    private val messagesDao: MessagesDao,
    private val usageDao: UsageDao
) {
    val chatsFlow: Flow<List<Chat>> = chatsDao.observeAll().map { list -> list.map { it.toDomain() } }
    val usageFlow: Flow<List<UsageRecord>> = usageDao.observeRecent().map { list -> list.map { it.toDomain() } }

    fun observeMessages(chatId: String): Flow<List<Message>> =
        messagesDao.observeByChat(chatId).map { list -> list.map { it.toDomain() } }

    suspend fun getChat(chatId: String): Chat? = chatsDao.getById(chatId)?.toDomain()

    suspend fun getAllChats(): List<Chat> = chatsDao.getAll().map { it.toDomain() }

    suspend fun getMessages(chatId: String): List<Message> = messagesDao.getByChat(chatId).map { it.toDomain() }

    suspend fun getAllMessages(): List<Message> = messagesDao.getAll().map { it.toDomain() }

    suspend fun createChat(
        providerId: String? = null,
        modelId: String? = null,
        params: ChatParams = ChatParams(),
        title: String = "New chat"
    ): Chat {
        val now = System.currentTimeMillis()
        val chat = Chat(
            id = "chat_${UUID.randomUUID().toString().take(12)}",
            title = title,
            providerId = providerId,
            modelId = modelId,
            params = params,
            createdAt = now,
            updatedAt = now
        )
        chatsDao.upsert(ChatEntity.fromDomain(chat))
        return chat
    }

    suspend fun upsertChat(chat: Chat) {
        chatsDao.upsert(ChatEntity.fromDomain(chat.copy(updatedAt = System.currentTimeMillis())))
    }

    suspend fun renameChat(chatId: String, newTitle: String) {
        val chat = getChat(chatId) ?: return
        val clean = newTitle.trim().take(120).ifEmpty { "New chat" }
        upsertChat(chat.copy(title = clean))
    }

    suspend fun togglePin(chatId: String) {
        val chat = getChat(chatId) ?: return
        upsertChat(chat.copy(pinned = !chat.pinned))
    }

    suspend fun setChatModel(chatId: String, providerId: String, modelId: String) {
        val chat = getChat(chatId) ?: return
        upsertChat(chat.copy(providerId = providerId, modelId = modelId))
    }

    suspend fun setChatParams(chatId: String, params: ChatParams) {
        val chat = getChat(chatId) ?: return
        upsertChat(chat.copy(params = params))
    }

    suspend fun setSystemPrompt(chatId: String, systemPrompt: String) {
        val chat = getChat(chatId) ?: return
        upsertChat(chat.copy(systemPrompt = systemPrompt))
    }

    suspend fun deleteChat(chatId: String) {
        messagesDao.deleteByChat(chatId)
        chatsDao.deleteById(chatId)
    }

    suspend fun clearAllChats() {
        chatsDao.clearAll()
        usageDao.clearAll()
    }

    suspend fun upsertMessage(message: Message) {
        messagesDao.upsert(MessageEntity.fromDomain(message.copy(updatedAt = System.currentTimeMillis())))
    }

    suspend fun deleteMessage(chatId: String, messageId: String) {
        val all = getMessages(chatId)
        val target = all.firstOrNull { it.id == messageId } ?: return
        val children = all.filter { it.parentId == messageId }
        // Re-parent direct children to target's parent so thread remains connected
        for (child in children) {
            upsertMessage(child.copy(parentId = target.parentId))
        }
        messagesDao.deleteById(messageId)

        val chat = getChat(chatId) ?: return
        if (chat.currentLeafId == messageId) {
            val remaining = getMessages(chatId)
            val newLeaf = remaining.maxByOrNull { it.createdAt }?.id
            upsertChat(chat.copy(currentLeafId = newLeaf))
        }
    }

    suspend fun setCurrentLeaf(chatId: String, leafId: String?) {
        val chat = getChat(chatId) ?: return
        upsertChat(chat.copy(currentLeafId = leafId))
    }

    suspend fun recordUsage(
        chatId: String,
        providerId: String,
        modelId: String,
        stats: MessageStats,
        estimatedCostUsd: Double?
    ) {
        val record = UsageRecord(
            id = "usg_${UUID.randomUUID().toString().take(12)}",
            chatId = chatId,
            providerId = providerId,
            modelId = modelId,
            promptTokens = stats.tokensIn ?: 0,
            completionTokens = stats.tokensOut ?: 0,
            estimatedCostUsd = estimatedCostUsd,
            latencyMs = stats.latencyMs ?: 0L
        )
        usageDao.insert(UsageEntity.fromDomain(record))
    }

    suspend fun searchMessages(query: String): List<Message> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return messagesDao.searchByContent(clean).map { it.toDomain() }
    }

    /**
     * Resolves the active linear branch from root to `chat.currentLeafId` (or latest leaf).
     */
    fun resolveActiveThread(messages: List<Message>, chat: Chat?): List<Message> {
        if (messages.isEmpty()) return emptyList()
        val byId = messages.associateBy { it.id }
        var cursor: Message? = chat?.currentLeafId?.let { byId[it] }
            ?: messages.maxByOrNull { it.createdAt }
        val chain = mutableListOf<Message>()
        val visited = hashSetOf<String>()
        while (cursor != null && visited.add(cursor.id)) {
            chain.add(cursor)
            cursor = cursor.parentId?.let { byId[it] }
        }
        chain.reverse()
        return chain
    }

    fun branchInfoFor(messages: List<Message>, message: Message): BranchInfo {
        val siblings = messages
            .filter { it.parentId == message.parentId && it.role == message.role }
            .sortedBy { it.createdAt }
        val idx = siblings.indexOfFirst { it.id == message.id }.coerceAtLeast(0)
        return BranchInfo(index = idx, total = siblings.size, siblingIds = siblings.map { it.id })
    }

    fun findDeepestLeaf(messages: List<Message>, startId: String): String {
        val childrenMap = messages.groupBy { it.parentId }
        var current = startId
        val visited = hashSetOf(startId)
        while (true) {
            val next = childrenMap[current]?.maxByOrNull { it.createdAt } ?: break
            if (!visited.add(next.id)) break
            current = next.id
        }
        return current
    }

    fun formatChatAsMarkdown(chat: Chat, thread: List<Message>): String {
        val sb = StringBuilder()
        sb.append("# ").append(chat.title.ifBlank { "OpenHarnex Chat" }).append("\n\n")
        if (chat.systemPrompt.isNotBlank()) {
            sb.append("> **System:** ").append(chat.systemPrompt).append("\n\n")
        }
        for (msg in thread) {
            val label = when (msg.role) {
                MessageRole.USER -> "You"
                MessageRole.ASSISTANT -> msg.modelDisplayName ?: "Assistant"
                MessageRole.SYSTEM -> "System"
            }
            sb.append("## ").append(label).append("\n\n")
            if (!msg.reasoning.isNullOrBlank()) {
                sb.append("<details><summary>Reasoning</summary>\n\n").append(msg.reasoning).append("\n\n</details>\n\n")
            }
            sb.append(msg.content).append("\n\n")
            if (msg.errorKind != null && msg.errorKind != ErrorKind.OK && !msg.errorMessage.isNullOrBlank()) {
                sb.append("*Error (${msg.errorKind}): ${msg.errorMessage}*\n\n")
            }
        }
        return sb.toString()
    }
}

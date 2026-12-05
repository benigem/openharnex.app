package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.domain.model.AIModel
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.Capability
import com.example.domain.model.Chat
import com.example.domain.model.ChatParams
import com.example.domain.model.CustomTemplate
import com.example.domain.model.ErrorKind
import com.example.domain.model.LocalRouter
import com.example.domain.model.Message
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStats
import com.example.domain.model.MessageStatus
import com.example.domain.model.ModelPricing
import com.example.domain.model.PingResult
import com.example.domain.model.Provider
import com.example.domain.model.Tier
import com.example.domain.model.UsageRecord
import kotlinx.serialization.json.Json

private val dbJson = Json { ignoreUnknownKeys = true }

class OpenHarnexConverters {
    @TypeConverter
    fun fromStringMap(map: Map<String, String>): String = dbJson.encodeToString(map)

    @TypeConverter
    fun toStringMap(raw: String): Map<String, String> =
        if (raw.isBlank()) emptyMap() else runCatching { dbJson.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())

    @TypeConverter
    fun fromCapabilities(list: List<Capability>): String = dbJson.encodeToString(list)

    @TypeConverter
    fun toCapabilities(raw: String): List<Capability> =
        if (raw.isBlank()) listOf(Capability.TEXT) else runCatching { dbJson.decodeFromString<List<Capability>>(raw) }.getOrDefault(listOf(Capability.TEXT))

    @TypeConverter
    fun fromStringList(list: List<String>): String = dbJson.encodeToString(list)

    @TypeConverter
    fun toStringList(raw: String): List<String> =
        if (raw.isBlank()) emptyList() else runCatching { dbJson.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val apiFormat: String,
    val authJson: String,
    val extraHeadersJson: String,
    val timeoutMs: Long,
    val enabled: Boolean,
    val favorite: Boolean,
    val sortOrder: Int,
    val icon: String?,
    val colorHex: String,
    val notes: String?,
    val presetId: String?,
    val modelsPath: String?,
    val chatPath: String?,
    val customTemplateJson: String?,
    val hasKey: Boolean,
    val keyCount: Int,
    val activeKeyIndex: Int,
    val temperatureOverride: Float?,
    val maxTokensOverride: Int?,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): Provider = Provider(
        id = id,
        name = name,
        baseUrl = baseUrl,
        apiFormat = runCatching { ApiFormat.valueOf(apiFormat) }.getOrDefault(ApiFormat.OPENAI),
        auth = runCatching { dbJson.decodeFromString<AuthConfig>(authJson) }.getOrDefault(AuthConfig()),
        extraHeaders = runCatching { dbJson.decodeFromString<Map<String, String>>(extraHeadersJson) }.getOrDefault(emptyMap()),
        timeoutMs = timeoutMs,
        enabled = enabled,
        favorite = favorite,
        sortOrder = sortOrder,
        icon = icon,
        colorHex = colorHex,
        notes = notes,
        presetId = presetId,
        modelsPath = modelsPath,
        chatPath = chatPath,
        customTemplate = customTemplateJson?.let { runCatching { dbJson.decodeFromString<CustomTemplate>(it) }.getOrNull() },
        hasKey = hasKey,
        keyCount = keyCount,
        activeKeyIndex = activeKeyIndex,
        temperatureOverride = temperatureOverride,
        maxTokensOverride = maxTokensOverride,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(p: Provider): ProviderEntity = ProviderEntity(
            id = p.id,
            name = p.name,
            baseUrl = p.baseUrl,
            apiFormat = p.apiFormat.name,
            authJson = dbJson.encodeToString(p.auth),
            extraHeadersJson = dbJson.encodeToString(p.extraHeaders),
            timeoutMs = p.timeoutMs,
            enabled = p.enabled,
            favorite = p.favorite,
            sortOrder = p.sortOrder,
            icon = p.icon,
            colorHex = p.colorHex,
            notes = p.notes,
            presetId = p.presetId,
            modelsPath = p.modelsPath,
            chatPath = p.chatPath,
            customTemplateJson = p.customTemplate?.let { dbJson.encodeToString(it) },
            hasKey = p.hasKey,
            keyCount = p.keyCount,
            activeKeyIndex = p.activeKeyIndex,
            temperatureOverride = p.temperatureOverride,
            maxTokensOverride = p.maxTokensOverride,
            createdAt = p.createdAt,
            updatedAt = p.updatedAt
        )
    }
}

@Entity(
    tableName = "models",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("providerId")]
)
data class ModelEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val icon: String?,
    val contextWindow: Int?,
    val capabilitiesJson: String,
    val tier: String,
    val tierOverride: String?,
    val pricingJson: String?,
    val enabled: Boolean,
    val favorite: Boolean,
    val sortOrder: Int,
    val source: String,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): AIModel = AIModel(
        id = id,
        providerId = providerId,
        modelId = modelId,
        displayName = displayName,
        icon = icon,
        contextWindow = contextWindow,
        capabilities = runCatching { dbJson.decodeFromString<List<Capability>>(capabilitiesJson) }.getOrDefault(listOf(Capability.TEXT)),
        tier = runCatching { Tier.valueOf(tier) }.getOrDefault(Tier.UNKNOWN),
        tierOverride = tierOverride?.let { runCatching { Tier.valueOf(it) }.getOrNull() },
        pricing = pricingJson?.let { runCatching { dbJson.decodeFromString<ModelPricing>(it) }.getOrNull() },
        enabled = enabled,
        favorite = favorite,
        sortOrder = sortOrder,
        source = source,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(m: AIModel): ModelEntity = ModelEntity(
            id = m.id,
            providerId = m.providerId,
            modelId = m.modelId,
            displayName = m.displayName,
            icon = m.icon,
            contextWindow = m.contextWindow,
            capabilitiesJson = dbJson.encodeToString(m.capabilities),
            tier = m.tier.name,
            tierOverride = m.tierOverride?.name,
            pricingJson = m.pricing?.let { dbJson.encodeToString(it) },
            enabled = m.enabled,
            favorite = m.favorite,
            sortOrder = m.sortOrder,
            source = m.source,
            notes = m.notes,
            createdAt = m.createdAt,
            updatedAt = m.updatedAt
        )
    }
}

@Entity(
    tableName = "secrets",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SecretEntity(
    @PrimaryKey val providerId: String,
    val encryptedBlobJson: String,
    val updatedAt: Long
)

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val systemPrompt: String,
    val pinned: Boolean,
    val providerId: String?,
    val modelId: String?,
    val paramsJson: String,
    val currentLeafId: String?,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): Chat = Chat(
        id = id,
        title = title,
        systemPrompt = systemPrompt,
        pinned = pinned,
        providerId = providerId,
        modelId = modelId,
        params = runCatching { dbJson.decodeFromString<ChatParams>(paramsJson) }.getOrDefault(ChatParams()),
        currentLeafId = currentLeafId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(c: Chat): ChatEntity = ChatEntity(
            id = c.id,
            title = c.title,
            systemPrompt = c.systemPrompt,
            pinned = c.pinned,
            providerId = c.providerId,
            modelId = c.modelId,
            paramsJson = dbJson.encodeToString(c.params),
            currentLeafId = c.currentLeafId,
            createdAt = c.createdAt,
            updatedAt = c.updatedAt
        )
    }
}

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chatId"), Index("parentId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val role: String,
    val content: String,
    val reasoning: String?,
    val parentId: String?,
    val status: String,
    val providerId: String?,
    val modelId: String?,
    val modelDisplayName: String?,
    val errorKind: String?,
    val errorMessage: String?,
    val statsJson: String?,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toDomain(): Message = Message(
        id = id,
        chatId = chatId,
        role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
        content = content,
        reasoning = reasoning,
        parentId = parentId,
        status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.COMPLETED),
        providerId = providerId,
        modelId = modelId,
        modelDisplayName = modelDisplayName,
        errorKind = errorKind?.let { runCatching { ErrorKind.valueOf(it) }.getOrNull() },
        errorMessage = errorMessage,
        stats = statsJson?.let { runCatching { dbJson.decodeFromString<MessageStats>(it) }.getOrNull() },
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(m: Message): MessageEntity = MessageEntity(
            id = m.id,
            chatId = m.chatId,
            role = m.role.name,
            content = m.content,
            reasoning = m.reasoning,
            parentId = m.parentId,
            status = m.status.name,
            providerId = m.providerId,
            modelId = m.modelId,
            modelDisplayName = m.modelDisplayName,
            errorKind = m.errorKind?.name,
            errorMessage = m.errorMessage,
            statsJson = m.stats?.let { dbJson.encodeToString(it) },
            createdAt = m.createdAt,
            updatedAt = m.updatedAt
        )
    }
}

@Entity(tableName = "pings", indices = [Index("providerId")])
data class PingEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val modelId: String?,
    val timestamp: Long,
    val latencyMs: Long,
    val ok: Boolean,
    val httpStatus: Int?,
    val kind: String,
    val message: String?
) {
    fun toDomain(): PingResult = PingResult(
        id = id,
        providerId = providerId,
        modelId = modelId,
        timestamp = timestamp,
        latencyMs = latencyMs,
        ok = ok,
        httpStatus = httpStatus,
        kind = runCatching { ErrorKind.valueOf(kind) }.getOrDefault(ErrorKind.UNKNOWN),
        message = message
    )

    companion object {
        fun fromDomain(p: PingResult): PingEntity = PingEntity(
            id = p.id,
            providerId = p.providerId,
            modelId = p.modelId,
            timestamp = p.timestamp,
            latencyMs = p.latencyMs,
            ok = p.ok,
            httpStatus = p.httpStatus,
            kind = p.kind.name,
            message = p.message
        )
    }
}

@Entity(tableName = "usage_records", indices = [Index("chatId"), Index("providerId")])
data class UsageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val providerId: String,
    val modelId: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val estimatedCostUsd: Double?,
    val latencyMs: Long,
    val timestamp: Long
) {
    fun toDomain(): UsageRecord = UsageRecord(
        id = id,
        chatId = chatId,
        providerId = providerId,
        modelId = modelId,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        estimatedCostUsd = estimatedCostUsd,
        latencyMs = latencyMs,
        timestamp = timestamp
    )

    companion object {
        fun fromDomain(u: UsageRecord): UsageEntity = UsageEntity(
            id = u.id,
            chatId = u.chatId,
            providerId = u.providerId,
            modelId = u.modelId,
            promptTokens = u.promptTokens,
            completionTokens = u.completionTokens,
            estimatedCostUsd = u.estimatedCostUsd,
            latencyMs = u.latencyMs,
            timestamp = u.timestamp
        )
    }
}

@Entity(tableName = "local_routers")
data class RouterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerIdsJson: String,
    val enabled: Boolean,
    val createdAt: Long
) {
    fun toDomain(): LocalRouter = LocalRouter(
        id = id,
        name = name,
        providerIds = runCatching { dbJson.decodeFromString<List<String>>(providerIdsJson) }.getOrDefault(emptyList()),
        enabled = enabled,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(r: LocalRouter): RouterEntity = RouterEntity(
            id = r.id,
            name = r.name,
            providerIdsJson = dbJson.encodeToString(r.providerIds),
            enabled = r.enabled,
            createdAt = r.createdAt
        )
    }
}

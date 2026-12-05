package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProvidersDao {
    @Query("SELECT * FROM providers ORDER BY favorite DESC, sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers ORDER BY favorite DESC, sortOrder ASC, name ASC")
    suspend fun getAll(): List<ProviderEntity>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getById(id: String): ProviderEntity?

    @Upsert
    suspend fun upsert(entity: ProviderEntity)

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM providers")
    suspend fun clearAll()
}

@Dao
interface ModelsDao {
    @Query("SELECT * FROM models ORDER BY favorite DESC, sortOrder ASC, displayName ASC")
    fun observeAll(): Flow<List<ModelEntity>>

    @Query("SELECT * FROM models WHERE providerId = :providerId ORDER BY sortOrder ASC, displayName ASC")
    suspend fun getByProvider(providerId: String): List<ModelEntity>

    @Query("SELECT * FROM models WHERE id = :id")
    suspend fun getById(id: String): ModelEntity?

    @Upsert
    suspend fun upsertAll(models: List<ModelEntity>)

    @Upsert
    suspend fun upsert(model: ModelEntity)

    @Query("DELETE FROM models WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM models WHERE providerId = :providerId")
    suspend fun deleteByProvider(providerId: String)
}

@Dao
interface SecretsDao {
    @Query("SELECT * FROM secrets")
    suspend fun getAll(): List<SecretEntity>

    @Query("SELECT * FROM secrets WHERE providerId = :providerId")
    suspend fun getByProvider(providerId: String): SecretEntity?

    @Upsert
    suspend fun upsert(secret: SecretEntity)

    @Query("DELETE FROM secrets WHERE providerId = :providerId")
    suspend fun deleteByProvider(providerId: String)

    @Query("DELETE FROM secrets")
    suspend fun clearAll()
}

@Dao
interface ChatsDao {
    @Query("SELECT * FROM chats ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getAll(): List<ChatEntity>

    @Query("SELECT * FROM chats WHERE id = :id")
    suspend fun getById(id: String): ChatEntity?

    @Upsert
    suspend fun upsert(chat: ChatEntity)

    @Query("DELETE FROM chats WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM chats")
    suspend fun clearAll()
}

@Dao
interface MessagesDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    fun observeByChat(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    suspend fun getByChat(chatId: String): List<MessageEntity>

    @Query("SELECT * FROM messages ORDER BY createdAt DESC")
    suspend fun getAll(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE content LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT 100")
    suspend fun searchByContent(query: String): List<MessageEntity>

    @Upsert
    suspend fun upsert(message: MessageEntity)

    @Upsert
    suspend fun upsertAll(messages: List<MessageEntity>)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteByChat(chatId: String)
}

@Dao
interface PingsDao {
    @Query("SELECT * FROM pings ORDER BY timestamp DESC LIMIT 500")
    fun observeRecent(): Flow<List<PingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ping: PingEntity)

    @Query("DELETE FROM pings WHERE providerId = :providerId")
    suspend fun deleteByProvider(providerId: String)
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM usage_records ORDER BY timestamp DESC LIMIT 500")
    fun observeRecent(): Flow<List<UsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: UsageEntity)

    @Query("DELETE FROM usage_records")
    suspend fun clearAll()
}

@Dao
interface RoutersDao {
    @Query("SELECT * FROM local_routers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RouterEntity>>

    @Upsert
    suspend fun upsert(router: RouterEntity)

    @Query("DELETE FROM local_routers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [
        ProviderEntity::class,
        ModelEntity::class,
        SecretEntity::class,
        ChatEntity::class,
        MessageEntity::class,
        PingEntity::class,
        UsageEntity::class,
        RouterEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(OpenHarnexConverters::class)
abstract class OpenHarnexDatabase : RoomDatabase() {
    abstract fun providersDao(): ProvidersDao
    abstract fun modelsDao(): ModelsDao
    abstract fun secretsDao(): SecretsDao
    abstract fun chatsDao(): ChatsDao
    abstract fun messagesDao(): MessagesDao
    abstract fun pingsDao(): PingsDao
    abstract fun usageDao(): UsageDao
    abstract fun routersDao(): RoutersDao
}

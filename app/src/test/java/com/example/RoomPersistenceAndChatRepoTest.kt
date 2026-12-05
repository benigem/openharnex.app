package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoVault
import com.example.core.crypto.SecretKeyProvider
import com.example.core.datastore.SettingsDataStore
import com.example.data.local.OpenHarnexDatabase
import com.example.data.network.DiscoveredModel
import com.example.data.network.ProviderDetector
import com.example.data.network.ProviderEngine
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.Message
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.example.domain.model.Provider
import com.example.domain.model.Tier
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private class RoboTestKeyProvider : SecretKeyProvider {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun getOrCreateDeviceKey(): SecretKey = key
    override fun derivePassphraseKey(passphrase: String, saltBase64: String): SecretKey {
        val salt = android.util.Base64.decode(saltBase64, android.util.Base64.NO_WRAP)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, 5_000, 256)).encoded, "AES")
    }
    override fun generateSaltBase64(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomPersistenceAndChatRepoTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: OpenHarnexDatabase
    private lateinit var vault: CryptoVault

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = File(context.filesDir, "test_openharnex_persist.db").apply { delete() }
        db = Room.databaseBuilder(context, OpenHarnexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        vault = CryptoVault(RoboTestKeyProvider())
    }

    @After
    fun tearDown() {
        if (::db.isInitialized && db.isOpen) db.close()
        if (::dbFile.isInitialized) dbFile.delete()
    }

    @Test
    fun `provider, multi-key secrets, and chat history persist across database reopen`() = runTest {
        val engine = ProviderEngine(OkHttpClient())
        val detector = ProviderDetector(OkHttpClient(), engine)
        val settingsStore = SettingsDataStore(context)
        val provRepo = ProviderRepository(
            db.providersDao(), db.modelsDao(), db.secretsDao(), db.pingsDao(), db.routersDao(),
            vault, settingsStore, engine, detector
        )
        val chatRepo = ChatRepository(db.chatsDao(), db.messagesDao(), db.usageDao())

        val provider = Provider(
            id = "prov_persist",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer ")
        )
        provRepo.saveProvider(
            provider,
            listOf("sk-or-1", "sk-or-2"),
            listOf(DiscoveredModel("deepseek/deepseek-r1:free", "DeepSeek R1 Free", 128_000, tier = Tier.FREE))
        )
        provRepo.setActiveKeyIndex("prov_persist", 1)

        val chat = chatRepo.createChat(providerId = "prov_persist", modelId = "deepseek/deepseek-r1:free", title = "Architecture")
        chatRepo.upsertMessage(
            Message(id = "u1", chatId = chat.id, role = MessageRole.USER, content = "Explain Room persistence")
        )
        chatRepo.upsertMessage(
            Message(id = "a1", chatId = chat.id, role = MessageRole.ASSISTANT, content = "Room writes to SQLite.", parentId = "u1", status = MessageStatus.COMPLETED)
        )
        chatRepo.setCurrentLeaf(chat.id, "a1")

        // Close and reopen Room database
        db.close()
        db = Room.databaseBuilder(context, OpenHarnexDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()

        val reopenedProvRepo = ProviderRepository(
            db.providersDao(), db.modelsDao(), db.secretsDao(), db.pingsDao(), db.routersDao(),
            vault, settingsStore, engine, detector
        )
        val reopenedChatRepo = ChatRepository(db.chatsDao(), db.messagesDao(), db.usageDao())

        val loadedProv = reopenedProvRepo.getProvider("prov_persist")!!
        assertEquals("OpenRouter", loadedProv.name)
        assertEquals(2, loadedProv.keyCount)
        assertEquals("sk-or-2", reopenedProvRepo.getActiveKeyForProvider(loadedProv))

        val loadedChat = reopenedChatRepo.getChat(chat.id)!!
        val thread = reopenedChatRepo.resolveActiveThread(reopenedChatRepo.getMessages(chat.id), loadedChat)
        assertEquals(2, thread.size)
        assertEquals("Explain Room persistence", thread[0].content)
        assertEquals("Room writes to SQLite.", thread[1].content)
    }

    @Test
    fun `chat branching resolves siblings, switches branches, searches, and exports markdown`() = runTest {
        val chatRepo = ChatRepository(db.chatsDao(), db.messagesDao(), db.usageDao())
        val chat = chatRepo.createChat(title = "Branching Test")
        val u1 = Message("u1", chat.id, MessageRole.USER, "Original question", createdAt = 100L)
        val a1 = Message("a1", chat.id, MessageRole.ASSISTANT, "Answer 1", parentId = "u1", createdAt = 200L)
        val a2 = Message("a2", chat.id, MessageRole.ASSISTANT, "Answer 2", parentId = "u1", createdAt = 300L)
        val u2 = Message("u2", chat.id, MessageRole.USER, "Followup on Answer 1", parentId = "a1", createdAt = 400L)

        listOf(u1, a1, a2, u2).forEach { chatRepo.upsertMessage(it) }
        chatRepo.setCurrentLeaf(chat.id, "a2")

        val all = chatRepo.getMessages(chat.id)
        val branch = chatRepo.branchInfoFor(all, a2)
        assertEquals(2, branch.total)
        assertEquals(1, branch.index)

        val leafForBranch0 = chatRepo.findDeepestLeaf(all, branch.siblingIds[0])
        assertEquals("u2", leafForBranch0)

        val activeThread = chatRepo.resolveActiveThread(all, chat.copy(currentLeafId = leafForBranch0))
        assertEquals(listOf("u1", "a1", "u2"), activeThread.map { it.id })

        val matches = chatRepo.searchMessages("Followup")
        assertEquals(1, matches.size)
        assertEquals("u2", matches.first().id)

        val md = chatRepo.formatChatAsMarkdown(chat, activeThread)
        assertTrue(md.contains("# Branching Test"))
        assertTrue(md.contains("Original question"))
        assertFalse(md.contains("Answer 2"))
    }
}

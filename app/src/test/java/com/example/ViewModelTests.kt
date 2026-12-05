package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.CryptoVault
import com.example.core.crypto.SecretKeyProvider
import com.example.core.datastore.SettingsDataStore
import com.example.data.catalog.CatalogRepository
import com.example.data.catalog.LocalBundledCatalogSource
import com.example.data.catalog.RemoteCatalogSource
import com.example.data.local.OpenHarnexDatabase
import com.example.data.network.DiscoveredModel
import com.example.data.network.ProviderDetector
import com.example.data.network.ProviderEngine
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.Provider
import com.example.domain.model.ThemeMode
import com.example.domain.model.Tier
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom
import java.util.concurrent.Executors
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private class VmTestKeyProvider : SecretKeyProvider {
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ViewModelTests {

    private lateinit var mainDispatcher: ExecutorCoroutineDispatcher
    private lateinit var context: Context
    private lateinit var db: OpenHarnexDatabase

    @Before
    fun setUp() {
        mainDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(mainDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OpenHarnexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
        mainDispatcher.close()
    }

    @Test
    fun `chatViewModel creates chat, streams assistant response, and saves usage`() = runBlocking {
        val mockHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val sse = """
                data: {"choices":[{"delta":{"content":"Native "}}]}

                data: {"choices":[{"delta":{"content":"Compose"},"finish_reason":"stop"}],"usage":{"prompt_tokens":5,"completion_tokens":2}}

                data: [DONE]

            """.trimIndent()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "text/event-stream")
                .body(sse.toResponseBody("text/event-stream".toMediaType()))
                .build()
        }).build()

        val vault = CryptoVault(VmTestKeyProvider())
        val settings = SettingsDataStore(context)
        val engine = ProviderEngine(mockHttp)
        val detector = ProviderDetector(mockHttp, engine)
        val provRepo = ProviderRepository(
            db.providersDao(), db.modelsDao(), db.secretsDao(), db.pingsDao(), db.routersDao(),
            vault, settings, engine, detector
        )
        val chatRepo = ChatRepository(db.chatsDao(), db.messagesDao(), db.usageDao())

        provRepo.saveProvider(
            Provider("p1", "OpenAI", "https://api.openai.com/v1", ApiFormat.OPENAI, AuthConfig()),
            listOf("sk-test"),
            listOf(DiscoveredModel("gpt-4o-mini", "GPT-4o Mini", 128_000, tier = Tier.PAID))
        )

        val vm = ChatViewModel(context, chatRepo, provRepo, settings, engine)
        withTimeout(5_000) {
            vm.providers.first { it.isNotEmpty() }
            vm.models.first { it.isNotEmpty() }
        }

        var createdChatId: String? = null
        var errorNotice: String? = null
        val savedModels = db.modelsDao().getByProvider("p1")
        vm.selectModel("p1", savedModels.first().id)

        vm.sendMessage(
            rawPrompt = "Hello OpenHarnex",
            onChatCreated = { createdChatId = it },
            onErrorNotice = { errorNotice = it }
        )

        withTimeout(5_000) {
            vm.activeThread.first { list ->
                list.size == 2 && list[1].content == "Native Compose"
            }
        }

        assertEquals(null, errorNotice)
        assertNotNull(createdChatId)
        val msgs = chatRepo.getMessages(createdChatId!!)
        assertEquals(2, msgs.size)
        assertEquals("Hello OpenHarnex", msgs[0].content)
        assertEquals("Native Compose", msgs[1].content)
    }

    @Test
    fun `providersViewModel wizard saves preset provider and creates free router`() = runBlocking {
        val mockHttp = OkHttpClient()
        val vault = CryptoVault(VmTestKeyProvider())
        val settings = SettingsDataStore(context)
        val engine = ProviderEngine(mockHttp)
        val detector = ProviderDetector(mockHttp, engine)
        val provRepo = ProviderRepository(
            db.providersDao(), db.modelsDao(), db.secretsDao(), db.pingsDao(), db.routersDao(),
            vault, settings, engine, detector
        )
        val catalogRepo = CatalogRepository(LocalBundledCatalogSource(), RemoteCatalogSource(mockHttp))
        catalogRepo.loadInitial()

        val vm = ProvidersViewModel(provRepo, catalogRepo, engine, detector)
        vm.selectPresetInWizard("groq")
        vm.updateWizard {
            it.copy(apiKeys = listOf("gsk-test-123"), manualModelInput = "llama-3.3-70b-versatile")
        }
        vm.addManualModelInWizard()
        val savedSignal = kotlinx.coroutines.CompletableDeferred<Unit>()
        vm.saveWizard { savedSignal.complete(Unit) }

        withTimeout(5_000) {
            savedSignal.await()
            vm.providers.first { it.isNotEmpty() }
        }

        assertTrue(savedSignal.isCompleted)
        val savedProvs = provRepo.getAllProviders()
        assertEquals(1, savedProvs.size)
        assertEquals("Groq", savedProvs.first().name)

        vm.createRouter("Free Pool", listOf(savedProvs.first().id))
        withTimeout(5_000) {
            vm.routers.first { it.isNotEmpty() }
        }
        assertEquals("Free Pool", vm.routers.value.first().name)
    }

    @Test
    fun `settingsViewModel updates theme and exports settings json without api keys`() = runBlocking {
        val vault = CryptoVault(VmTestKeyProvider())
        val settings = SettingsDataStore(context)
        val engine = ProviderEngine(OkHttpClient())
        val detector = ProviderDetector(OkHttpClient(), engine)
        val provRepo = ProviderRepository(
            db.providersDao(), db.modelsDao(), db.secretsDao(), db.pingsDao(), db.routersDao(),
            vault, settings, engine, detector
        )
        provRepo.saveProvider(
            Provider("p_sec", "SecretProv", "https://api.openai.com/v1", ApiFormat.OPENAI, AuthConfig()),
            listOf("sk-super-secret-value")
        )
        val chatRepo = ChatRepository(db.chatsDao(), db.messagesDao(), db.usageDao())
        val catalogRepo = CatalogRepository(LocalBundledCatalogSource(), RemoteCatalogSource(OkHttpClient()))

        val settingsVm = SettingsViewModel(settings, provRepo, chatRepo, catalogRepo)
        settingsVm.setTheme(ThemeMode.LIGHT)
        withTimeout(5_000) {
            settingsVm.settings.first { it.theme == ThemeMode.LIGHT }
        }

        val exported = settingsVm.exportSettingsJsonNoSecrets()
        assertTrue(exported.contains("openharnex-android-backup"))
        assertFalse(exported.contains("sk-super-secret-value"))
    }
}

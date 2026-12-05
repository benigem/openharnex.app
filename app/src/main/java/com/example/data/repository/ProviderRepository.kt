package com.example.data.repository

import com.example.core.crypto.CryptoVault
import com.example.core.datastore.SettingsDataStore
import com.example.data.local.ModelEntity
import com.example.data.local.ModelsDao
import com.example.data.local.PingEntity
import com.example.data.local.PingsDao
import com.example.data.local.ProviderEntity
import com.example.data.local.ProvidersDao
import com.example.data.local.RouterEntity
import com.example.data.local.RoutersDao
import com.example.data.local.SecretEntity
import com.example.data.local.SecretsDao
import com.example.data.network.DiscoveredModel
import com.example.data.network.ModelTestResult
import com.example.data.network.ProviderDetector
import com.example.data.network.ProviderEngine
import com.example.data.network.ProviderUrlValidator
import com.example.data.presets.ProviderPresets
import com.example.domain.model.AIModel
import com.example.domain.model.EncryptionMode
import com.example.domain.model.LocalRouter
import com.example.domain.model.PingResult
import com.example.domain.model.Provider
import com.example.domain.model.Tier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProviderRepository @Inject constructor(
    private val providersDao: ProvidersDao,
    private val modelsDao: ModelsDao,
    private val secretsDao: SecretsDao,
    private val pingsDao: PingsDao,
    private val routersDao: RoutersDao,
    private val cryptoVault: CryptoVault,
    private val settingsDataStore: SettingsDataStore,
    private val engine: ProviderEngine,
    private val detector: ProviderDetector
) {
    val providersFlow: Flow<List<Provider>> = providersDao.observeAll().map { list -> list.map { it.toDomain() } }
    val modelsFlow: Flow<List<AIModel>> = modelsDao.observeAll().map { list -> list.map { it.toDomain() } }
    val pingsFlow: Flow<List<PingResult>> = pingsDao.observeRecent().map { list -> list.map { it.toDomain() } }
    val routersFlow: Flow<List<LocalRouter>> = routersDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getProvider(id: String): Provider? = providersDao.getById(id)?.toDomain()

    suspend fun getAllProviders(): List<Provider> = providersDao.getAll().map { it.toDomain() }

    suspend fun getKeysForProvider(providerId: String): List<String> {
        val secret = secretsDao.getByProvider(providerId) ?: return emptyList()
        return cryptoVault.decryptKeys(secret.encryptedBlobJson)
    }

    suspend fun getActiveKeyForProvider(provider: Provider): String {
        val keys = getKeysForProvider(provider.id)
        if (keys.isEmpty()) return ""
        return keys[provider.activeKeyIndex.coerceIn(0, keys.lastIndex)]
    }

    suspend fun saveProvider(
        provider: Provider,
        apiKeys: List<String>?,
        discoveredModels: List<DiscoveredModel>? = null
    ): Provider {
        val now = System.currentTimeMillis()
        val validation = ProviderUrlValidator.validateAndNormalize(provider.baseUrl, provider.apiFormat)
        val cleanUrl = if (validation.valid) validation.normalizedUrl else provider.baseUrl.trim()

        val cleanedKeys = apiKeys?.map { it.trim() }?.filter { it.isNotEmpty() }
        val existingKeys = if (cleanedKeys == null) runCatching { getKeysForProvider(provider.id) }.getOrDefault(emptyList()) else cleanedKeys

        val updated = provider.copy(
            baseUrl = cleanUrl,
            hasKey = existingKeys.isNotEmpty(),
            keyCount = existingKeys.size,
            activeKeyIndex = provider.activeKeyIndex.coerceIn(0, (existingKeys.size - 1).coerceAtLeast(0)),
            updatedAt = now
        )
        providersDao.upsert(ProviderEntity.fromDomain(updated))

        if (cleanedKeys != null) {
            if (cleanedKeys.isEmpty()) {
                secretsDao.deleteByProvider(updated.id)
            } else {
                val encrypted = cryptoVault.encryptKeys(cleanedKeys)
                secretsDao.upsert(SecretEntity(updated.id, encrypted, now))
            }
        }

        if (discoveredModels != null) {
            val existing = modelsDao.getByProvider(updated.id).associateBy { it.modelId }
            val entities = discoveredModels.mapIndexed { idx, dm ->
                val prev = existing[dm.modelId]
                if (prev != null) {
                    prev.copy(
                        displayName = dm.displayName,
                        contextWindow = dm.contextWindow ?: prev.contextWindow,
                        tier = dm.tier.name,
                        updatedAt = now
                    )
                } else {
                    ModelEntity.fromDomain(engine.toAiModel(updated.id, dm, idx, source = "api"))
                }
            }
            modelsDao.upsertAll(entities)
        }

        return updated
    }

    suspend fun toggleProviderEnabled(providerId: String) {
        val current = providersDao.getById(providerId) ?: return
        providersDao.upsert(current.copy(enabled = !current.enabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleProviderFavorite(providerId: String) {
        val current = providersDao.getById(providerId) ?: return
        providersDao.upsert(current.copy(favorite = !current.favorite, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setActiveKeyIndex(providerId: String, index: Int) {
        val current = providersDao.getById(providerId) ?: return
        val maxIdx = (current.keyCount - 1).coerceAtLeast(0)
        providersDao.upsert(current.copy(activeKeyIndex = index.coerceIn(0, maxIdx), updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateProvider(providerId: String): Provider? {
        val source = getProvider(providerId) ?: return null
        val keys = runCatching { getKeysForProvider(providerId) }.getOrDefault(emptyList())
        val models = modelsDao.getByProvider(providerId).map { it.toDomain() }
        val now = System.currentTimeMillis()
        val copyId = "prov_${UUID.randomUUID().toString().take(10)}"
        val duplicated = source.copy(
            id = copyId,
            name = "${source.name} (copy)",
            favorite = false,
            createdAt = now,
            updatedAt = now
        )
        saveProvider(duplicated, keys)
        val duplicatedModels = models.mapIndexed { idx, m ->
            ModelEntity.fromDomain(
                m.copy(
                    id = "mod_${UUID.randomUUID().toString().take(12)}",
                    providerId = copyId,
                    sortOrder = idx,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        if (duplicatedModels.isNotEmpty()) modelsDao.upsertAll(duplicatedModels)
        return duplicated
    }

    suspend fun deleteProvider(providerId: String) {
        pingsDao.deleteByProvider(providerId)
        secretsDao.deleteByProvider(providerId)
        modelsDao.deleteByProvider(providerId)
        providersDao.deleteById(providerId)
    }

    suspend fun addManualModel(providerId: String, modelId: String, displayName: String? = null): AIModel? {
        val clean = modelId.trim()
        if (clean.isEmpty()) return null
        val existing = modelsDao.getByProvider(providerId)
        if (existing.any { it.modelId.equals(clean, ignoreCase = true) }) {
            return existing.first { it.modelId.equals(clean, ignoreCase = true) }.toDomain()
        }
        val provider = getProvider(providerId) ?: return null
        val curated = ProviderPresets.curatedFor(clean)
        val tier = when {
            ProviderUrlValidator.isLocalHost(provider.baseUrl) -> Tier.FREE
            clean.endsWith(":free", ignoreCase = true) -> Tier.FREE
            curated != null -> curated.tier
            else -> Tier.UNKNOWN
        }
        val discovered = DiscoveredModel(
            modelId = clean,
            displayName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: ProviderPresets.prettyModelName(clean),
            contextWindow = curated?.contextWindow,
            pricing = curated?.pricing,
            tier = tier
        )
        val model = engine.toAiModel(providerId, discovered, existing.size, source = "manual")
        modelsDao.upsert(ModelEntity.fromDomain(model))
        return model
    }

    suspend fun updateModel(model: AIModel) {
        modelsDao.upsert(ModelEntity.fromDomain(model.copy(updatedAt = System.currentTimeMillis())))
    }

    suspend fun toggleModelEnabled(modelId: String) {
        val current = modelsDao.getById(modelId) ?: return
        modelsDao.upsert(current.copy(enabled = !current.enabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleModelFavorite(modelId: String) {
        val current = modelsDao.getById(modelId) ?: return
        modelsDao.upsert(current.copy(favorite = !current.favorite, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteModel(modelId: String) {
        modelsDao.deleteById(modelId)
    }

    suspend fun refreshModelsFromProvider(providerId: String): Result<Int> {
        val provider = getProvider(providerId) ?: return Result.failure(IllegalArgumentException("Provider not found"))
        val key = getActiveKeyForProvider(provider)
        val result = engine.listModels(provider, key)
        return result.map { discovered ->
            saveProvider(provider, null, discovered)
            discovered.size
        }
    }

    suspend fun pingProvider(providerId: String): PingResult? {
        val provider = getProvider(providerId) ?: return null
        val key = runCatching { getActiveKeyForProvider(provider) }.getOrDefault("")
        val res = detector.pingProvider(provider, key)
        pingsDao.insert(PingEntity.fromDomain(res))
        return res
    }

    suspend fun pingAllProviders() {
        val all = getAllProviders().filter { it.enabled }
        for (p in all) {
            pingProvider(p.id)
        }
    }

    suspend fun testModel(providerId: String, model: AIModel): ModelTestResult {
        val provider = getProvider(providerId)
            ?: return ModelTestResult(false, 0, null, com.example.domain.model.ErrorKind.UNKNOWN, "Provider missing")
        val key = runCatching { getActiveKeyForProvider(provider) }.getOrDefault("")
        val result = engine.testModel(provider, key, model.modelId)
        pingsDao.insert(
            PingEntity.fromDomain(
                PingResult(
                    id = "ping_${UUID.randomUUID().toString().take(10)}",
                    providerId = providerId,
                    modelId = model.id,
                    latencyMs = result.latencyMs,
                    ok = result.ok,
                    httpStatus = result.httpStatus,
                    kind = result.kind,
                    message = result.message
                )
            )
        )
        return result
    }

    suspend fun createLocalRouter(name: String, providerIds: List<String>): Result<LocalRouter> {
        val trimmed = name.trim()
        if (trimmed.length !in 2..32) {
            return Result.failure(IllegalArgumentException("Router name must be 2 to 32 characters."))
        }
        if (providerIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one provider."))
        }
        val router = LocalRouter(
            id = "rtr_${UUID.randomUUID().toString().take(10)}",
            name = trimmed,
            providerIds = providerIds.distinct(),
            enabled = true
        )
        routersDao.upsert(RouterEntity.fromDomain(router))
        return Result.success(router)
    }

    suspend fun toggleRouterEnabled(router: LocalRouter) {
        routersDao.upsert(RouterEntity.fromDomain(router.copy(enabled = !router.enabled)))
    }

    suspend fun deleteRouter(id: String) {
        routersDao.deleteById(id)
    }

    suspend fun enablePassphraseVault(passphrase: String): Result<Unit> = runCatching {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        require(!cryptoVault.isLocked()) { "Unlock the vault before changing encryption mode." }
        val oldKey = cryptoVault.activeKey()
        val (salt, checkBlob) = cryptoVault.createPassphraseCheck(passphrase)
        val newKey = cryptoVault.activeKey()
        val secrets = secretsDao.getAll()
        val now = System.currentTimeMillis()
        for (sec in secrets) {
            val reEncrypted = cryptoVault.reEncryptKeys(sec.encryptedBlobJson, oldKey, newKey)
            secretsDao.upsert(sec.copy(encryptedBlobJson = reEncrypted, updatedAt = now))
        }
        settingsDataStore.setVaultMetadata(salt, checkBlob, EncryptionMode.PASSPHRASE)
    }

    suspend fun disablePassphraseVault(): Result<Unit> = runCatching {
        require(!cryptoVault.isLocked()) { "Unlock the vault first." }
        val oldKey = cryptoVault.activeKey()
        val deviceKey = cryptoVault.getDeviceKey()
        val secrets = secretsDao.getAll()
        val now = System.currentTimeMillis()
        for (sec in secrets) {
            val reEncrypted = cryptoVault.reEncryptKeys(sec.encryptedBlobJson, oldKey, deviceKey)
            secretsDao.upsert(sec.copy(encryptedBlobJson = reEncrypted, updatedAt = now))
        }
        cryptoVault.configurePassphraseMode(false)
        settingsDataStore.setVaultMetadata(null, null, EncryptionMode.DEVICE)
    }

    suspend fun clearAllProviders() {
        secretsDao.clearAll()
        providersDao.clearAll()
    }
}

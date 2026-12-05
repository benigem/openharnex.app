package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.catalog.CatalogRepository
import com.example.data.network.DiscoveredModel
import com.example.data.network.ModelTestResult
import com.example.data.network.ProviderDetector
import com.example.data.network.ProviderEngine
import com.example.data.network.ProviderUrlValidator
import com.example.data.presets.ProviderPresets
import com.example.data.repository.ProviderRepository
import com.example.domain.model.AIModel
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.CatalogProvider
import com.example.domain.model.CustomTemplate
import com.example.domain.model.LocalRouter
import com.example.domain.model.PingResult
import com.example.domain.model.ProbeStep
import com.example.domain.model.Provider
import com.example.domain.model.Tier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class WizardUiState(
    val step: Int = 1, // 1 = Preset, 2 = Connection, 3 = Models
    val editingProviderId: String? = null,
    val presetId: String? = null,
    val name: String = "",
    val baseUrl: String = "",
    val apiKeys: List<String> = listOf(""),
    val formatSelection: ApiFormat? = null, // null = Auto-detect
    val detectedFormat: ApiFormat? = null,
    val authHeader: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val extraHeadersText: String = "",
    val timeoutSec: Int = 45,
    val customTemplate: CustomTemplate = CustomTemplate(),
    val probing: Boolean = false,
    val probeSteps: List<ProbeStep> = emptyList(),
    val probeError: String? = null,
    val discoveredModels: List<DiscoveredModel> = emptyList(),
    val selectedModelIds: Set<String> = emptySet(),
    val manualModelInput: String = "",
    val saving: Boolean = false,
    val colorHex: String = "#8b7bff",
    val icon: String? = null
)

@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val providerRepository: ProviderRepository,
    private val catalogRepository: CatalogRepository,
    private val engine: ProviderEngine,
    private val detector: ProviderDetector
) : ViewModel() {

    val providers: StateFlow<List<Provider>> = providerRepository.providersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val models: StateFlow<List<AIModel>> = providerRepository.modelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pings: StateFlow<List<PingResult>> = providerRepository.pingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val routers: StateFlow<List<LocalRouter>> = providerRepository.routersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val catalog: StateFlow<List<CatalogProvider>> = catalogRepository.catalog
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val catalogSyncMessage: StateFlow<String?> = catalogRepository.syncMessage
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _wizard = MutableStateFlow(WizardUiState())
    val wizard: StateFlow<WizardUiState> = _wizard.asStateFlow()

    private val _workingIds = MutableStateFlow<Set<String>>(emptySet())
    val workingIds: StateFlow<Set<String>> = _workingIds.asStateFlow()

    private val _pingingAll = MutableStateFlow(false)
    val pingingAll: StateFlow<Boolean> = _pingingAll.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() { _statusBanner.value = null }

    fun initWizard(editingProviderId: String?, presetId: String?) {
        if (editingProviderId != null) {
            viewModelScope.launch {
                val p = providerRepository.getProvider(editingProviderId) ?: return@launch
                val keys = runCatching { providerRepository.getKeysForProvider(p.id) }.getOrDefault(emptyList())
                val existingModels = models.value.filter { it.providerId == p.id }
                _wizard.value = WizardUiState(
                    step = 2,
                    editingProviderId = p.id,
                    presetId = p.presetId,
                    name = p.name,
                    baseUrl = p.baseUrl,
                    apiKeys = if (keys.isEmpty()) listOf("") else keys,
                    formatSelection = p.apiFormat,
                    detectedFormat = p.apiFormat,
                    authHeader = p.auth.header,
                    authPrefix = p.auth.prefix,
                    extraHeadersText = p.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" },
                    timeoutSec = (p.timeoutMs / 1000L).toInt().coerceIn(5, 120),
                    customTemplate = p.customTemplate ?: CustomTemplate(),
                    discoveredModels = existingModels.map {
                        DiscoveredModel(it.modelId, it.displayName, it.contextWindow, it.pricing, it.effectiveTier)
                    },
                    selectedModelIds = existingModels.map { it.modelId }.toSet(),
                    colorHex = p.colorHex,
                    icon = p.icon
                )
            }
        } else if (presetId != null) {
            val preset = ProviderPresets.presetById(presetId)
            val cat = catalog.value.firstOrNull { it.id == presetId || it.name.equals(presetId, true) }
            if (preset != null) {
                _wizard.value = WizardUiState(
                    step = 2,
                    presetId = preset.id,
                    name = preset.name,
                    baseUrl = preset.baseUrl,
                    formatSelection = preset.apiFormat,
                    authHeader = preset.auth.header,
                    authPrefix = preset.auth.prefix,
                    extraHeadersText = preset.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" },
                    colorHex = preset.colorHex,
                    icon = preset.icon
                )
            } else if (cat != null) {
                _wizard.value = WizardUiState(
                    step = 2,
                    presetId = cat.id,
                    name = cat.name,
                    baseUrl = cat.baseUrl,
                    formatSelection = cat.apiFormat,
                    authHeader = cat.auth.header,
                    authPrefix = cat.auth.prefix,
                    colorHex = cat.colorHex,
                    icon = cat.icon,
                    discoveredModels = cat.models.map {
                        DiscoveredModel(it.modelId, it.displayName, it.contextWindow, it.pricing, it.tier)
                    },
                    selectedModelIds = cat.models.map { it.modelId }.toSet()
                )
            } else {
                _wizard.value = WizardUiState(step = 1)
            }
        } else {
            _wizard.value = WizardUiState(step = 1)
        }
    }

    fun selectPresetInWizard(presetId: String?) {
        if (presetId == null) {
            _wizard.value = WizardUiState(step = 2, formatSelection = null)
            return
        }
        val preset = ProviderPresets.presetById(presetId) ?: return
        _wizard.value = WizardUiState(
            step = 2,
            presetId = preset.id,
            name = preset.name,
            baseUrl = preset.baseUrl,
            formatSelection = preset.apiFormat,
            authHeader = preset.auth.header,
            authPrefix = preset.auth.prefix,
            extraHeadersText = preset.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" },
            colorHex = preset.colorHex,
            icon = preset.icon
        )
    }

    fun updateWizard(transform: (WizardUiState) -> WizardUiState) {
        _wizard.value = transform(_wizard.value)
    }

    fun probeAndAdvanceWizard() {
        val state = _wizard.value
        val firstKey = state.apiKeys.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val extraHeaders = parseExtraHeaders(state.extraHeadersText)

        viewModelScope.launch {
            _wizard.value = state.copy(probing = true, probeError = null, probeSteps = emptyList())
            val selectedFormat = state.formatSelection

            if (selectedFormat == null) {
                val res = detector.detectFormatAndModels(state.baseUrl, firstKey, extraHeaders) { step ->
                    _wizard.value = _wizard.value.copy(probeSteps = _wizard.value.probeSteps + step)
                }
                if (res.format != null) {
                    val tempProvider = Provider(
                        id = "probe",
                        name = state.name.ifBlank { "Custom Provider" },
                        baseUrl = res.baseUrl,
                        apiFormat = res.format,
                        auth = AuthConfig(state.authHeader, state.authPrefix)
                    )
                    val discovered = engine.listModels(tempProvider, firstKey).getOrElse {
                        res.models.map { DiscoveredModel(it, ProviderPresets.prettyModelName(it)) }
                    }
                    _wizard.value = _wizard.value.copy(
                        probing = false,
                        step = 3,
                        baseUrl = res.baseUrl,
                        detectedFormat = res.format,
                        discoveredModels = discovered,
                        selectedModelIds = discovered.take(25).map { it.modelId }.toSet(),
                        probeError = null
                    )
                } else {
                    _wizard.value = _wizard.value.copy(
                        probing = false,
                        probeError = res.error ?: "Could not detect provider endpoint."
                    )
                }
            } else {
                val validation = ProviderUrlValidator.validateAndNormalize(state.baseUrl, selectedFormat)
                if (!validation.valid) {
                    _wizard.value = _wizard.value.copy(probing = false, probeError = validation.errorMessage)
                    return@launch
                }
                val tempProvider = Provider(
                    id = "probe",
                    name = state.name.ifBlank { "Provider" },
                    baseUrl = validation.normalizedUrl,
                    apiFormat = selectedFormat,
                    auth = AuthConfig(state.authHeader, state.authPrefix),
                    extraHeaders = extraHeaders,
                    timeoutMs = state.timeoutSec * 1000L,
                    customTemplate = if (selectedFormat == ApiFormat.CUSTOM) state.customTemplate else null
                )
                val modelsResult = engine.listModels(tempProvider, firstKey)
                modelsResult
                    .onSuccess { list ->
                        _wizard.value = _wizard.value.copy(
                            probing = false,
                            step = 3,
                            baseUrl = validation.normalizedUrl,
                            detectedFormat = selectedFormat,
                            discoveredModels = list,
                            selectedModelIds = list.take(30).map { it.modelId }.toSet(),
                            probeError = null
                        )
                    }
                    .onFailure { err ->
                        // Allow advancing with manual model entry if endpoint has no /models
                        _wizard.value = _wizard.value.copy(
                            probing = false,
                            baseUrl = validation.normalizedUrl,
                            detectedFormat = selectedFormat,
                            probeError = "${err.message ?: "Model listing failed."} You can still continue and add a model ID manually."
                        )
                    }
            }
        }
    }

    fun skipProbeToModelsStep() {
        val state = _wizard.value
        val format = state.formatSelection ?: state.detectedFormat ?: ApiFormat.OPENAI
        val validation = ProviderUrlValidator.validateAndNormalize(state.baseUrl, format)
        if (!validation.valid) {
            _wizard.value = state.copy(probeError = validation.errorMessage)
            return
        }
        _wizard.value = state.copy(
            step = 3,
            baseUrl = validation.normalizedUrl,
            detectedFormat = format,
            probeError = null
        )
    }

    fun addManualModelInWizard() {
        val state = _wizard.value
        val id = state.manualModelInput.trim()
        if (id.isEmpty()) return
        val existing = state.discoveredModels.any { it.modelId.equals(id, true) }
        val nextModels = if (existing) state.discoveredModels else {
            val curated = ProviderPresets.curatedFor(id)
            state.discoveredModels + DiscoveredModel(
                modelId = id,
                displayName = ProviderPresets.prettyModelName(id),
                contextWindow = curated?.contextWindow,
                pricing = curated?.pricing,
                tier = curated?.tier ?: if (id.endsWith(":free", true)) Tier.FREE else Tier.UNKNOWN
            )
        }
        _wizard.value = state.copy(
            discoveredModels = nextModels,
            selectedModelIds = state.selectedModelIds + id,
            manualModelInput = ""
        )
    }

    fun saveWizard(onSaved: () -> Unit) {
        val state = _wizard.value
        val format = state.formatSelection ?: state.detectedFormat ?: ApiFormat.OPENAI
        val validation = ProviderUrlValidator.validateAndNormalize(state.baseUrl, format)
        if (!validation.valid) {
            _wizard.value = state.copy(probeError = validation.errorMessage)
            return
        }
        val cleanName = state.name.trim().ifEmpty { "Custom Provider" }
        val keys = state.apiKeys.map { it.trim() }.filter { it.isNotEmpty() }
        val selectedModels = state.discoveredModels.filter { it.modelId in state.selectedModelIds }

        viewModelScope.launch {
            _wizard.value = state.copy(saving = true)
            val now = System.currentTimeMillis()
            val existing = state.editingProviderId?.let { providerRepository.getProvider(it) }
            val provider = Provider(
                id = existing?.id ?: "prov_${UUID.randomUUID().toString().take(10)}",
                name = cleanName,
                baseUrl = validation.normalizedUrl,
                apiFormat = format,
                auth = AuthConfig(state.authHeader.trim(), state.authPrefix),
                extraHeaders = parseExtraHeaders(state.extraHeadersText),
                timeoutMs = state.timeoutSec * 1000L,
                enabled = existing?.enabled ?: true,
                favorite = existing?.favorite ?: false,
                sortOrder = existing?.sortOrder ?: providers.value.size,
                icon = state.icon,
                colorHex = state.colorHex,
                presetId = state.presetId,
                customTemplate = if (format == ApiFormat.CUSTOM) state.customTemplate else null,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            providerRepository.saveProvider(provider, keys, selectedModels)
            _wizard.value = state.copy(saving = false)
            _statusBanner.value = "Saved ${provider.name} (${selectedModels.size} models)."
            onSaved()
        }
    }

    fun pingProvider(providerId: String) {
        viewModelScope.launch {
            _workingIds.value = _workingIds.value + providerId
            val res = providerRepository.pingProvider(providerId)
            _workingIds.value = _workingIds.value - providerId
            if (res != null) {
                _statusBanner.value = if (res.ok) "Connected in ${res.latencyMs}ms" else (res.message ?: "Ping failed")
            }
        }
    }

    fun pingAllProviders() {
        viewModelScope.launch {
            _pingingAll.value = true
            providerRepository.pingAllProviders()
            _pingingAll.value = false
            _statusBanner.value = "Provider connectivity check finished."
        }
    }

    fun refreshProviderModels(providerId: String) {
        viewModelScope.launch {
            _workingIds.value = _workingIds.value + providerId
            providerRepository.refreshModelsFromProvider(providerId)
                .onSuccess { count -> _statusBanner.value = "Synced $count models." }
                .onFailure { err -> _statusBanner.value = err.message ?: "Failed to fetch models." }
            _workingIds.value = _workingIds.value - providerId
        }
    }

    fun testModel(providerId: String, model: AIModel) {
        viewModelScope.launch {
            _workingIds.value = _workingIds.value + model.id
            val res: ModelTestResult = providerRepository.testModel(providerId, model)
            _workingIds.value = _workingIds.value - model.id
            _statusBanner.value = res.message ?: if (res.ok) "Model OK (${res.latencyMs}ms)" else "Model test failed"
        }
    }

    fun toggleProviderEnabled(id: String) = viewModelScope.launch { providerRepository.toggleProviderEnabled(id) }
    fun toggleProviderFavorite(id: String) = viewModelScope.launch { providerRepository.toggleProviderFavorite(id) }
    fun setActiveKeyIndex(id: String, idx: Int) = viewModelScope.launch { providerRepository.setActiveKeyIndex(id, idx) }
    fun duplicateProvider(id: String) = viewModelScope.launch { providerRepository.duplicateProvider(id) }
    fun deleteProvider(id: String) = viewModelScope.launch { providerRepository.deleteProvider(id) }

    fun addManualModel(providerId: String, modelId: String) {
        viewModelScope.launch {
            val added = providerRepository.addManualModel(providerId, modelId)
            if (added != null) _statusBanner.value = "Added ${added.displayName}"
        }
    }

    fun toggleModelEnabled(id: String) = viewModelScope.launch { providerRepository.toggleModelEnabled(id) }
    fun toggleModelFavorite(id: String) = viewModelScope.launch { providerRepository.toggleModelFavorite(id) }
    fun updateModel(model: AIModel) = viewModelScope.launch { providerRepository.updateModel(model) }
    fun deleteModel(id: String) = viewModelScope.launch { providerRepository.deleteModel(id) }

    fun createRouter(name: String, providerIds: List<String>) {
        viewModelScope.launch {
            providerRepository.createLocalRouter(name, providerIds)
                .onSuccess { _statusBanner.value = "Created router \"${it.name}\"." }
                .onFailure { _statusBanner.value = it.message ?: "Could not create router." }
        }
    }

    fun toggleRouterEnabled(router: LocalRouter) = viewModelScope.launch { providerRepository.toggleRouterEnabled(router) }
    fun deleteRouter(id: String) = viewModelScope.launch { providerRepository.deleteRouter(id) }

    fun syncCatalog(remoteUrl: String) {
        viewModelScope.launch {
            catalogRepository.syncRemoteCatalog(remoteUrl)
        }
    }

    private fun parseExtraHeaders(raw: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        raw.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                if (key.isNotEmpty()) map[key] = value
            }
        }
        return map
    }
}

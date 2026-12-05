package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.datastore.SettingsDataStore
import com.example.data.catalog.CatalogRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.domain.model.AccentMode
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.SystemPreset
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

@Serializable
data class ExportedSettingsBundle(
    val format: String = "openharnex-android-backup",
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val theme: String,
    val accent: String,
    val language: String,
    val temperature: Float,
    val topP: Float,
    val maxTokens: Int,
    val systemPresets: List<SystemPreset>,
    val providersCount: Int
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val providerRepository: ProviderRepository,
    private val chatRepository: ChatRepository,
    private val catalogRepository: CatalogRepository
) : ViewModel() {

    private val exportJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val catalogEndpoint: StateFlow<String> = settingsDataStore.catalogEndpointFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val usageRecords: StateFlow<List<UsageRecord>> = chatRepository.usageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatus() { _statusMessage.value = null }

    fun setTheme(theme: ThemeMode) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(theme = theme) }
    }

    fun setAccent(accent: AccentMode) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(accent = accent) }
    }

    fun setLanguage(lang: AppLanguage) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(language = lang) }
    }

    fun setShowBackground(show: Boolean) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(showBackground = show) }
    }

    fun setShowReasoning(show: Boolean) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(showReasoning = show) }
    }

    fun updateGenerationDefaults(temperature: Float, topP: Float, maxTokens: Int) = viewModelScope.launch {
        settingsDataStore.updateSettings {
            it.copy(
                temperature = temperature.coerceIn(0f, 2f),
                topP = topP.coerceIn(0.05f, 1f),
                maxTokens = maxTokens.coerceIn(1, 200_000)
            )
        }
        _statusMessage.value = "Default generation parameters saved."
    }

    fun addSystemPreset(name: String, prompt: String) = viewModelScope.launch {
        val n = name.trim()
        val p = prompt.trim()
        if (n.isEmpty() || p.isEmpty()) return@launch
        val preset = SystemPreset("preset_${UUID.randomUUID().toString().take(8)}", n, p)
        settingsDataStore.updateSettings { it.copy(systemPresets = it.systemPresets + preset) }
    }

    fun removeSystemPreset(id: String) = viewModelScope.launch {
        settingsDataStore.updateSettings { it.copy(systemPresets = it.systemPresets.filterNot { p -> p.id == id }) }
    }

    fun enablePassphraseMode(passphrase: String, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            providerRepository.enablePassphraseVault(passphrase)
                .onSuccess { onComplete(true, "Passphrase encryption enabled.") }
                .onFailure { onComplete(false, it.message ?: "Failed to enable passphrase.") }
        }
    }

    fun disablePassphraseMode(onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            providerRepository.disablePassphraseVault()
                .onSuccess { onComplete(true, "Switched back to Android Keystore device mode.") }
                .onFailure { onComplete(false, it.message ?: "Failed to switch mode.") }
        }
    }

    fun syncCatalogEndpoint(url: String) = viewModelScope.launch {
        settingsDataStore.setCatalogEndpoint(url)
        catalogRepository.syncRemoteCatalog(url.trim())
    }

    suspend fun exportSettingsJsonNoSecrets(): String {
        val s = settings.value
        val provs = providerRepository.getAllProviders()
        val bundle = ExportedSettingsBundle(
            theme = s.theme.name,
            accent = s.accent.name,
            language = s.language.name,
            temperature = s.temperature,
            topP = s.topP,
            maxTokens = s.maxTokens,
            systemPresets = s.systemPresets,
            providersCount = provs.size
        )
        return exportJson.encodeToString(bundle)
    }

    fun clearAllChats() = viewModelScope.launch {
        chatRepository.clearAllChats()
        _statusMessage.value = "All conversations cleared."
    }

    fun resetEverything() = viewModelScope.launch {
        chatRepository.clearAllChats()
        providerRepository.clearAllProviders()
        settingsDataStore.clearAll()
        _statusMessage.value = "App reset to initial defaults."
    }
}

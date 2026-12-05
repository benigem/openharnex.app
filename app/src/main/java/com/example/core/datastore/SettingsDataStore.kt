package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccentMode
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.EncryptionMode
import com.example.domain.model.SystemPreset
import com.example.domain.model.ThemeMode
import com.example.domain.model.defaultSystemPresets
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.openHarnexDataStore: DataStore<Preferences> by preferencesDataStore(name = "openharnex_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    val settingsFlow: Flow<AppSettings> = context.openHarnexDataStore.data.map { prefs ->
        val presetsJson = prefs[KEY_SYSTEM_PRESETS]
        val presets = if (presetsJson.isNullOrBlank()) {
            defaultSystemPresets()
        } else {
            runCatching { json.decodeFromString<List<SystemPreset>>(presetsJson) }
                .getOrDefault(defaultSystemPresets())
        }

        AppSettings(
            theme = prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            accent = prefs[KEY_ACCENT]?.let { runCatching { AccentMode.valueOf(it) }.getOrNull() } ?: AccentMode.VIOLET,
            language = prefs[KEY_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.EN,
            showBackground = prefs[KEY_SHOW_BACKGROUND] ?: true,
            showReasoning = prefs[KEY_SHOW_REASONING] ?: true,
            autoPingMinutes = prefs[KEY_AUTO_PING_MINUTES] ?: 0,
            temperature = prefs[KEY_TEMPERATURE] ?: 0.7f,
            topP = prefs[KEY_TOP_P] ?: 1.0f,
            maxTokens = prefs[KEY_MAX_TOKENS] ?: 4096,
            encryptionMode = prefs[KEY_ENCRYPTION_MODE]?.let { runCatching { EncryptionMode.valueOf(it) }.getOrNull() } ?: EncryptionMode.DEVICE,
            defaultProviderId = prefs[KEY_DEFAULT_PROVIDER_ID],
            defaultModelId = prefs[KEY_DEFAULT_MODEL_ID],
            onboardingDone = prefs[KEY_ONBOARDING_DONE] ?: false,
            systemPresets = presets
        )
    }

    val vaultMetadataFlow: Flow<Pair<String?, String?>> = context.openHarnexDataStore.data.map { prefs ->
        prefs[KEY_VAULT_SALT] to prefs[KEY_VAULT_CHECK]
    }

    val catalogEndpointFlow: Flow<String> = context.openHarnexDataStore.data.map { prefs ->
        prefs[KEY_CATALOG_ENDPOINT] ?: ""
    }

    suspend fun getVaultMetadata(): Pair<String?, String?> {
        val prefs = context.openHarnexDataStore.data.first()
        return prefs[KEY_VAULT_SALT] to prefs[KEY_VAULT_CHECK]
    }

    suspend fun setVaultMetadata(salt: String?, check: String?, mode: EncryptionMode) {
        context.openHarnexDataStore.edit { prefs ->
            prefs[KEY_ENCRYPTION_MODE] = mode.name
            if (salt != null) prefs[KEY_VAULT_SALT] = salt else prefs.remove(KEY_VAULT_SALT)
            if (check != null) prefs[KEY_VAULT_CHECK] = check else prefs.remove(KEY_VAULT_CHECK)
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = settingsFlow.first()
        val next = transform(current)
        context.openHarnexDataStore.edit { prefs ->
            prefs[KEY_THEME] = next.theme.name
            prefs[KEY_ACCENT] = next.accent.name
            prefs[KEY_LANGUAGE] = next.language.name
            prefs[KEY_SHOW_BACKGROUND] = next.showBackground
            prefs[KEY_SHOW_REASONING] = next.showReasoning
            prefs[KEY_AUTO_PING_MINUTES] = next.autoPingMinutes
            prefs[KEY_TEMPERATURE] = next.temperature
            prefs[KEY_TOP_P] = next.topP
            prefs[KEY_MAX_TOKENS] = next.maxTokens
            prefs[KEY_ENCRYPTION_MODE] = next.encryptionMode.name
            if (next.defaultProviderId != null) prefs[KEY_DEFAULT_PROVIDER_ID] = next.defaultProviderId
            else prefs.remove(KEY_DEFAULT_PROVIDER_ID)
            if (next.defaultModelId != null) prefs[KEY_DEFAULT_MODEL_ID] = next.defaultModelId
            else prefs.remove(KEY_DEFAULT_MODEL_ID)
            prefs[KEY_ONBOARDING_DONE] = next.onboardingDone
            prefs[KEY_SYSTEM_PRESETS] = json.encodeToString(next.systemPresets)
        }
    }

    suspend fun setCatalogEndpoint(url: String) {
        context.openHarnexDataStore.edit { prefs ->
            prefs[KEY_CATALOG_ENDPOINT] = url.trim()
        }
    }

    suspend fun clearAll() {
        context.openHarnexDataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_ACCENT = stringPreferencesKey("accent")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_SHOW_BACKGROUND = booleanPreferencesKey("show_background")
        private val KEY_SHOW_REASONING = booleanPreferencesKey("show_reasoning")
        private val KEY_AUTO_PING_MINUTES = intPreferencesKey("auto_ping_minutes")
        private val KEY_TEMPERATURE = floatPreferencesKey("temperature")
        private val KEY_TOP_P = floatPreferencesKey("top_p")
        private val KEY_MAX_TOKENS = intPreferencesKey("max_tokens")
        private val KEY_ENCRYPTION_MODE = stringPreferencesKey("encryption_mode")
        private val KEY_DEFAULT_PROVIDER_ID = stringPreferencesKey("default_provider_id")
        private val KEY_DEFAULT_MODEL_ID = stringPreferencesKey("default_model_id")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val KEY_SYSTEM_PRESETS = stringPreferencesKey("system_presets")
        private val KEY_VAULT_SALT = stringPreferencesKey("vault_salt")
        private val KEY_VAULT_CHECK = stringPreferencesKey("vault_check")
        private val KEY_CATALOG_ENDPOINT = stringPreferencesKey("catalog_endpoint")
    }
}

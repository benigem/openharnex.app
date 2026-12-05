package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoVault
import com.example.core.datastore.SettingsDataStore
import com.example.data.catalog.CatalogRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.Chat
import com.example.domain.model.EncryptionMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppDestination { CHAT, PROVIDERS, CATALOG }

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val cryptoVault: CryptoVault,
    private val chatRepository: ChatRepository,
    private val providerRepository: ProviderRepository,
    private val catalogRepository: CatalogRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val chats: StateFlow<List<Chat>> = chatRepository.chatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _destination = MutableStateFlow(AppDestination.CHAT)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _vaultLocked = MutableStateFlow(false)
    val vaultLocked: StateFlow<Boolean> = _vaultLocked.asStateFlow()

    private val _unlockError = MutableStateFlow<String?>(null)
    val unlockError: StateFlow<String?> = _unlockError.asStateFlow()

    private val _sidebarOpen = MutableStateFlow(false)
    val sidebarOpen: StateFlow<Boolean> = _sidebarOpen.asStateFlow()

    private val _searchOpen = MutableStateFlow(false)
    val searchOpen: StateFlow<Boolean> = _searchOpen.asStateFlow()

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _modelPickerOpen = MutableStateFlow(false)
    val modelPickerOpen: StateFlow<Boolean> = _modelPickerOpen.asStateFlow()

    private val _chatSettingsOpen = MutableStateFlow(false)
    val chatSettingsOpen: StateFlow<Boolean> = _chatSettingsOpen.asStateFlow()

    private val _wizardOpen = MutableStateFlow(false)
    val wizardOpen: StateFlow<Boolean> = _wizardOpen.asStateFlow()

    private val _wizardEditingProviderId = MutableStateFlow<String?>(null)
    val wizardEditingProviderId: StateFlow<String?> = _wizardEditingProviderId.asStateFlow()

    private val _wizardPresetId = MutableStateFlow<String?>(null)
    val wizardPresetId: StateFlow<String?> = _wizardPresetId.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val initialSettings = settingsDataStore.settingsFlow.first()
            cryptoVault.configurePassphraseMode(initialSettings.encryptionMode == EncryptionMode.PASSPHRASE)
            _vaultLocked.value = cryptoVault.isLocked()
            catalogRepository.loadInitial()
            val existingChats = chatRepository.getAllChats()
            if (_activeChatId.value == null && existingChats.isNotEmpty()) {
                _activeChatId.value = existingChats.first().id
            }
        }
    }

    fun navigateTo(dest: AppDestination) {
        _destination.value = dest
    }

    fun selectChat(chatId: String) {
        _activeChatId.value = chatId
        _destination.value = AppDestination.CHAT
        _sidebarOpen.value = false
    }

    fun startNewChat() {
        _activeChatId.value = null
        _destination.value = AppDestination.CHAT
        _sidebarOpen.value = false
    }

    fun openSidebar(open: Boolean) { _sidebarOpen.value = open }
    fun openSearch(open: Boolean) { _searchOpen.value = open }
    fun openSettings(open: Boolean) { _settingsOpen.value = open }
    fun openModelPicker(open: Boolean) { _modelPickerOpen.value = open }
    fun openChatSettings(open: Boolean) { _chatSettingsOpen.value = open }

    fun openWizard(providerId: String? = null, presetId: String? = null) {
        _wizardEditingProviderId.value = providerId
        _wizardPresetId.value = presetId
        _wizardOpen.value = true
    }

    fun closeWizard() {
        _wizardOpen.value = false
        _wizardEditingProviderId.value = null
        _wizardPresetId.value = null
    }

    fun showMessage(msg: String) { _snackbarMessage.value = msg }
    fun clearMessage() { _snackbarMessage.value = null }

    fun unlockVault(passphrase: String) {
        viewModelScope.launch {
            val (salt, check) = settingsDataStore.getVaultMetadata()
            if (salt.isNullOrBlank()) {
                _unlockError.value = "No passphrase metadata found."
                return@launch
            }
            val ok = cryptoVault.unlockWithPassphrase(passphrase, salt, check)
            if (ok) {
                _vaultLocked.value = false
                _unlockError.value = null
            } else {
                _unlockError.value = "Incorrect passphrase."
            }
        }
    }

    fun lockVaultNow() {
        cryptoVault.lock()
        _vaultLocked.value = cryptoVault.isLocked()
    }

    fun refreshVaultLockState() {
        _vaultLocked.value = cryptoVault.isLocked()
    }

    fun renameChat(chatId: String, newTitle: String) {
        viewModelScope.launch {
            chatRepository.renameChat(chatId, newTitle)
        }
    }

    fun togglePinChat(chatId: String) {
        viewModelScope.launch {
            chatRepository.togglePin(chatId)
        }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            chatRepository.deleteChat(chatId)
            if (_activeChatId.value == chatId) {
                val remaining = chatRepository.getAllChats()
                _activeChatId.value = remaining.firstOrNull()?.id
            }
        }
    }

    fun setActiveChatIdInternal(chatId: String?) {
        _activeChatId.value = chatId
    }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.CornerSidebarContent
import com.example.ui.components.LiquidTopBar
import com.example.ui.components.PlasmaShaderBackground
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.ChatParamsDialog
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ModelPickerDialog
import com.example.ui.screens.ProviderWizardModal
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SearchChatsDialog
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.VaultUnlockOverlay
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.theme.OpenHarnexTheme
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object ChatRoute
@Serializable object ProvidersRoute
@Serializable object CatalogRoute

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OpenHarnexRoot()
        }
    }
}

@Composable
fun OpenHarnexRoot(
    mainViewModel: MainViewModel = hiltViewModel(),
    chatViewModel: ChatViewModel = hiltViewModel(),
    providersViewModel: ProvidersViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val chats by mainViewModel.chats.collectAsStateWithLifecycle()
    val destination by mainViewModel.destination.collectAsStateWithLifecycle()
    val activeChatId by mainViewModel.activeChatId.collectAsStateWithLifecycle()
    val vaultLocked by mainViewModel.vaultLocked.collectAsStateWithLifecycle()
    val unlockError by mainViewModel.unlockError.collectAsStateWithLifecycle()
    val sidebarOpen by mainViewModel.sidebarOpen.collectAsStateWithLifecycle()
    val searchOpen by mainViewModel.searchOpen.collectAsStateWithLifecycle()
    val settingsOpen by mainViewModel.settingsOpen.collectAsStateWithLifecycle()
    val modelPickerOpen by mainViewModel.modelPickerOpen.collectAsStateWithLifecycle()
    val chatSettingsOpen by mainViewModel.chatSettingsOpen.collectAsStateWithLifecycle()
    val wizardOpen by mainViewModel.wizardOpen.collectAsStateWithLifecycle()
    val wizardEditingProviderId by mainViewModel.wizardEditingProviderId.collectAsStateWithLifecycle()
    val wizardPresetId by mainViewModel.wizardPresetId.collectAsStateWithLifecycle()
    val snackbarMessage by mainViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val providerBanner by providersViewModel.statusBanner.collectAsStateWithLifecycle()
    val settingsBanner by settingsViewModel.statusMessage.collectAsStateWithLifecycle()

    val activeChat by chatViewModel.activeChat.collectAsStateWithLifecycle()
    val activeThread by chatViewModel.activeThread.collectAsStateWithLifecycle()
    val providers by chatViewModel.providers.collectAsStateWithLifecycle()
    val models by chatViewModel.models.collectAsStateWithLifecycle()
    val routers by chatViewModel.routers.collectAsStateWithLifecycle()
    val pings by providersViewModel.pings.collectAsStateWithLifecycle()
    val searchResults by chatViewModel.searchResults.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(activeChatId) {
        chatViewModel.setActiveChatId(activeChatId)
    }

    BackHandler(enabled = destination != AppDestination.CHAT) {
        mainViewModel.navigateTo(AppDestination.CHAT)
    }

    LaunchedEffect(destination) {
        val targetRoute: Any = when (destination) {
            AppDestination.CHAT -> ChatRoute
            AppDestination.PROVIDERS -> ProvidersRoute
            AppDestination.CATALOG -> CatalogRoute
        }
        navController.navigate(targetRoute) {
            launchSingleTop = true
            popUpTo(ChatRoute) { inclusive = false }
        }
    }

    LaunchedEffect(sidebarOpen) {
        if (sidebarOpen && !drawerState.isOpen) drawerState.open()
        else if (!sidebarOpen && drawerState.isOpen) drawerState.close()
    }
    LaunchedEffect(drawerState.isClosed) {
        if (drawerState.isClosed && sidebarOpen) mainViewModel.openSidebar(false)
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            mainViewModel.clearMessage()
        }
    }
    LaunchedEffect(providerBanner) {
        providerBanner?.let {
            snackbarHostState.showSnackbar(it)
            providersViewModel.clearStatusBanner()
        }
    }
    LaunchedEffect(settingsBanner) {
        settingsBanner?.let {
            snackbarHostState.showSnackbar(it)
            settingsViewModel.clearStatus()
        }
    }

    OpenHarnexTheme(
        themeMode = settings.theme,
        accentMode = settings.accent,
        language = settings.language
    ) {
        val colors = LocalOpenHarnexColors.current

        if (vaultLocked) {
            VaultUnlockOverlay(
                error = unlockError,
                onUnlock = mainViewModel::unlockVault
            )
            return@OpenHarnexTheme
        }

        val sidebarContent: @Composable () -> Unit = {
            CornerSidebarContent(
                chats = chats,
                activeChatId = activeChatId,
                currentDestination = destination,
                onNewChat = {
                    mainViewModel.startNewChat()
                    scope.launch { drawerState.close() }
                },
                onSelectChat = { chatId ->
                    mainViewModel.selectChat(chatId)
                    scope.launch { drawerState.close() }
                },
                onRenameChat = mainViewModel::renameChat,
                onTogglePin = mainViewModel::togglePinChat,
                onDeleteChat = mainViewModel::deleteChat,
                onOpenSearch = {
                    scope.launch { drawerState.close() }
                    mainViewModel.openSearch(true)
                },
                onOpenProviders = {
                    mainViewModel.navigateTo(AppDestination.PROVIDERS)
                    scope.launch { drawerState.close() }
                },
                onOpenCatalog = {
                    mainViewModel.navigateTo(AppDestination.CATALOG)
                    scope.launch { drawerState.close() }
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    mainViewModel.openSettings(true)
                }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val availableWidth = maxWidth
            val isWide = availableWidth >= 840.dp
            val showCompactLabels = availableWidth >= 440.dp

            val mainScaffold: @Composable () -> Unit = {
                Scaffold(
                    containerColor = colors.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
                        if (settings.showBackground && destination == AppDestination.CHAT && activeThread.isEmpty()) {
                            PlasmaShaderBackground(enabled = true, modifier = Modifier.fillMaxSize())
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ChatRoute,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable<ChatRoute> {
                                ChatScreen(
                                    chatViewModel = chatViewModel,
                                    settings = settings,
                                    onChatCreated = { newId -> mainViewModel.setActiveChatIdInternal(newId) },
                                    onOpenProviders = { mainViewModel.navigateTo(AppDestination.PROVIDERS) },
                                    onOpenWizard = { mainViewModel.openWizard() },
                                    onOpenCatalog = { mainViewModel.navigateTo(AppDestination.CATALOG) },
                                    onOpenModelPicker = { mainViewModel.openModelPicker(true) },
                                    onShowMessage = mainViewModel::showMessage
                                )
                            }
                            composable<ProvidersRoute> {
                                ProvidersScreen(
                                    viewModel = providersViewModel,
                                    onOpenWizard = { id -> mainViewModel.openWizard(providerId = id) },
                                    onShowMessage = mainViewModel::showMessage
                                )
                            }
                            composable<CatalogRoute> {
                                CatalogScreen(
                                    viewModel = providersViewModel,
                                    onConnectCatalogProvider = { cat -> mainViewModel.openWizard(presetId = cat.id) }
                                )
                            }
                        }

                        LiquidTopBar(
                            destination = destination,
                            hasActiveChat = activeChat != null,
                            showCompactLabels = showCompactLabels,
                            onOpenSidebar = {
                                if (!isWide) mainViewModel.openSidebar(true)
                            },
                            onNavigate = { target -> mainViewModel.navigateTo(target) },
                            onOpenSearch = { mainViewModel.openSearch(true) },
                            onOpenSettings = { mainViewModel.openSettings(true) },
                            onOpenChatSettings = { mainViewModel.openChatSettings(true) }
                        )
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.width(296.dp).fillMaxHeight()) {
                        sidebarContent()
                    }
                    VerticalDivider(color = colors.border)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        mainScaffold()
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = Color.Transparent,
                            modifier = Modifier.width(308.dp)
                        ) {
                            sidebarContent()
                        }
                    }
                ) {
                    mainScaffold()
                }
            }
        }

        // Modals
        if (wizardOpen) {
            ProviderWizardModal(
                viewModel = providersViewModel,
                editingProviderId = wizardEditingProviderId,
                presetId = wizardPresetId,
                onDismiss = mainViewModel::closeWizard
            )
        }

        if (modelPickerOpen) {
            val (selProv, selMod) = chatViewModel.resolveSelectedTarget()
            ModelPickerDialog(
                providers = providers,
                models = models,
                routers = routers,
                pings = pings,
                selectedProviderId = activeChat?.providerId ?: selProv?.id,
                selectedModelId = activeChat?.modelId ?: selMod?.id,
                onSelectModel = chatViewModel::selectModel,
                onSelectRouter = chatViewModel::selectRouterAsTarget,
                onOpenProviders = { mainViewModel.navigateTo(AppDestination.PROVIDERS) },
                onDismiss = { mainViewModel.openModelPicker(false) }
            )
        }

        if (searchOpen) {
            SearchChatsDialog(
                results = searchResults,
                onQueryChange = chatViewModel::searchAllChats,
                onSelectMatch = { chatId -> mainViewModel.selectChat(chatId) },
                onDismiss = { mainViewModel.openSearch(false) }
            )
        }

        if (settingsOpen) {
            SettingsDialog(
                viewModel = settingsViewModel,
                onLockVaultNow = mainViewModel::lockVaultNow,
                onRefreshVaultLockState = mainViewModel::refreshVaultLockState,
                onShowMessage = mainViewModel::showMessage,
                onDismiss = { mainViewModel.openSettings(false) }
            )
        }

        if (chatSettingsOpen && activeChat != null) {
            val chat = activeChat!!
            val (_, selMod) = chatViewModel.resolveSelectedTarget()
            ChatParamsDialog(
                chat = chat,
                thread = activeThread,
                model = selMod,
                settings = settings,
                onExportMarkdown = {
                    val md = chatViewModel.exportChatMarkdown(chat)
                    mainViewModel.showMessage("Conversation Markdown copied to clipboard")
                    md
                },
                onDismiss = { mainViewModel.openChatSettings(false) },
                onUpdateParams = chatViewModel::updateChatParams,
                onUpdateSystemPrompt = chatViewModel::updateSystemPrompt
            )
        }
    }
}

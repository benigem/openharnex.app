package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AIModel
import com.example.domain.model.AccentMode
import com.example.domain.model.AppLanguage
import com.example.domain.model.Capability
import com.example.domain.model.CatalogProvider
import com.example.domain.model.EncryptionMode
import com.example.domain.model.LocalRouter
import com.example.domain.model.PingResult
import com.example.domain.model.Provider
import com.example.domain.model.ThemeMode
import com.example.domain.model.Tier
import com.example.ui.components.OpenHarnexBrandMark
import com.example.ui.components.ProviderBrandTile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.SearchMatch
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ModelPickerDialog(
    providers: List<Provider>,
    models: List<AIModel>,
    routers: List<LocalRouter>,
    pings: List<PingResult>,
    selectedProviderId: String?,
    selectedModelId: String?,
    onSelectModel: (providerId: String, modelId: String) -> Unit,
    onSelectRouter: (LocalRouter) -> Unit,
    onOpenProviders: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var query by remember { mutableStateOf("") }
    var tierFilter by remember { mutableStateOf("all") } // all | free | paid

    val enabledProviders = remember(providers) { providers.filter { it.enabled } }
    val providerMap = remember(enabledProviders) { enabledProviders.associateBy { it.id } }

    val filteredModels = remember(models, providerMap, query, tierFilter) {
        val needle = query.trim().lowercase()
        models.filter { m ->
            val p = providerMap[m.providerId] ?: return@filter false
            if (!m.enabled) return@filter false
            val matchesTier = when (tierFilter) {
                "free" -> m.effectiveTier == Tier.FREE
                "paid" -> m.effectiveTier == Tier.PAID
                else -> true
            }
            val matchesSearch = needle.isEmpty() ||
                m.displayName.lowercase().contains(needle) ||
                m.modelId.lowercase().contains(needle) ||
                p.name.lowercase().contains(needle)
            matchesTier && matchesSearch
        }.sortedWith(
            compareBy<AIModel>(
                { it.effectiveTier != Tier.FREE },
                { !it.favorite },
                { it.displayName.lowercase() }
            )
        )
    }

    val grouped = remember(filteredModels, enabledProviders) {
        enabledProviders.mapNotNull { p ->
            val list = filteredModels.filter { it.providerId == p.id }
            if (list.isEmpty()) null else p to list
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface1,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                .testTag("model_picker_dialog")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose model", style = MaterialTheme.typography.titleLarge, color = colors.foreground)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.muted)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search models or providers…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "free" to "Free first", "paid" to "Paid").forEach { (k, label) ->
                        val active = tierFilter == k
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.primarySoft else colors.surface2)
                                .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                                .clickable { tierFilter = k }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(label, fontSize = 12.sp, color = if (active) colors.primary else colors.muted)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.border)
                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 460.dp)
                ) {
                    val activeRouters = routers.filter { it.enabled }
                    if (activeRouters.isNotEmpty()) {
                        item {
                            Text(
                                "LOCAL FAILOVER ROUTERS",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = colors.faint,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(activeRouters, key = { it.id }) { router ->
                            val isSelected = selectedProviderId == "router" && selectedModelId == "router:${router.id}"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colors.primarySoft else colors.surface2)
                                    .border(1.dp, if (isSelected) colors.primary else colors.border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectRouter(router)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Outlined.Route, contentDescription = null, tint = colors.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(router.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                                    Text("Auto-failover across ${router.providerIds.size} providers", fontSize = 11.sp, color = colors.muted)
                                }
                                if (isSelected) Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = colors.primary)
                            }
                        }
                    }

                    if (grouped.isEmpty()) {
                        item {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)
                            ) {
                                Text("No matching models found", fontSize = 14.sp, color = colors.muted)
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(onClick = {
                                    onDismiss()
                                    onOpenProviders()
                                }) { Text("Manage providers") }
                            }
                        }
                    } else {
                        grouped.forEach { (provider, provModels) ->
                            val latestPing = pings.firstOrNull { it.providerId == provider.id && it.modelId == null }
                            item(key = "header_${provider.id}") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                ) {
                                    ProviderBrandTile(provider.name, provider.icon, provider.colorHex, size = 20.dp)
                                    Text(
                                        text = provider.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.foregroundSoft
                                    )
                                    latestPing?.let { ping ->
                                        val dotColor = if (ping.ok) colors.success else colors.destructive
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                                        if (ping.ok) {
                                            Text("${ping.latencyMs}ms", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = colors.faint)
                                        }
                                    }
                                }
                            }
                            items(provModels, key = { it.id }) { m ->
                                val selected = m.providerId == selectedProviderId && (m.id == selectedModelId || m.modelId == selectedModelId)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) colors.primarySoft else Color.Transparent)
                                        .clickable {
                                            onSelectModel(m.providerId, m.id)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = m.displayName,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.foreground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            TierPill(m.effectiveTier)
                                            if (m.favorite) {
                                                Icon(Icons.Outlined.Star, contentDescription = null, tint = colors.warning, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = m.modelId,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.5.sp,
                                                color = colors.faint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            m.contextWindow?.let { cw ->
                                                Text(
                                                    text = "${cw / 1000}K ctx",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    color = colors.muted
                                                )
                                            }
                                        }
                                    }
                                    if (selected) {
                                        Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = colors.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchChatsDialog(
    results: List<SearchMatch>,
    onQueryChange: (String) -> Unit,
    onSelectMatch: (chatId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var query by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface1,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                .testTag("search_chats_dialog")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Search conversations", style = MaterialTheme.typography.titleLarge, color = colors.foreground)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.muted)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        onQueryChange(it)
                    },
                    placeholder = { Text("Search messages across all local chats…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("search_dialog_input")
                )

                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    if (query.isBlank()) {
                        item {
                            Text(
                                "Type a keyword to search across your saved conversations.",
                                fontSize = 13.sp,
                                color = colors.faint,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    } else if (results.isEmpty()) {
                        item {
                            Text(
                                "No messages matched \"$query\".",
                                fontSize = 13.sp,
                                color = colors.muted,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(results, key = { it.message.id }) { match ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectMatch(match.chat.id)
                                        onDismiss()
                                    }
                                    .padding(12.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = match.chat.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(match.message.createdAt)),
                                        fontSize = 10.5.sp,
                                        color = colors.faint
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = match.message.content.replace("\n", " "),
                                    fontSize = 12.5.sp,
                                    color = colors.foregroundSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    viewModel: SettingsViewModel,
    onLockVaultNow: () -> Unit,
    onRefreshVaultLockState: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val catalogEndpoint by viewModel.catalogEndpoint.collectAsStateWithLifecycle()
    val usageRecords by viewModel.usageRecords.collectAsStateWithLifecycle()

    var temp by remember(settings.temperature) { mutableFloatStateOf(settings.temperature) }
    var topP by remember(settings.topP) { mutableFloatStateOf(settings.topP) }
    var maxTokText by remember(settings.maxTokens) { mutableStateOf(settings.maxTokens.toString()) }
    var presetName by remember { mutableStateOf("") }
    var presetPrompt by remember { mutableStateOf("") }
    var catalogUrlDraft by remember(catalogEndpoint) { mutableStateOf(catalogEndpoint) }
    var passphraseDraft by remember { mutableStateOf("") }
    var confirmClearChats by remember { mutableStateOf(false) }
    var confirmResetAll by remember { mutableStateOf(false) }

    val totalTokens = remember(usageRecords) { usageRecords.sumOf { it.promptTokens + it.completionTokens } }
    val totalCost = remember(usageRecords) { usageRecords.mapNotNull { it.estimatedCostUsd }.sum() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = colors.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge, color = colors.foreground)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close settings", tint = colors.foreground)
                    }
                }
                HorizontalDivider(color = colors.border)

                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // 1. Appearance & Language
                    SettingsSectionCard("Appearance & Language") {
                        Text("Theme", fontSize = 12.sp, color = colors.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                ChoicePill(
                                    label = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                    selected = settings.theme == mode,
                                    onClick = { viewModel.setTheme(mode) }
                                )
                            }
                        }

                        Text("Accent Palette", fontSize = 12.sp, color = colors.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AccentMode.entries.forEach { acc ->
                                ChoicePill(
                                    label = acc.name.lowercase().replaceFirstChar { it.uppercase() },
                                    selected = settings.accent == acc,
                                    onClick = { viewModel.setAccent(acc) }
                                )
                            }
                        }

                        Text("Language / Layout", fontSize = 12.sp, color = colors.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoicePill("English (LTR)", settings.language == AppLanguage.EN) { viewModel.setLanguage(AppLanguage.EN) }
                            ChoicePill("فارسی (RTL)", settings.language == AppLanguage.FA) { viewModel.setLanguage(AppLanguage.FA) }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Animated plasma backdrop", fontSize = 13.sp, color = colors.foreground)
                            Switch(checked = settings.showBackground, onCheckedChange = viewModel::setShowBackground)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Show model reasoning / thinking", fontSize = 13.sp, color = colors.foreground)
                            Switch(checked = settings.showReasoning, onCheckedChange = viewModel::setShowReasoning)
                        }
                    }

                    // 2. Generation Defaults
                    SettingsSectionCard("Default Generation Parameters") {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Temperature", fontSize = 12.5.sp, color = colors.foreground)
                            Text(String.format("%.2f", temp), fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = colors.primary)
                        }
                        Slider(value = temp, onValueChange = { temp = it }, valueRange = 0f..2f)

                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Top-P", fontSize = 12.5.sp, color = colors.foreground)
                            Text(String.format("%.2f", topP), fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = colors.primary)
                        }
                        Slider(value = topP, onValueChange = { topP = it }, valueRange = 0.05f..1f)

                        OutlinedTextField(
                            value = maxTokText,
                            onValueChange = { maxTokText = it.filter { c -> c.isDigit() } },
                            label = { Text("Default max tokens") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            viewModel.updateGenerationDefaults(temp, topP, maxTokText.toIntOrNull() ?: 4096)
                            onShowMessage("Default generation parameters saved.")
                        }) { Text("Save defaults") }
                    }

                    // 3. System Prompt Presets
                    SettingsSectionCard("System Prompt Presets") {
                        settings.systemPresets.forEach { preset ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface2)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                                    Text(preset.prompt, fontSize = 11.5.sp, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.removeSystemPreset(preset.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete preset", tint = colors.faint)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = presetName,
                            onValueChange = { presetName = it },
                            label = { Text("New preset name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = presetPrompt,
                            onValueChange = { presetPrompt = it },
                            label = { Text("System prompt text") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = {
                            if (presetName.isNotBlank() && presetPrompt.isNotBlank()) {
                                viewModel.addSystemPreset(presetName, presetPrompt)
                                presetName = ""
                                presetPrompt = ""
                            }
                        }) { Text("Add preset") }
                    }

                    // 4. Security & Credential Vault
                    SettingsSectionCard("Security & Encrypted Vault") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (settings.encryptionMode == EncryptionMode.PASSPHRASE)
                                    "Mode: Passphrase + PBKDF2 AES-256-GCM"
                                else
                                    "Mode: Android Keystore Hardware AES-256-GCM",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.foreground
                            )
                        }
                        Text(
                            "API keys are encrypted in local Room storage and transmitted exclusively to your chosen HTTPS provider endpoints.",
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                        if (settings.encryptionMode == EncryptionMode.DEVICE) {
                            OutlinedTextField(
                                value = passphraseDraft,
                                onValueChange = { passphraseDraft = it },
                                label = { Text("Set vault passphrase (min 8 chars)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.enablePassphraseMode(passphraseDraft) { ok, msg ->
                                        onShowMessage(msg)
                                        if (ok) {
                                            passphraseDraft = ""
                                            onRefreshVaultLockState()
                                        }
                                    }
                                },
                                enabled = passphraseDraft.length >= 8
                            ) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Switch to Passphrase Mode")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    onLockVaultNow()
                                    onDismiss()
                                }) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lock Vault Now")
                                }
                                TextButton(onClick = {
                                    viewModel.disablePassphraseMode { ok, msg ->
                                        onShowMessage(msg)
                                        if (ok) onRefreshVaultLockState()
                                    }
                                }) {
                                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Use Device Keystore")
                                }
                            }
                        }
                    }

                    // 5. Usage & Cost Summary
                    SettingsSectionCard("Usage & Cost Summary") {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("Total tokens", fontSize = 11.5.sp, color = colors.muted)
                                Text(totalTokens.toString(), fontFamily = JetBrainsMonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Estimated cost", fontSize = 11.5.sp, color = colors.muted)
                                Text(String.format("$%.4f", totalCost), fontFamily = JetBrainsMonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                        }
                        Text("${usageRecords.size} completed turns tracked locally.", fontSize = 11.5.sp, color = colors.faint)
                    }

                    // 6. Optional Remote Catalog Sync
                    SettingsSectionCard("Optional Remote Catalog Endpoint") {
                        Text(
                            "Leave empty to use the bundled offline provider catalog. Provide a public HTTPS catalog JSON URL to sync updates.",
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                        OutlinedTextField(
                            value = catalogUrlDraft,
                            onValueChange = { catalogUrlDraft = it },
                            placeholder = { Text("https://example.com/catalog.json") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = {
                            viewModel.syncCatalogEndpoint(catalogUrlDraft)
                            onShowMessage("Catalog sync triggered")
                        }) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Catalog")
                        }
                    }

                    // 7. Data Export & Danger Zone
                    SettingsSectionCard("Backup & Storage") {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val exported = viewModel.exportSettingsJsonNoSecrets()
                                    clipboard.setText(AnnotatedString(exported))
                                    onShowMessage("Settings JSON (without API keys) copied to clipboard.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Settings JSON (No Secrets)")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { confirmClearChats = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Clear all chats", color = colors.destructive) }
                            OutlinedButton(
                                onClick = { confirmResetAll = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Reset all data", color = colors.destructive) }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearChats) {
        AlertDialog(
            onDismissRequest = { confirmClearChats = false },
            title = { Text("Clear all chats?") },
            text = { Text("All local conversations and usage history will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllChats()
                    confirmClearChats = false
                    onShowMessage("All chats cleared")
                }) { Text("Clear", color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { confirmClearChats = false }) { Text("Cancel") } }
        )
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Reset everything?") },
            text = { Text("Deletes all providers, encrypted API keys, chats, and resets preferences.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetEverything()
                    confirmResetAll = false
                    onShowMessage("App reset to defaults")
                }) { Text("Reset", color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { confirmResetAll = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface1)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.foreground)
        content()
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalOpenHarnexColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.primarySoft else colors.surface2)
            .border(1.dp, if (selected) colors.primary else colors.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.muted
        )
    }
}

@Composable
fun CatalogScreen(
    viewModel: ProvidersViewModel,
    onConnectCatalogProvider: (CatalogProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val syncMsg by viewModel.catalogSyncMessage.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember(catalog) {
        listOf("All") + catalog.map { it.category }.distinct()
    }

    val filtered = remember(catalog, query, selectedCategory) {
        val needle = query.trim().lowercase()
        catalog.filter { p ->
            val matchesCat = selectedCategory == "All" || p.category == selectedCategory
            val matchesQuery = needle.isEmpty() ||
                p.name.lowercase().contains(needle) ||
                p.description.lowercase().contains(needle) ||
                p.models.any { it.displayName.lowercase().contains(needle) || it.modelId.lowercase().contains(needle) }
            matchesCat && matchesQuery
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 84.dp, bottom = 32.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize().testTag("catalog_screen")
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth()) {
                Text("Provider & Model Catalog", style = MaterialTheme.typography.headlineMedium, color = colors.foreground)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pre-configured provider templates and curated frontier/open models. Tap Connect to enter your own API key.",
                    fontSize = 12.5.sp,
                    color = colors.muted
                )
                syncMsg?.let { msg ->
                    Spacer(Modifier.height(6.dp))
                    Text(msg, fontSize = 11.5.sp, color = colors.accentCyan)
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search catalog providers or models…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    categories.forEach { cat ->
                        ChoicePill(cat, selectedCategory == cat) { selectedCategory = cat }
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { catProvider ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surface1)
                    .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ProviderBrandTile(catProvider.name, catProvider.icon, catProvider.colorHex, size = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(catProvider.name, style = MaterialTheme.typography.titleMedium, color = colors.foreground)
                            Text(
                                text = catProvider.category,
                                fontSize = 10.sp,
                                color = colors.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.primarySoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(catProvider.description, fontSize = 12.sp, color = colors.muted)
                    }
                    Button(
                        onClick = { onConnectCatalogProvider(catProvider) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Connect", fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = colors.border)

                catProvider.models.forEach { m ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surface2.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(m.displayName, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                                if (m.recommended) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.primarySoft)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.primary, modifier = Modifier.size(10.dp))
                                        Text("Top", fontSize = 9.5.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                TierPill(m.tier)
                            }
                            Text(m.description, fontSize = 11.5.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                                Text(m.modelId, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = colors.faint)
                                m.contextWindow?.let { cw ->
                                    Text("· ${cw / 1000}K ctx", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = colors.faint)
                                }
                                if (Capability.REASONING in m.capabilities) {
                                    Text("· Reasoning", fontSize = 10.sp, color = colors.accentCyan)
                                }
                            }
                        }
                        m.pricing?.let { pr ->
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (pr.promptPerMillionUsd == 0.0) "$0 / 1M" else "$${pr.promptPerMillionUsd} / 1M",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = if (pr.promptPerMillionUsd == 0.0) colors.success else colors.foregroundSoft
                                )
                                Icon(Icons.Outlined.Bolt, contentDescription = null, tint = colors.faint, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultUnlockOverlay(
    error: String?,
    onUnlock: (String) -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var passphrase by remember { mutableStateOf("") }

    Surface(
        color = colors.background,
        modifier = Modifier.fillMaxSize().testTag("vault_unlock_overlay")
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface1)
                    .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                    .padding(24.dp)
            ) {
                OpenHarnexBrandMark(size = 44.dp)
                Text("Unlock Encrypted Vault", style = MaterialTheme.typography.titleLarge, color = colors.foreground)
                Text(
                    "Enter your vault passphrase to decrypt local provider API keys in memory.",
                    fontSize = 12.5.sp,
                    color = colors.muted
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_passphrase_input")
                )
                error?.let {
                    Text(it, fontSize = 12.sp, color = colors.destructive)
                }
                Button(
                    onClick = { onUnlock(passphrase) },
                    enabled = passphrase.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("vault_unlock_button")
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock")
                }
            }
        }
    }
}

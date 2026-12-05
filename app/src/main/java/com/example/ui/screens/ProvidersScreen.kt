package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AIModel
import com.example.domain.model.LocalRouter
import com.example.domain.model.PingResult
import com.example.domain.model.Provider
import com.example.domain.model.Tier
import com.example.ui.components.ProviderBrandTile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.viewmodel.ProvidersViewModel

@Composable
fun ProvidersScreen(
    viewModel: ProvidersViewModel,
    onOpenWizard: (providerId: String?) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val pings by viewModel.pings.collectAsStateWithLifecycle()
    val routers by viewModel.routers.collectAsStateWithLifecycle()
    val workingIds by viewModel.workingIds.collectAsStateWithLifecycle()
    val pingingAll by viewModel.pingingAll.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var tierFilter by remember { mutableStateOf("all") } // all | free | paid
    var expandedProviderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingModel by remember { mutableStateOf<AIModel?>(null) }
    var deletingProvider by remember { mutableStateOf<Provider?>(null) }
    var routerModalOpen by remember { mutableStateOf(false) }

    val filteredProviders = remember(providers, models, query, tierFilter) {
        val needle = query.trim().lowercase()
        providers.filter { p ->
            val pModels = models.filter { it.providerId == p.id }
            val matchesTier = when (tierFilter) {
                "free" -> pModels.any { it.effectiveTier == Tier.FREE }
                "paid" -> pModels.any { it.effectiveTier == Tier.PAID }
                else -> true
            }
            val matchesSearch = needle.isEmpty() ||
                p.name.lowercase().contains(needle) ||
                p.baseUrl.lowercase().contains(needle) ||
                pModels.any { it.displayName.lowercase().contains(needle) || it.modelId.lowercase().contains(needle) }
            matchesTier && matchesSearch
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 84.dp, bottom = 36.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize().testTag("providers_screen")
    ) {
        // Header & Actions
        item {
            Column(modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Providers & Models",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.foreground
                        )
                        Text(
                            text = "${providers.size} providers · ${models.count { it.enabled }} active models",
                            fontSize = 12.5.sp,
                            color = colors.muted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (providers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = viewModel::pingAllProviders,
                                enabled = !pingingAll
                            ) {
                                if (pingingAll) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (pingingAll) "Pinging…" else "Ping all", fontSize = 12.5.sp)
                            }
                        }
                        Button(
                            onClick = { onOpenWizard(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                            modifier = Modifier.testTag("add_provider_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add", fontSize = 12.5.sp)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Search + Tier filter pills
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search providers and models…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    listOf("all" to "All", "free" to "Free", "paid" to "Paid").forEach { (key, label) ->
                        val active = tierFilter == key
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.primarySoft else colors.surface2)
                                .border(
                                    1.dp,
                                    if (active) colors.primary.copy(alpha = 0.5f) else colors.border,
                                    CircleShape
                                )
                                .clickable { tierFilter = key }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) colors.primary else colors.muted
                            )
                        }
                    }

                    if (providers.size >= 2) {
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surface2)
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { routerModalOpen = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Outlined.Route, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                Text("New Free Router", fontSize = 12.sp, color = colors.foregroundSoft)
                            }
                        }
                    }
                }
            }
        }

        // Empty State
        if (providers.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface1)
                        .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                        .padding(28.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                        ProviderBrandTile("OpenAI", "openai", "#10a37f", size = 40.dp)
                        ProviderBrandTile("Anthropic", "anthropic", "#d97757", size = 40.dp)
                        ProviderBrandTile("Gemini", "google", "#4285f4", size = 40.dp)
                        ProviderBrandTile("Groq", "groq", "#f55036", size = 40.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("No personal providers yet", style = MaterialTheme.typography.titleMedium, color = colors.foreground)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Connect your own API key and base URL to chat directly with any AI provider. Keys are encrypted on-device with Android Keystore.",
                        fontSize = 12.5.sp,
                        color = colors.muted
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { onOpenWizard(null) }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add your first provider")
                    }
                }
            }
        }

        // Provider Cards
        items(filteredProviders, key = { it.id }) { provider ->
            val pModels = models.filter { it.providerId == provider.id }
            val pPings = pings.filter { it.providerId == provider.id && it.modelId == null }
            val expanded = provider.id in expandedProviderIds

            ProviderCardItem(
                provider = provider,
                models = pModels,
                pings = pPings,
                expanded = expanded,
                working = provider.id in workingIds,
                workingIds = workingIds,
                tierFilter = tierFilter,
                onToggleExpand = {
                    expandedProviderIds = if (expanded) expandedProviderIds - provider.id else expandedProviderIds + provider.id
                },
                onToggleEnabled = { viewModel.toggleProviderEnabled(provider.id) },
                onToggleFavorite = { viewModel.toggleProviderFavorite(provider.id) },
                onPing = { viewModel.pingProvider(provider.id) },
                onRefreshModels = { viewModel.refreshProviderModels(provider.id) },
                onEdit = { onOpenWizard(provider.id) },
                onDuplicate = { viewModel.duplicateProvider(provider.id) },
                onCopyUrl = {
                    clipboard.setText(AnnotatedString(provider.baseUrl))
                    onShowMessage("Base URL copied")
                },
                onDelete = { deletingProvider = provider },
                onSelectKeyIndex = { idx -> viewModel.setActiveKeyIndex(provider.id, idx) },
                onAddManualModel = { modelId -> viewModel.addManualModel(provider.id, modelId) },
                onToggleModel = { m -> viewModel.toggleModelEnabled(m.id) },
                onTestModel = { m -> viewModel.testModel(provider.id, m) },
                onEditModel = { m -> editingModel = m },
                onDeleteModel = { m -> viewModel.deleteModel(m.id) }
            )
        }

        // Local Free Routers section
        if (routers.isNotEmpty()) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(top = 8.dp)
                ) {
                    Text(
                        text = "FREE FAILOVER ROUTERS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        color = colors.faint
                    )
                    routers.forEach { router ->
                        LocalRouterCard(
                            router = router,
                            onToggle = { viewModel.toggleRouterEnabled(router) },
                            onDelete = { viewModel.deleteRouter(router.id) }
                        )
                    }
                }
            }
        }
    }

    editingModel?.let { model ->
        EditModelDialog(
            model = model,
            onDismiss = { editingModel = null },
            onSave = { updated ->
                viewModel.updateModel(updated)
                editingModel = null
            }
        )
    }

    deletingProvider?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProvider = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("This removes the provider, its encrypted API keys, models, and latency history.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProvider(target.id)
                    deletingProvider = null
                }) { Text("Delete", color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { deletingProvider = null }) { Text("Cancel") }
            }
        )
    }

    if (routerModalOpen) {
        CreateRouterDialog(
            providers = providers,
            models = models,
            onDismiss = { routerModalOpen = false },
            onCreate = { name, ids ->
                viewModel.createRouter(name, ids)
                routerModalOpen = false
            }
        )
    }
}

@Composable
private fun ProviderCardItem(
    provider: Provider,
    models: List<AIModel>,
    pings: List<PingResult>,
    expanded: Boolean,
    working: Boolean,
    workingIds: Set<String>,
    tierFilter: String,
    onToggleExpand: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPing: () -> Unit,
    onRefreshModels: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onCopyUrl: () -> Unit,
    onDelete: () -> Unit,
    onSelectKeyIndex: (Int) -> Unit,
    onAddManualModel: (String) -> Unit,
    onToggleModel: (AIModel) -> Unit,
    onTestModel: (AIModel) -> Unit,
    onEditModel: (AIModel) -> Unit,
    onDeleteModel: (AIModel) -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var menuOpen by remember { mutableStateOf(false) }
    var manualModelText by remember { mutableStateOf("") }
    val latest = pings.firstOrNull()

    val displayedModels = remember(models, tierFilter) {
        when (tierFilter) {
            "free" -> models.filter { it.effectiveTier == Tier.FREE }
            "paid" -> models.filter { it.effectiveTier == Tier.PAID }
            else -> models
        }
    }

    Column(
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
            ProviderBrandTile(
                name = provider.name,
                iconKey = provider.icon,
                colorHex = provider.colorHex,
                size = 42.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = provider.apiFormat.wireName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.muted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surface2)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = provider.baseUrl,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.faint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (provider.favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favorite provider",
                    tint = if (provider.favorite) colors.warning else colors.faint
                )
            }

            Switch(
                checked = provider.enabled,
                onCheckedChange = { onToggleEnabled() }
            )
        }

        Spacer(Modifier.height(10.dp))

        // Status chips row: Key status, Latency + Sparkline, Actions
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Key Status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (provider.hasKey) colors.successSoft else colors.surface2)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = if (provider.hasKey) colors.success else colors.faint,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = when {
                        provider.keyCount > 1 -> "${provider.keyCount} keys (Key #${provider.activeKeyIndex + 1})"
                        provider.hasKey -> "Key stored"
                        else -> "No key"
                    },
                    fontSize = 11.sp,
                    color = if (provider.hasKey) colors.success else colors.faint
                )
            }

            // Latency pill
            latest?.let { p ->
                val tone = when {
                    !p.ok -> colors.destructive
                    p.latencyMs < 800 -> colors.success
                    p.latencyMs < 2500 -> colors.warning
                    else -> colors.destructive
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tone.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tone))
                    Text(
                        text = if (p.ok) "${p.latencyMs}ms" else (p.message ?: "Failed"),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        color = tone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp)
                    )
                }
            }

            if (pings.size >= 2) {
                LatencySparkline(pings = pings.take(15).reversed(), modifier = Modifier.width(52.dp).height(18.dp))
            }

            Spacer(Modifier.weight(1f))

            if (working) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                IconButton(onClick = onPing, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = "Ping provider", tint = colors.muted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRefreshModels, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh models", tint = colors.muted, modifier = Modifier.size(18.dp))
                }
            }

            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More options", tint = colors.muted, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Copy Base URL") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onCopyUrl() }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.destructive) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.destructive) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }

        // Key rotation selector if multiple keys stored
        if (provider.keyCount > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState())
            ) {
                Text("Active key:", fontSize = 11.sp, color = colors.faint)
                (0 until provider.keyCount).forEach { idx ->
                    val active = idx == provider.activeKeyIndex
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) colors.primarySoft else colors.surface2)
                            .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                            .clickable { onSelectKeyIndex(idx) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Key ${idx + 1}", fontSize = 11.sp, color = if (active) colors.primary else colors.muted)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = colors.border)

        // Expand models drawer trigger
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleExpand)
                .padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(
                text = "Models (${models.count { it.enabled }}/${models.size} enabled)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.foregroundSoft
            )
            Icon(Icons.Outlined.ExpandMore, contentDescription = "Expand models", tint = colors.muted)
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                // Add model manually
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = manualModelText,
                        onValueChange = { manualModelText = it },
                        placeholder = { Text("Add model ID manually (e.g. gpt-4o)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (manualModelText.isNotBlank()) {
                                onAddManualModel(manualModelText)
                                manualModelText = ""
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }

                if (displayedModels.isEmpty()) {
                    Text(
                        text = "No models in this filter.",
                        fontSize = 12.sp,
                        color = colors.faint,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    displayedModels.forEach { model ->
                        val isModelTesting = model.id in workingIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface2.copy(alpha = 0.7f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = model.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TierPill(tier = model.effectiveTier)
                                }
                                Text(
                                    text = model.modelId,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = colors.faint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isModelTesting) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                IconButton(onClick = { onTestModel(model) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Test model", tint = colors.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(onClick = { onEditModel(model) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit model", tint = colors.muted, modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { onDeleteModel(model) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete model", tint = colors.faint, modifier = Modifier.size(15.dp))
                            }
                            Switch(checked = model.enabled, onCheckedChange = { onToggleModel(model) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TierPill(tier: Tier) {
    val colors = LocalOpenHarnexColors.current
    val (bg, fg, label) = when (tier) {
        Tier.FREE -> Triple(colors.successSoft, colors.success, "Free")
        Tier.PAID -> Triple(colors.warningSoft, colors.warning, "Paid")
        Tier.UNKNOWN -> Triple(colors.surface3, colors.faint, "Auto")
    }
    Text(
        text = label,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
private fun LatencySparkline(pings: List<PingResult>, modifier: Modifier = Modifier) {
    val colors = LocalOpenHarnexColors.current
    Canvas(modifier = modifier) {
        if (pings.size < 2) return@Canvas
        val maxMs = pings.maxOf { it.latencyMs }.coerceAtLeast(100L).toFloat()
        val stepX = size.width / (pings.size - 1).coerceAtLeast(1)
        val path = Path()
        pings.forEachIndexed { idx, p ->
            val x = idx * stepX
            val norm = (p.latencyMs / maxMs).coerceIn(0f, 1f)
            val y = size.height - norm * (size.height - 4f) - 2f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(
                color = if (p.ok) colors.success else colors.destructive,
                radius = 2.2f,
                center = Offset(x, y)
            )
        }
        drawPath(path = path, color = colors.primary.copy(alpha = 0.7f), style = Stroke(width = 2.5f))
    }
}

@Composable
private fun LocalRouterCard(
    router: LocalRouter,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface1)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(Icons.Outlined.Route, contentDescription = null, tint = colors.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(router.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
            Text("${router.providerIds.size} providers · automatic free failover", fontSize = 11.5.sp, color = colors.muted)
        }
        Switch(checked = router.enabled, onCheckedChange = { onToggle() })
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete router", tint = colors.destructive)
        }
    }
}

@Composable
private fun EditModelDialog(
    model: AIModel,
    onDismiss: () -> Unit,
    onSave: (AIModel) -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var name by remember { mutableStateOf(model.displayName) }
    var contextText by remember { mutableStateOf(model.contextWindow?.toString().orEmpty()) }
    var tierOverride by remember { mutableStateOf(model.tierOverride) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface1,
        title = { Text("Edit model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contextText,
                    onValueChange = { contextText = it.filter { c -> c.isDigit() } },
                    label = { Text("Context window (tokens)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Tier override", fontSize = 12.sp, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to "Auto", Tier.FREE to "Free", Tier.PAID to "Paid").forEach { (tier, label) ->
                        val active = tierOverride == tier
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.primarySoft else colors.surface2)
                                .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                                .clickable { tierOverride = tier }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(label, fontSize = 12.sp, color = if (active) colors.primary else colors.muted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    model.copy(
                        displayName = name.trim().ifEmpty { model.displayName },
                        contextWindow = contextText.toIntOrNull(),
                        tierOverride = tierOverride
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateRouterDialog(
    providers: List<Provider>,
    models: List<AIModel>,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Free Failover Router") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Router name (e.g. Fast Free Pool)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                providers.forEach { p ->
                    val freeCount = models.count { it.providerId == p.id && it.enabled && it.effectiveTier == Tier.FREE }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (p.id in selectedIds) selectedIds - p.id else selectedIds + p.id
                            }
                    ) {
                        Checkbox(
                            checked = p.id in selectedIds,
                            onCheckedChange = {
                                selectedIds = if (p.id in selectedIds) selectedIds - p.id else selectedIds + p.id
                            }
                        )
                        Text("${p.name} ($freeCount free models)", fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, selectedIds.toList()) }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

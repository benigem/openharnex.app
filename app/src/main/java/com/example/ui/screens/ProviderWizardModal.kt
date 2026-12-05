package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.presets.ProviderPresets
import com.example.domain.model.ApiFormat
import com.example.domain.model.StreamMode
import com.example.domain.model.Tier
import com.example.ui.components.ProviderBrandTile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.viewmodel.ProvidersViewModel

@Composable
fun ProviderWizardModal(
    viewModel: ProvidersViewModel,
    editingProviderId: String?,
    presetId: String?,
    onDismiss: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val wizard by viewModel.wizard.collectAsStateWithLifecycle()

    LaunchedEffect(editingProviderId, presetId) {
        viewModel.initWizard(editingProviderId, presetId)
    }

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
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Wizard Top Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Column {
                        Text(
                            text = if (wizard.editingProviderId != null) "Edit Provider" else "Add Provider",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.foreground
                        )
                        Text(
                            text = "Step ${wizard.step} of 3 · Direct HTTPS connection",
                            fontSize = 12.sp,
                            color = colors.muted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close wizard", tint = colors.foreground)
                    }
                }
                HorizontalDivider(color = colors.border)

                // Body
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (wizard.step) {
                        1 -> WizardPresetStep(
                            onPickPreset = { id -> viewModel.selectPresetInWizard(id) }
                        )
                        2 -> WizardConnectionStep(viewModel = viewModel)
                        else -> WizardModelsStep(viewModel = viewModel)
                    }
                }

                // Footer
                HorizontalDivider(color = colors.border)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (wizard.step > 1 && !(wizard.editingProviderId != null && wizard.step == 2)) {
                        TextButton(onClick = {
                            viewModel.updateWizard { it.copy(step = it.step - 1) }
                        }) { Text("Back") }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (wizard.step) {
                            1 -> {
                                OutlinedButton(onClick = { viewModel.selectPresetInWizard(null) }) {
                                    Text("Custom provider")
                                }
                            }
                            2 -> {
                                TextButton(onClick = viewModel::skipProbeToModelsStep) {
                                    Text("Manual models")
                                }
                                Button(
                                    onClick = viewModel::probeAndAdvanceWizard,
                                    enabled = !wizard.probing && wizard.baseUrl.isNotBlank(),
                                    modifier = Modifier.testTag("wizard_test_connect_button")
                                ) {
                                    if (wizard.probing) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, color = colors.primaryForeground, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Detecting…")
                                    } else {
                                        Text("Connect & Fetch Models")
                                    }
                                }
                            }
                            else -> {
                                Button(
                                    onClick = { viewModel.saveWizard(onSaved = onDismiss) },
                                    enabled = !wizard.saving,
                                    modifier = Modifier.testTag("wizard_save_button")
                                ) {
                                    Text(if (wizard.saving) "Saving…" else "Save Provider")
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
private fun WizardPresetStep(onPickPreset: (String?) -> Unit) {
    val colors = LocalOpenHarnexColors.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        item {
            Text(
                text = "Pick a preset or start from scratch",
                style = MaterialTheme.typography.titleMedium,
                color = colors.foreground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Your API keys are stored encrypted on this device via Android Keystore and sent only to your chosen provider.",
                fontSize = 12.5.sp,
                color = colors.muted
            )
            Spacer(Modifier.height(8.dp))
        }

        items(ProviderPresets.ALL) { preset ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface1)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .clickable { onPickPreset(preset.id) }
                    .padding(14.dp)
                    .testTag("preset_${preset.id}")
            ) {
                ProviderBrandTile(preset.name, preset.icon, preset.colorHex, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(preset.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                    Text(
                        preset.baseUrl,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.faint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (preset.local) {
                    Text(
                        text = "Local",
                        fontSize = 10.5.sp,
                        color = colors.accentCyan,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentCyan.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.borderStrong, RoundedCornerShape(16.dp))
                    .clickable { onPickPreset(null) }
                    .padding(14.dp)
                    .testTag("preset_custom")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.primarySoft)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = colors.primary)
                }
                Column {
                    Text("Custom / Any Compatible API", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                    Text("Auto-detect OpenAI, Anthropic, Gemini or configure custom JSON template", fontSize = 12.sp, color = colors.muted)
                }
            }
        }
    }
}

@Composable
private fun WizardConnectionStep(viewModel: ProvidersViewModel) {
    val colors = LocalOpenHarnexColors.current
    val wizard by viewModel.wizard.collectAsStateWithLifecycle()
    var showAdvanced by remember { mutableStateOf(false) }
    var revealKeys by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = wizard.name,
            onValueChange = { v -> viewModel.updateWizard { it.copy(name = v) } },
            label = { Text("Display name") },
            placeholder = { Text("e.g. OpenAI Personal") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("wizard_name_input")
        )

        OutlinedTextField(
            value = wizard.baseUrl,
            onValueChange = { v -> viewModel.updateWizard { it.copy(baseUrl = v) } },
            label = { Text("Base URL (HTTPS)") },
            placeholder = { Text("https://api.openai.com/v1") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("wizard_url_input")
        )

        // Multi-API Key list
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("API Key(s)", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
            Row {
                IconButton(onClick = { revealKeys = !revealKeys }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (revealKeys) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Toggle key visibility",
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                TextButton(onClick = {
                    viewModel.updateWizard { it.copy(apiKeys = it.apiKeys + "") }
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Add key", fontSize = 12.sp)
                }
            }
        }

        wizard.apiKeys.forEachIndexed { idx, keyVal ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = keyVal,
                    onValueChange = { next ->
                        viewModel.updateWizard { state ->
                            val updated = state.apiKeys.toMutableList()
                            updated[idx] = next
                            state.copy(apiKeys = updated)
                        }
                    },
                    label = { Text(if (wizard.apiKeys.size > 1) "API Key #${idx + 1}" else "API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (revealKeys) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.weight(1f).testTag("wizard_key_input_$idx")
                )
                if (wizard.apiKeys.size > 1) {
                    IconButton(onClick = {
                        viewModel.updateWizard { state ->
                            state.copy(apiKeys = state.apiKeys.filterIndexed { i, _ -> i != idx })
                        }
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove key", tint = colors.destructive)
                    }
                }
            }
        }

        // Format selector pills
        Text("API Format", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            val options: List<Pair<ApiFormat?, String>> = listOf(
                null to "Auto-detect",
                ApiFormat.OPENAI to "OpenAI",
                ApiFormat.ANTHROPIC to "Anthropic",
                ApiFormat.GEMINI to "Gemini",
                ApiFormat.CUSTOM to "Custom"
            )
            options.forEach { (fmt, label) ->
                val active = wizard.formatSelection == fmt
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) colors.primarySoft else colors.surface2)
                        .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                        .clickable {
                            val defaultHeader = when (fmt) {
                                ApiFormat.ANTHROPIC -> "x-api-key" to ""
                                ApiFormat.GEMINI -> "x-goog-api-key" to ""
                                else -> "Authorization" to "Bearer "
                            }
                            viewModel.updateWizard {
                                it.copy(
                                    formatSelection = fmt,
                                    authHeader = defaultHeader.first,
                                    authPrefix = defaultHeader.second
                                )
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(label, fontSize = 12.sp, color = if (active) colors.primary else colors.muted)
                }
            }
        }

        // Custom Template Section when ApiFormat.CUSTOM
        if (wizard.formatSelection == ApiFormat.CUSTOM) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface1)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text("Custom JSON / Stream Template", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProviderPresets.CUSTOM_EXAMPLES.forEach { ex ->
                        OutlinedButton(onClick = {
                            viewModel.updateWizard { it.copy(customTemplate = ex.template) }
                        }) {
                            Text(ex.name, fontSize = 11.5.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = wizard.customTemplate.endpoint,
                    onValueChange = { v -> viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(endpoint = v)) } },
                    label = { Text("Chat endpoint path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wizard.customTemplate.modelsPath.orEmpty(),
                    onValueChange = { v -> viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(modelsPath = v)) } },
                    label = { Text("Models path (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wizard.customTemplate.deltaPath,
                    onValueChange = { v -> viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(deltaPath = v)) } },
                    label = { Text("Stream delta JSON path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wizard.customTemplate.textPath,
                    onValueChange = { v -> viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(textPath = v)) } },
                    label = { Text("Reply JSON path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wizard.customTemplate.bodyTemplate,
                    onValueChange = { v -> viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(bodyTemplate = v)) } },
                    label = { Text("JSON body template") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreamMode.entries.forEach { mode ->
                        val active = wizard.customTemplate.streamMode == mode
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.primarySoft else colors.surface2)
                                .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                                .clickable {
                                    viewModel.updateWizard { it.copy(customTemplate = it.customTemplate.copy(streamMode = mode)) }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(mode.name, fontSize = 11.5.sp, color = if (active) colors.primary else colors.muted)
                        }
                    }
                }
            }
        }

        TextButton(onClick = { showAdvanced = !showAdvanced }) {
            Text(if (showAdvanced) "Hide advanced auth & headers" else "Advanced auth & headers")
        }

        if (showAdvanced) {
            OutlinedTextField(
                value = wizard.authHeader,
                onValueChange = { v -> viewModel.updateWizard { it.copy(authHeader = v) } },
                label = { Text("Auth header name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wizard.authPrefix,
                onValueChange = { v -> viewModel.updateWizard { it.copy(authPrefix = v) } },
                label = { Text("Auth prefix (e.g. Bearer )") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wizard.extraHeadersText,
                onValueChange = { v -> viewModel.updateWizard { it.copy(extraHeadersText = v) } },
                label = { Text("Extra headers (Name: value per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wizard.timeoutSec.toString(),
                onValueChange = { v ->
                    val num = v.filter { it.isDigit() }.toIntOrNull() ?: 45
                    viewModel.updateWizard { it.copy(timeoutSec = num.coerceIn(5, 120)) }
                },
                label = { Text("Request timeout (seconds)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Probe results / errors
        if (wizard.probeSteps.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface1)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text("Endpoint probes", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                wizard.probeSteps.forEach { step ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (step.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = if (step.ok) colors.success else colors.faint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${step.label} — ${step.note ?: step.detail.orEmpty()}",
                            fontSize = 11.5.sp,
                            color = if (step.ok) colors.success else colors.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        wizard.probeError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.warningSoft)
                    .border(1.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(err, fontSize = 12.5.sp, color = colors.warning)
            }
        }
    }
}

@Composable
private fun WizardModelsStep(viewModel: ProvidersViewModel) {
    val colors = LocalOpenHarnexColors.current
    val wizard by viewModel.wizard.collectAsStateWithLifecycle()
    var filterQuery by remember { mutableStateOf("") }
    var tierTab by remember { mutableStateOf("all") }

    val filtered = remember(wizard.discoveredModels, filterQuery, tierTab) {
        val needle = filterQuery.trim().lowercase()
        wizard.discoveredModels.filter { m ->
            val matchesQuery = needle.isEmpty() || m.modelId.lowercase().contains(needle) || m.displayName.lowercase().contains(needle)
            val matchesTier = when (tierTab) {
                "free" -> m.tier == Tier.FREE
                "paid" -> m.tier == Tier.PAID
                else -> true
            }
            matchesQuery && matchesTier
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Text(
            text = "Select models (${wizard.selectedModelIds.size} selected)",
            style = MaterialTheme.typography.titleMedium,
            color = colors.foreground
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = wizard.manualModelInput,
                onValueChange = { v -> viewModel.updateWizard { it.copy(manualModelInput = v) } },
                placeholder = { Text("Add model ID manually…") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("wizard_manual_model_input")
            )
            Button(onClick = viewModel::addManualModelInWizard) { Text("Add") }
        }

        OutlinedTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = { Text("Filter discovered models…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("all" to "All", "free" to "Free", "paid" to "Paid").forEach { (k, label) ->
                val active = tierTab == k
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) colors.primarySoft else colors.surface2)
                        .border(1.dp, if (active) colors.primary else colors.border, CircleShape)
                        .clickable { tierTab = k }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(label, fontSize = 11.5.sp, color = if (active) colors.primary else colors.muted)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                viewModel.updateWizard { it.copy(selectedModelIds = filtered.map { m -> m.modelId }.toSet()) }
            }) { Text("Select all", fontSize = 12.sp) }
            TextButton(onClick = {
                viewModel.updateWizard { it.copy(selectedModelIds = emptySet()) }
            }) { Text("Clear", fontSize = 12.sp) }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface1)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = "No models listed yet. Add a model ID manually above.",
                        fontSize = 12.5.sp,
                        color = colors.faint,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                items(filtered, key = { it.modelId }) { m ->
                    val checked = m.modelId in wizard.selectedModelIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.updateWizard { state ->
                                    val next = if (checked) state.selectedModelIds - m.modelId else state.selectedModelIds + m.modelId
                                    state.copy(selectedModelIds = next)
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                viewModel.updateWizard { state ->
                                    val next = if (isChecked) state.selectedModelIds + m.modelId else state.selectedModelIds - m.modelId
                                    state.copy(selectedModelIds = next)
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.displayName, fontSize = 13.sp, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.modelId, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.5.sp, color = colors.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TierPill(tier = m.tier)
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.BranchInfo
import com.example.domain.model.AIModel
import com.example.domain.model.AppSettings
import com.example.domain.model.Chat
import com.example.domain.model.ChatParams
import com.example.domain.model.ErrorKind
import com.example.domain.model.Message
import com.example.domain.model.MessageRole
import com.example.domain.model.MessageStatus
import com.example.domain.model.Provider
import com.example.domain.model.ReasoningEffort
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.PromptComposer
import com.example.ui.components.ProviderBrandTile
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.StreamingUiState
import java.text.DateFormat
import java.util.Date

@Composable
fun ChatScreen(
    chatViewModel: ChatViewModel,
    settings: AppSettings,
    onChatCreated: (String) -> Unit,
    onOpenProviders: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    val thread by chatViewModel.activeThread.collectAsStateWithLifecycle()
    val activeChat by chatViewModel.activeChat.collectAsStateWithLifecycle()
    val providers by chatViewModel.providers.collectAsStateWithLifecycle()
    val models by chatViewModel.models.collectAsStateWithLifecycle()
    val streaming by chatViewModel.streamingState.collectAsStateWithLifecycle()
    val composerText by chatViewModel.composerText.collectAsStateWithLifecycle()
    val pendingAttachments by chatViewModel.pendingAttachments.collectAsStateWithLifecycle()

    val enabledProviders = remember(providers) { providers.filter { it.enabled } }
    val enabledModels = remember(models, enabledProviders) {
        val enabledIds = enabledProviders.map { it.id }.toSet()
        models.filter { it.enabled && it.providerId in enabledIds }
    }
    val (selectedProvider, selectedModel) = remember(providers, models, activeChat, settings) {
        chatViewModel.resolveSelectedTarget()
    }

    val listState = rememberLazyListState()
    LaunchedEffect(thread.size, streaming?.content?.length) {
        if (thread.isNotEmpty()) {
            listState.animateScrollToItem(thread.lastIndex)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (thread.isEmpty()) {
            // Lobby EmptyState matching OpenHarnex EmptyState.tsx
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 84.dp, bottom = 24.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("What are we ")
                        withStyle(
                            SpanStyle(
                                brush = Brush.linearGradient(listOf(colors.primary, colors.accentCyan)),
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("working on")
                        }
                        append("?")
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 31.sp,
                        lineHeight = 38.sp
                    ),
                    textAlign = TextAlign.Center,
                    color = colors.foreground
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Connect your own AI provider API keys directly from this device. No mandatory server or account required.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 460.dp)
                )

                Spacer(Modifier.height(22.dp))

                if (enabledProviders.isEmpty()) {
                    EmptyProviderCard(
                        onAddProvider = onOpenWizard,
                        onOpenCatalog = onOpenCatalog,
                        onOpenProviders = onOpenProviders
                    )
                } else if (enabledModels.isEmpty()) {
                    EmptyModelCard(onOpenProviders = onOpenProviders)
                } else {
                    // Quick Prompt Suggestions
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 18.dp)
                    ) {
                        val suggestions = listOf(
                            "Explain SSE" to "How does an SSE stream parser work in Kotlin? Show a concise example.",
                            "App Outline" to "Outline an offline-first architecture for a fast notes app.",
                            "Debug Coroutines" to "Why might a Kotlin Flow collect twice in Compose, and how do I fix it?",
                            "Encryption 101" to "Explain AES-GCM with Android Keystore using a simple everyday analogy."
                        )
                        suggestions.forEach { (chipLabel, prompt) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.surfaceGlass)
                                    .border(1.dp, colors.border, CircleShape)
                                    .clickable {
                                        chatViewModel.sendMessage(
                                            rawPrompt = prompt,
                                            onChatCreated = onChatCreated,
                                            onErrorNotice = onShowMessage
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.foregroundSoft
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    PromptComposer(
                        text = composerText,
                        onTextChange = chatViewModel::updateComposerText,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        reasoningEffort = chatViewModel.currentReasoningEffort(),
                        onReasoningChange = chatViewModel::setDraftReasoningEffort,
                        pendingAttachments = pendingAttachments,
                        onAttachUri = chatViewModel::attachUri,
                        onRemoveAttachment = chatViewModel::removePendingAttachment,
                        systemPresets = settings.systemPresets,
                        isStreaming = streaming != null,
                        onSend = {
                            chatViewModel.sendMessage(
                                rawPrompt = composerText,
                                onChatCreated = onChatCreated,
                                onErrorNotice = onShowMessage
                            )
                        },
                        onStop = chatViewModel::stopGeneration,
                        onOpenModelPicker = onOpenModelPicker
                    )
                }
            }
        } else {
            // Active Thread List + Floating Composer Overlay
            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = 84.dp,
                        bottom = 24.dp,
                        start = 14.dp,
                        end = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("message_list")
                ) {
                    items(thread, key = { it.id }) { msg ->
                        val isMsgStreaming = streaming?.messageId == msg.id
                        val branch = chatViewModel.branchInfoFor(msg)
                        val provider = providers.firstOrNull { it.id == msg.providerId }
                        val model = models.firstOrNull { it.id == msg.modelId || it.modelId == msg.modelId }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                                if (msg.role == MessageRole.USER) {
                                    UserMessageItem(
                                        message = msg,
                                        branch = branch,
                                        onSwitchBranch = { delta -> chatViewModel.switchBranch(msg, delta) },
                                        onEditAndResend = { newText -> chatViewModel.editAndResend(msg, newText) },
                                        onDelete = { chatViewModel.deleteMessage(msg) },
                                        onCopied = { onShowMessage("Copied to clipboard") }
                                    )
                                } else {
                                    AssistantMessageItem(
                                        message = msg,
                                        streaming = if (isMsgStreaming) streaming else null,
                                        provider = provider,
                                        model = model,
                                        showReasoning = settings.showReasoning,
                                        branch = branch,
                                        onSwitchBranch = { delta -> chatViewModel.switchBranch(msg, delta) },
                                        onRegenerate = { chatViewModel.regenerateMessage(msg) },
                                        onContinue = { chatViewModel.continueInterruptedMessage(msg) },
                                        onDelete = { chatViewModel.deleteMessage(msg) },
                                        onCopied = { onShowMessage("Copied to clipboard") }
                                    )
                                }
                            }
                        }
                    }
                }

                PromptComposer(
                    text = composerText,
                    onTextChange = chatViewModel::updateComposerText,
                    selectedProvider = selectedProvider,
                    selectedModel = selectedModel,
                    reasoningEffort = chatViewModel.currentReasoningEffort(),
                    onReasoningChange = chatViewModel::setDraftReasoningEffort,
                    pendingAttachments = pendingAttachments,
                    onAttachUri = chatViewModel::attachUri,
                    onRemoveAttachment = chatViewModel::removePendingAttachment,
                    systemPresets = settings.systemPresets,
                    isStreaming = streaming != null,
                    onSend = {
                        chatViewModel.sendMessage(
                            rawPrompt = composerText,
                            onChatCreated = onChatCreated,
                            onErrorNotice = onShowMessage
                        )
                    },
                    onStop = chatViewModel::stopGeneration,
                    onOpenModelPicker = onOpenModelPicker
                )
            }
        }
    }
}

@Composable
private fun EmptyProviderCard(
    onAddProvider: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenProviders: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
            .padding(24.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            ProviderBrandTile("OpenAI", "openai", "#10a37f", size = 38.dp)
            ProviderBrandTile("Anthropic", "anthropic", "#d97757", size = 38.dp)
            ProviderBrandTile("Gemini", "google", "#4285f4", size = 38.dp)
            ProviderBrandTile("OpenRouter", "openrouter", "#8b5cf6", size = 38.dp)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Add a provider to start chatting",
            style = MaterialTheme.typography.titleMedium,
            color = colors.foreground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Enter your API key for OpenAI, Anthropic, Gemini, OpenRouter, DeepSeek, or any custom endpoint.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAddProvider,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                modifier = Modifier.testTag("empty_add_provider_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add provider")
            }
            OutlinedButton(onClick = onOpenCatalog) {
                Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Catalog")
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onOpenProviders) {
            Text("Manage providers", color = colors.muted, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = colors.muted, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun EmptyModelCard(onOpenProviders: () -> Unit) {
    val colors = LocalOpenHarnexColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(20.dp))
            .padding(22.dp)
    ) {
        Text(
            text = "No active models enabled",
            style = MaterialTheme.typography.titleMedium,
            color = colors.foreground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Fetch or manually add a model inside Providers to start chatting.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = onOpenProviders) {
            Text("Open Providers")
        }
    }
}

@Composable
private fun UserMessageItem(
    message: Message,
    branch: BranchInfo,
    onSwitchBranch: (Int) -> Unit,
    onEditAndResend: (String) -> Unit,
    onDelete: () -> Unit,
    onCopied: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    var editing by remember { mutableStateOf(false) }
    var draft by remember(message.id, message.content) { mutableStateOf(message.content) }

    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (editing) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { editing = false }) { Text("Cancel") }
                    Button(onClick = {
                        editing = false
                        onEditAndResend(draft)
                    }) { Text("Save & Resend") }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                colors.primary.copy(alpha = 0.22f),
                                colors.accentCyan.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .border(1.dp, colors.primary.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge.copy(color = colors.foreground)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                BranchSwitcher(branch = branch, onSwitch = onSwitchBranch)
                SmallMessageAction(Icons.Outlined.ContentCopy, "Copy") {
                    clipboard.setText(AnnotatedString(message.content))
                    onCopied()
                }
                SmallMessageAction(Icons.Outlined.Edit, "Edit") {
                    draft = message.content
                    editing = true
                }
                SmallMessageAction(Icons.Outlined.DeleteOutline, "Delete", onClick = onDelete)
            }
        }
    }
}

@Composable
private fun AssistantMessageItem(
    message: Message,
    streaming: StreamingUiState?,
    provider: Provider?,
    model: AIModel?,
    showReasoning: Boolean,
    branch: BranchInfo,
    onSwitchBranch: (Int) -> Unit,
    onRegenerate: () -> Unit,
    onContinue: () -> Unit,
    onDelete: () -> Unit,
    onCopied: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    val isStreaming = streaming != null
    val displayContent = if (isStreaming) streaming.content else message.content
    val displayReasoning = if (isStreaming) streaming.reasoning else message.reasoning.orEmpty()
    var reasoningExpanded by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(isStreaming, displayReasoning.isNotEmpty()) {
        if (isStreaming && displayReasoning.isNotEmpty()) reasoningExpanded = true
    }

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (message.providerId == "router") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primarySoft)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Outlined.Route, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            }
        } else {
            ProviderBrandTile(
                name = provider?.name ?: "AI",
                iconKey = provider?.icon ?: model?.icon,
                colorHex = provider?.colorHex ?: "#8b7bff",
                size = 32.dp
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            // Header row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Text(
                    text = message.modelDisplayName ?: model?.displayName ?: provider?.name ?: "Assistant",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                model?.modelId?.let { id ->
                    Text(
                        text = id,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.faint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Streaming indicator
            if (isStreaming) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = colors.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (displayContent.isEmpty() && displayReasoning.isNotEmpty()) "Thinking…" else if (displayContent.isEmpty()) "Connecting…" else "Streaming…",
                        fontSize = 12.sp,
                        color = colors.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Collapsible Reasoning block
            if (showReasoning && displayReasoning.isNotBlank()) {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surface2)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable { reasoningExpanded = !reasoningExpanded }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Outlined.Psychology, contentDescription = null, tint = colors.muted, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (isStreaming) "Thinking" else "Reasoning",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.muted
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.faint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    AnimatedVisibility(visible = reasoningExpanded) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface2.copy(alpha = 0.65f))
                                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = displayReasoning,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = colors.muted
                            )
                        }
                    }
                }
            }

            if (displayContent.isNotBlank()) {
                MarkdownRenderer(content = displayContent)
            }

            // Error / Interrupted Card
            if (!isStreaming && (message.status == MessageStatus.ERROR || message.status == MessageStatus.INTERRUPTED)) {
                val isError = message.status == MessageStatus.ERROR
                Column(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isError) colors.warningSoft else colors.surface2)
                        .border(
                            1.dp,
                            if (isError) colors.warning.copy(alpha = 0.4f) else colors.border,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = if (isError) colors.warning else colors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isError) "Request failed (${message.errorKind?.name ?: "ERROR"})" else "Generation stopped",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isError) colors.warning else colors.foreground
                        )
                    }
                    if (!message.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = message.errorMessage,
                            fontSize = 12.sp,
                            color = colors.foregroundSoft
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRegenerate, modifier = Modifier.height(36.dp)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Retry", fontSize = 12.sp)
                        }
                        if (displayContent.isNotBlank()) {
                            Button(
                                onClick = onContinue,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primarySoft, contentColor = colors.primary),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Continue", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Footer Actions & Token Usage Chip
            if (!isStreaming) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    SmallMessageAction(Icons.Outlined.ContentCopy, "Copy") {
                        clipboard.setText(AnnotatedString(displayContent))
                        onCopied()
                    }
                    SmallMessageAction(Icons.Outlined.Refresh, "Regenerate", onClick = onRegenerate)
                    SmallMessageAction(Icons.Outlined.DeleteOutline, "Delete", onClick = onDelete)
                    BranchSwitcher(branch = branch, onSwitch = onSwitchBranch)

                    message.stats?.let { stats ->
                        val parts = buildList {
                            if (stats.tokensIn != null || stats.tokensOut != null) {
                                add("${stats.tokensIn ?: 0}→${stats.tokensOut ?: 0} tok")
                            }
                            stats.latencyMs?.let { add("${it}ms") }
                        }
                        if (parts.isNotEmpty()) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = parts.joinToString(" · "),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = colors.faint
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMessageAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(imageVector = icon, contentDescription = label, tint = colors.faint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BranchSwitcher(branch: BranchInfo, onSwitch: (Int) -> Unit) {
    if (branch.total < 2) return
    val colors = LocalOpenHarnexColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSwitch(-1) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous branch", tint = colors.faint, modifier = Modifier.size(16.dp))
        }
        Text(
            text = "${branch.index + 1}/${branch.total}",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = colors.muted
        )
        IconButton(onClick = { onSwitch(1) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next branch", tint = colors.faint, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun ChatParamsDialog(
    chat: Chat,
    thread: List<Message>,
    model: AIModel?,
    settings: AppSettings,
    onExportMarkdown: () -> String,
    onDismiss: () -> Unit,
    onUpdateParams: (ChatParams) -> Unit,
    onUpdateSystemPrompt: (String) -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    var temp by remember(chat.id) { mutableFloatStateOf(chat.params.temperature) }
    var topP by remember(chat.id) { mutableFloatStateOf(chat.params.topP) }
    var maxTokensText by remember(chat.id) { mutableStateOf(chat.params.maxTokens.toString()) }
    var systemDraft by remember(chat.id) { mutableStateOf(chat.systemPrompt) }

    val estTokens = remember(thread, systemDraft) {
        (thread.sumOf { it.content.length } + systemDraft.length) / 4
    }
    val ratio = model?.contextWindow?.let { cw -> (estTokens.toFloat() / cw.toFloat()).coerceIn(0f, 1f) } ?: 0.05f

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface1,
        title = { Text("Chat parameters", color = colors.foreground) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Estimated context", fontSize = 12.sp, color = colors.muted)
                    Text(
                        text = model?.contextWindow?.let { "$estTokens / $it tok" } ?: "$estTokens tok",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.faint
                    )
                }
                LinearProgressIndicator(
                    progress = { ratio.coerceAtLeast(0.02f) },
                    color = if (ratio > 0.85f) colors.destructive else colors.primary,
                    trackColor = colors.surface3,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                )

                HorizontalDivider(color = colors.border)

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
                    value = maxTokensText,
                    onValueChange = { maxTokensText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Max output tokens") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = systemDraft,
                    onValueChange = { systemDraft = it },
                    label = { Text("System prompt") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Presets", fontSize = 11.sp, color = colors.faint)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    settings.systemPresets.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surface2,
                            modifier = Modifier
                                .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                                .clickable { systemDraft = preset.prompt }
                        ) {
                            Text(
                                text = preset.name,
                                fontSize = 11.5.sp,
                                color = colors.foregroundSoft,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                OutlinedButton(
                    onClick = {
                        val md = onExportMarkdown()
                        clipboard.setText(AnnotatedString(md))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy chat as Markdown", fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val maxTok = maxTokensText.toIntOrNull()?.coerceIn(1, 200_000) ?: 4096
                onUpdateParams(chat.params.copy(temperature = temp, topP = topP, maxTokens = maxTok))
                onUpdateSystemPrompt(systemDraft)
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

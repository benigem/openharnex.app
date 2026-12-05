package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.presets.ProviderPresets
import com.example.domain.model.AIModel
import com.example.domain.model.Capability
import com.example.domain.model.ChatAttachment
import com.example.domain.model.Provider
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.SlashCommand
import com.example.domain.model.SystemPreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors

@Composable
fun PromptComposer(
    text: String,
    onTextChange: (String) -> Unit,
    selectedProvider: Provider?,
    selectedModel: AIModel?,
    reasoningEffort: ReasoningEffort?,
    onReasoningChange: (ReasoningEffort?) -> Unit,
    pendingAttachments: List<ChatAttachment>,
    onAttachUri: (android.net.Uri) -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    systemPresets: List<SystemPreset>,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenModelPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    var attachMenuOpen by remember { mutableStateOf(false) }
    var intelligenceMenuOpen by remember { mutableStateOf(false) }

    // Zero-permission Photo Picker & Document Picker (Google Play policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachUri(uri)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach(onAttachUri)
    }

    val slashCommands = remember(systemPresets) {
        val custom = systemPresets.map { p ->
            SlashCommand(
                name = p.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                descriptionEn = p.name,
                descriptionFa = p.name,
                template = p.prompt + "\n\n",
                custom = true
            )
        }
        custom + ProviderPresets.SLASH_BUILTINS
    }

    val slashQuery = remember(text) {
        if (text.startsWith("/") && !text.contains('\n') && !text.contains(' ')) {
            text.removePrefix("/").lowercase()
        } else null
    }
    val matchingCommands = remember(slashQuery, slashCommands) {
        if (slashQuery == null) emptyList()
        else slashCommands.filter {
            slashQuery.isEmpty() || it.name.contains(slashQuery, true) || it.descriptionEn.contains(slashQuery, true)
        }.take(6)
    }

    val supportsReasoning = selectedModel?.capabilities?.contains(Capability.REASONING) == true

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Slash Command Autocomplete Popup
        AnimatedVisibility(visible = matchingCommands.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface1,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .border(1.dp, colors.borderStrong, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    matchingCommands.forEach { cmd ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onTextChange(cmd.template) }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "/${cmd.name}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary
                            )
                            Text(
                                text = cmd.descriptionEn,
                                fontSize = 12.sp,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
        ) {
            // PixelMascot perched on the top-left rim of the composer!
            PixelMascot(
                width = 42.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 18.dp, y = (-22).dp)
            )

            // Frosted Glass Composer Surface
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(18.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black.copy(alpha = 0.35f))
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colors.surface1.copy(alpha = 0.94f),
                                colors.surface2.copy(alpha = 0.90f)
                            )
                        )
                    )
                    .border(1.dp, colors.borderStrong, RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                // Pending Attachments Strip
                if (pendingAttachments.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp)
                    ) {
                        pendingAttachments.forEachIndexed { index, att ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface3)
                                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                    .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (att.mimeType.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = att.name,
                                    fontSize = 11.5.sp,
                                    color = colors.foregroundSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 120.dp)
                                )
                                IconButton(
                                    onClick = { onRemoveAttachment(index) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove attachment",
                                        tint = colors.muted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Multi-line Text Input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp, max = 140.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Ask anything… or type / for commands",
                            color = colors.faint,
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = TextStyle(
                            color = colors.foreground,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily
                        ),
                        cursorBrush = SolidColor(colors.primary),
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_input")
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Bottom Toolbar: Attach + Model Picker + Intelligence Picker + Send/Stop
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Attach trigger
                    Box {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surface3.copy(alpha = 0.7f))
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { attachMenuOpen = true }
                                .testTag("attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = "Attach image or file",
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = attachMenuOpen,
                            onDismissRequest = { attachMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Attach Photo") },
                                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Attach Code / Text File") },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    filePicker.launch(arrayOf("text/*", "application/json", "application/*"))
                                }
                            )
                        }
                    }

                    // Model Picker Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(colors.surface3.copy(alpha = 0.75f))
                            .border(1.dp, colors.border, CircleShape)
                            .clickable(onClick = onOpenModelPicker)
                            .padding(horizontal = 10.dp)
                            .testTag("model_selector_pill")
                    ) {
                        if (selectedProvider != null) {
                            ProviderBrandTile(
                                name = selectedProvider.name,
                                iconKey = selectedProvider.icon,
                                colorHex = selectedProvider.colorHex,
                                size = 20.dp
                            )
                        }
                        Text(
                            text = selectedModel?.displayName ?: "Select model",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selectedModel != null) colors.foreground else colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Intelligence / Reasoning Effort Picker
                    if (supportsReasoning) {
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(CircleShape)
                                    .background(if (reasoningEffort != null) colors.primarySoft else colors.surface3.copy(alpha = 0.75f))
                                    .border(
                                        1.dp,
                                        if (reasoningEffort != null) colors.primary.copy(alpha = 0.45f) else colors.border,
                                        CircleShape
                                    )
                                    .clickable { intelligenceMenuOpen = true }
                                    .padding(horizontal = 10.dp)
                                    .testTag("intelligence_picker")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = "Reasoning effort",
                                    tint = if (reasoningEffort != null) colors.primary else colors.muted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = reasoningEffort?.name?.lowercase()?.replaceFirstChar { it.titlecase() } ?: "Off",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (reasoningEffort != null) colors.primary else colors.muted
                                )
                            }
                            DropdownMenu(
                                expanded = intelligenceMenuOpen,
                                onDismissRequest = { intelligenceMenuOpen = false }
                            ) {
                                listOf(null to "Off", ReasoningEffort.LOW to "Low", ReasoningEffort.MEDIUM to "Medium", ReasoningEffort.HIGH to "High")
                                    .forEach { (level, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                intelligenceMenuOpen = false
                                                onReasoningChange(level)
                                            }
                                        )
                                    }
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Send / Stop Button
                    if (isStreaming) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.destructiveSoft)
                                .border(1.dp, colors.destructive.copy(alpha = 0.5f), CircleShape)
                                .clickable(onClick = onStop)
                                .testTag("stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = "Stop generating",
                                tint = colors.destructive,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        val canSend = text.isNotBlank() || pendingAttachments.isNotEmpty()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) Brush.verticalGradient(listOf(colors.accentFrom, colors.accentTo))
                                    else Brush.verticalGradient(listOf(colors.surface3, colors.surface3))
                                )
                                .clickable(enabled = canSend, onClick = onSend)
                                .testTag("send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = if (canSend) Color.White else colors.faint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

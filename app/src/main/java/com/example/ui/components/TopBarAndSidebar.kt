package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Chat
import com.example.ui.theme.LocalOpenHarnexColors
import com.example.ui.viewmodel.AppDestination
import kotlin.math.abs

@Composable
fun LiquidTopBar(
    destination: AppDestination,
    hasActiveChat: Boolean,
    showCompactLabels: Boolean,
    onOpenSidebar: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChatSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Left: CornerMenu round glass trigger (48dp)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                .clip(CircleShape)
                .background(colors.surfaceGlass)
                .border(1.dp, colors.borderStrong, CircleShape)
                .clickable(onClick = onOpenSidebar)
                .testTag("corner_menu_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Menu,
                contentDescription = "Open navigation menu",
                tint = colors.foreground,
                modifier = Modifier.size(21.dp)
            )
        }

        // Center: Floating Liquid Glass Navigation Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.28f))
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.surface1.copy(alpha = 0.92f),
                            colors.surface2.copy(alpha = 0.88f)
                        )
                    )
                )
                .border(1.dp, colors.borderStrong, CircleShape)
                .padding(horizontal = 5.dp, vertical = 4.dp)
        ) {
            LiquidNavPillItem(
                icon = Icons.AutoMirrored.Outlined.Chat,
                label = "Chats",
                showLabel = showCompactLabels,
                selected = destination == AppDestination.CHAT,
                testTag = "nav_chats",
                onClick = { onNavigate(AppDestination.CHAT) }
            )
            LiquidNavPillItem(
                icon = Icons.Outlined.Dns,
                label = "Providers",
                showLabel = showCompactLabels,
                selected = destination == AppDestination.PROVIDERS,
                testTag = "nav_providers",
                onClick = { onNavigate(AppDestination.PROVIDERS) }
            )
            LiquidNavPillItem(
                icon = Icons.Outlined.Apps,
                label = "Catalog",
                showLabel = showCompactLabels,
                selected = destination == AppDestination.CATALOG,
                testTag = "nav_catalog",
                onClick = { onNavigate(AppDestination.CATALOG) }
            )
            LiquidNavPillItem(
                icon = Icons.Outlined.Search,
                label = "Search",
                showLabel = false,
                selected = false,
                testTag = "nav_search",
                onClick = onOpenSearch
            )
            LiquidNavPillItem(
                icon = Icons.Outlined.Settings,
                label = "Settings",
                showLabel = false,
                selected = false,
                testTag = "nav_settings",
                onClick = onOpenSettings
            )
        }

        // Right: Chat Parameters trigger (48dp) when inside an active chat, else balanced spacer
        if (destination == AppDestination.CHAT && hasActiveChat) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                    .clip(CircleShape)
                    .background(colors.surfaceGlass)
                    .border(1.dp, colors.borderStrong, CircleShape)
                    .clickable(onClick = onOpenChatSettings)
                    .testTag("chat_params_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Chat parameters",
                    tint = colors.foreground,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
private fun LiquidNavPillItem(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primarySoft else Color.Transparent,
        label = "navItemBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.muted,
        label = "navItemFg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (selected) Modifier.border(1.dp, colors.primary.copy(alpha = 0.35f), CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (showLabel) 12.dp else 11.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        if (showLabel) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg
            )
        }
    }
}

@Composable
fun CornerSidebarContent(
    chats: List<Chat>,
    activeChatId: String?,
    currentDestination: AppDestination,
    onNewChat: () -> Unit,
    onSelectChat: (String) -> Unit,
    onRenameChat: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    var renamingChat by remember { mutableStateOf<Chat?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val pinnedChats = remember(chats) { chats.filter { it.pinned } }
    val recentChats = remember(chats) { chats.filter { !it.pinned } }

    Surface(
        color = colors.surface1,
        modifier = modifier
            .widthIn(max = 316.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Brand row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                OpenHarnexBrandMark(size = 28.dp)
                Column {
                    Text(
                        text = "OpenHarnex",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.foreground
                    )
                    Text(
                        text = "Direct local BYOK client",
                        fontSize = 11.sp,
                        color = colors.faint
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Primary Sidebar Actions matching CornerMenu.tsx
            SidebarActionRow(
                icon = Icons.Outlined.Edit,
                label = "New chat",
                active = false,
                testTag = "sidebar_new_chat",
                onClick = onNewChat
            )
            SidebarActionRow(
                icon = Icons.Outlined.Search,
                label = "Search chats",
                active = false,
                testTag = "sidebar_search",
                onClick = onOpenSearch
            )
            SidebarActionRow(
                icon = Icons.Outlined.Dns,
                label = "Providers & Models",
                active = currentDestination == AppDestination.PROVIDERS,
                testTag = "sidebar_providers",
                onClick = onOpenProviders
            )
            SidebarActionRow(
                icon = Icons.Outlined.Apps,
                label = "Provider Catalog",
                active = currentDestination == AppDestination.CATALOG,
                testTag = "sidebar_catalog",
                onClick = onOpenCatalog
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = colors.border)
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (pinnedChats.isNotEmpty()) {
                    item {
                        SectionLabel("PINNED")
                    }
                    items(pinnedChats, key = { it.id }) { chat ->
                        SidebarChatRow(
                            chat = chat,
                            active = currentDestination == AppDestination.CHAT && chat.id == activeChatId,
                            onSelect = { onSelectChat(chat.id) },
                            onRename = {
                                renamingChat = chat
                                renameDraft = chat.title
                            },
                            onTogglePin = { onTogglePin(chat.id) },
                            onDelete = { onDeleteChat(chat.id) }
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }

                item {
                    SectionLabel("CHATS")
                }

                if (recentChats.isEmpty() && pinnedChats.isEmpty()) {
                    item {
                        Text(
                            text = "No chats yet. Start a conversation to save it locally.",
                            fontSize = 12.sp,
                            color = colors.faint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    items(recentChats, key = { it.id }) { chat ->
                        SidebarChatRow(
                            chat = chat,
                            active = currentDestination == AppDestination.CHAT && chat.id == activeChatId,
                            onSelect = { onSelectChat(chat.id) },
                            onRename = {
                                renamingChat = chat
                                renameDraft = chat.title
                            },
                            onTogglePin = { onTogglePin(chat.id) },
                            onDelete = { onDeleteChat(chat.id) }
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border)
            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .testTag("sidebar_settings")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text("Settings", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.foreground)
                        Text("Stored offline on device", fontSize = 10.5.sp, color = colors.faint)
                    }
                }
            }
        }
    }

    renamingChat?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingChat = null },
            title = { Text("Rename chat") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameChat(target.id, renameDraft)
                        renamingChat = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingChat = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalOpenHarnexColors.current
    Text(
        text = text,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.1.sp,
        color = colors.faint,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun SidebarActionRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) colors.primarySoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.primary else colors.muted,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) colors.primary else colors.foreground
        )
    }
}

@Composable
private fun SidebarChatRow(
    chat: Chat,
    active: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalOpenHarnexColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val dotColor = remember(chat.title, chat.pinned) {
        if (chat.pinned) Color(0xFFFBBF24)
        else {
            val hue = (abs(chat.title.hashCode()) % 360).toFloat()
            Color.hsl(hue, 0.72f, 0.64f)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) colors.surface2 else Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = chat.title.ifBlank { "New chat" },
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) colors.foreground else colors.foregroundSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "Chat actions",
                    tint = colors.faint,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (chat.pinned) "Unpin" else "Pin") },
                    leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = colors.destructive) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.destructive) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

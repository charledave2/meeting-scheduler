package com.example.meetingscheduler

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

internal val ColorScheme.navigationSurface
    get() = primary.copy(alpha = 0.12f).compositeOver(surfaceContainer)

/** Workspace navigation uses the same destinations and permission rules in both workspaces. */
@Composable
internal fun PreviewBottomNavigation(
    current: Screen,
    available: Set<Screen>,
    onNavigate: (Screen) -> Unit,
    onCenterClick: () -> Unit,
    profileName: String,
    profileRole: String,
    profileAvatar: @Composable (Dp) -> Unit,
    profileMenuOpen: Boolean,
    onProfileMenuToggle: () -> Unit,
    onProfileMenuDismiss: () -> Unit,
    onProfileSettings: () -> Unit,
    onProfileSignOut: (() -> Unit)?,
    onProfileWorkspace: (() -> Unit)? = null,
    toolsMenuOpen: Boolean = false
) {
    val density = LocalDensity.current
    if (WindowInsets.ime.getBottom(density) > 0) return

    val colors = MaterialTheme.colorScheme
    val tools = availableScheduleTools(available)
    val directTool = tools.singleOrNull()
    val items = buildList {
        if (Screen.HOME in available) add(WorkspaceNavItem.Home)
        if (Screen.DETAILS in available) add(WorkspaceNavItem.Workbook)
        if (tools.isNotEmpty()) add(WorkspaceNavItem.Tools)
        if (Screen.HISTORY in available) add(WorkspaceNavItem.History)
        add(WorkspaceNavItem.Profile)
    }
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colors.navigationSurface
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(6.dp)) {
                val itemWidth = 64.dp * density.fontScale.coerceAtLeast(1f)
                val columns = (maxWidth / itemWidth).toInt().coerceIn(1, items.size)
                Column(
                    Modifier.fillMaxWidth().selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            row.forEach { item ->
                                key(item) {
                                    val selected = when (item) {
                                        WorkspaceNavItem.Tools -> toolsMenuOpen || current in tools
                                        WorkspaceNavItem.Profile -> profileMenuOpen || current == Screen.ACCOUNTS
                                        else -> current == item.screen
                                    }
                                    FloatingNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = item.label,
                                        selected = selected,
                                        onClick = {
                                            when (item) {
                                                WorkspaceNavItem.Tools -> onCenterClick()
                                                WorkspaceNavItem.Profile -> onProfileMenuToggle()
                                                else -> onNavigate(requireNotNull(item.screen))
                                            }
                                        }
                                    ) {
                                        when (item) {
                                            WorkspaceNavItem.Tools -> {
                                                val icon = directTool?.let { AppIcons.destination(it, selected) }
                                                    ?: AppIcons.tools(selected)
                                                Icon(icon, contentDescription = directTool?.let { "Open ${it.title}" })
                                            }
                                            WorkspaceNavItem.Profile -> {
                                                Box {
                                                    profileAvatar(24.dp)
                                                    ProfileNavMenu(
                                                        expanded = profileMenuOpen,
                                                        name = profileName,
                                                        role = profileRole,
                                                        avatar = profileAvatar,
                                                        onDismiss = onProfileMenuDismiss,
                                                        onSettings = onProfileSettings,
                                                        onSignOut = onProfileSignOut,
                                                        onWorkspace = onProfileWorkspace
                                                    )
                                                }
                                            }
                                            else -> Icon(AppIcons.destination(requireNotNull(item.screen), selected), null)
                                        }
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

private enum class WorkspaceNavItem(val label: String, val screen: Screen? = null) {
    Home("Home", Screen.HOME),
    Workbook("Workbook", Screen.DETAILS),
    Tools("Tools"),
    History("History", Screen.HISTORY),
    Profile("Profile", Screen.ACCOUNTS)
}

@Composable
private fun FloatingNavItem(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "Navigation press")
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .selectable(selected, interactionSource = interaction, indication = ripple(), role = Role.Tab, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 64.dp).fillMaxWidth().height(32.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale },
            shape = CircleShape,
            color = if (selected) colors.primaryContainer else Color.Transparent,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileNavMenu(
    expanded: Boolean,
    name: String,
    role: String,
    avatar: @Composable (Dp) -> Unit,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onSignOut: (() -> Unit)?,
    onWorkspace: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val roleLabel = when (role.lowercase()) {
        "admin", "administrator" -> "ADMINISTRATOR"
        else -> role.uppercase().ifBlank { "ACCOUNT" }
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(276.dp).heightIn(max = 320.dp),
        containerColor = colors.navigationSurface
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            avatar(44.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(roleLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                    color = colors.primary, maxLines = 1)
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        DropdownMenuItem(
            text = { Text("Settings") },
            leadingIcon = { Icon(AppIcons.Settings, contentDescription = null) },
            onClick = onSettings
        )
        if (onWorkspace != null) DropdownMenuItem(
            text = { Text("Workspace") },
            leadingIcon = { Icon(AppIcons.SwitchWorkspace, contentDescription = null) },
            onClick = onWorkspace
        )
        if (onSignOut != null) DropdownMenuItem(
            text = { Text("Sign out", color = colors.error) },
            leadingIcon = { Icon(AppIcons.Logout, contentDescription = null, tint = colors.error) },
            onClick = onSignOut
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewToolsSheet(available: Set<Screen>, current: Screen, onDismiss: () -> Unit, onSelect: (Screen) -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.navigationSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Schedule tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            availableScheduleTools(available).forEach { screen ->
                val selected = current == screen
                Surface(
                    selected = selected, onClick = { onSelect(screen) }, shape = MaterialTheme.shapes.medium,
                    color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            AppIcons.destination(screen, selected),
                            contentDescription = null,
                            tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                        )
                        Text(screen.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        if (selected) Icon(AppIcons.Check, contentDescription = null,
                            tint = colors.onPrimaryContainer, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

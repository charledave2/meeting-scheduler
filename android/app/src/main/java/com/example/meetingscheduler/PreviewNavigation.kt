package com.example.meetingscheduler

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp

internal val ColorScheme.navigationSurface
    get() = surfaceContainerHigh

/** Workspace navigation uses the same destinations and permission rules in both workspaces. */
@Composable
internal fun PreviewBottomNavigation(
    current: Screen,
    available: Set<Screen>,
    onNavigate: (Screen) -> Unit,
    profileName: String,
    profileRole: String,
    profileAvatar: @Composable (Dp) -> Unit,
    profileMenuOpen: Boolean,
    onProfileMenuToggle: () -> Unit,
    onProfileMenuDismiss: () -> Unit,
    onProfileSettings: () -> Unit,
    onProfileSignOut: (() -> Unit)?,
    onProfileWorkspace: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    if (WindowInsets.ime.getBottom(density) > 0) return

    val colors = MaterialTheme.colorScheme
    val items = buildList {
        if (Screen.HOME in available) add(WorkspaceNavItem.Home)
        if (Screen.DETAILS in available) add(WorkspaceNavItem.Workbook)
        add(WorkspaceNavItem.Participants)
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
                                    val enabled = item != WorkspaceNavItem.Participants || Screen.PARTICIPANTS in available
                                    val selected = enabled && when (item) {
                                        WorkspaceNavItem.Profile -> profileMenuOpen || current == Screen.ACCOUNTS
                                        else -> current == item.screen
                                    }
                                    FloatingNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = item.label,
                                        selected = selected,
                                        enabled = enabled,
                                        onClick = {
                                            when (item) {
                                                WorkspaceNavItem.Profile -> onProfileMenuToggle()
                                                else -> onNavigate(requireNotNull(item.screen))
                                            }
                                        }
                                    ) {
                                        when (item) {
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
                                                        onWorkspace = onProfileWorkspace,
                                                        workflowShortcuts = standaloneWorkflowDestinations(available),
                                                        onNavigate = onNavigate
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
    Participants("Participants", Screen.PARTICIPANTS),
    History("History", Screen.HISTORY),
    Profile("Profile", Screen.ACCOUNTS)
}

@Composable
private fun FloatingNavItem(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val disabledColor = colors.onSurface.copy(alpha = 0.38f)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "Navigation press")
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .selectable(selected, enabled = enabled, interactionSource = interaction, indication = ripple(), role = Role.Tab, onClick = onClick)
            .heightIn(min = 64.dp).padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 64.dp).fillMaxWidth().height(34.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale },
            shape = CircleShape,
            color = if (selected) colors.secondaryContainer else Color.Transparent,
            contentColor = if (!enabled) disabledColor else if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 0.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (!enabled) disabledColor else if (selected) colors.primary else colors.onSurfaceVariant,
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
    onWorkspace: (() -> Unit)?,
    workflowShortcuts: List<Screen>,
    onNavigate: (Screen) -> Unit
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
        workflowShortcuts.forEach { screen ->
            DropdownMenuItem(
                text = { Text(screen.title) },
                leadingIcon = { Icon(AppIcons.destination(screen, false), contentDescription = null) },
                onClick = { onDismiss(); onNavigate(screen) }
            )
        }
        if (onSignOut != null) DropdownMenuItem(
            text = { Text("Sign out", color = colors.error) },
            leadingIcon = { Icon(AppIcons.Logout, contentDescription = null, tint = colors.error) },
            onClick = onSignOut
        )
    }
}

package com.example.meetingscheduler

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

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
    val colors = MaterialTheme.colorScheme
    val destinations = availableScheduleTools(available)
    val toolsRotation by animateFloatAsState(
        targetValue = if (toolsMenuOpen) 90f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Tools menu rotation"
    )
    Surface(color = colors.surfaceContainer) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            NavigationBar(
                modifier = Modifier.widthIn(max = 640.dp),
                containerColor = colors.surfaceContainer
            ) {
                if (Screen.HOME in available) SchedulerNavItem(Screen.HOME, current, onNavigate)
                if (Screen.DETAILS in available) SchedulerNavItem(Screen.DETAILS, current, onNavigate)
                if (destinations.isNotEmpty()) {
                    val directTool = destinations.singleOrNull()
                    NavigationBarItem(
                        selected = toolsMenuOpen || current in destinations,
                        onClick = onCenterClick,
                        icon = {
                            Icon(
                                SproutIcons.ScheduleTools,
                                contentDescription = directTool?.let { "Open ${it.title}" },
                                modifier = Modifier.graphicsLayer { rotationZ = toolsRotation }
                            )
                        },
                        label = { Text("Tools", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
                if (Screen.HISTORY in available) SchedulerNavItem(Screen.HISTORY, current, onNavigate)
                NavigationBarItem(
                    selected = current == Screen.ACCOUNTS || profileMenuOpen,
                    onClick = onProfileMenuToggle,
                    icon = {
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
                    },
                    label = { Text("Profile", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.SchedulerNavItem(screen: Screen, current: Screen, onNavigate: (Screen) -> Unit) {
    val (label, icon) = when (screen) {
        Screen.HOME -> "Home" to SproutIcons.Home
        Screen.DETAILS -> "Workbook" to SproutIcons.CalendarMonth
        Screen.HISTORY -> "History" to SproutIcons.History
        else -> screen.title to SproutIcons.Person
    }
    NavigationBarItem(
        selected = current == screen,
        onClick = { onNavigate(screen) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    )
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
        modifier = Modifier.width(276.dp).heightIn(max = 320.dp)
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
            leadingIcon = { Icon(SproutIcons.Settings, contentDescription = null, tint = colors.primary) },
            onClick = onSettings
        )
        if (onWorkspace != null) DropdownMenuItem(
            text = { Text("Workspace") },
            leadingIcon = { Icon(SproutIcons.ScheduleTools, contentDescription = null, tint = colors.primary) },
            onClick = onWorkspace
        )
        if (onSignOut != null) DropdownMenuItem(
            text = { Text("Sign out", color = colors.error) },
            leadingIcon = { Icon(SproutIcons.Logout, contentDescription = null, tint = colors.error) },
            onClick = onSignOut
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewToolsSheet(available: Set<Screen>, current: Screen, onDismiss: () -> Unit, onSelect: (Screen) -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Schedule tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            availableScheduleTools(available).forEach { screen ->
                val icon = when (screen) {
                    Screen.ASSIGNMENTS -> SproutIcons.Assignment
                    Screen.PREVIEW -> SproutIcons.Preview
                    else -> SproutIcons.Groups
                }
                val selected = current == screen
                Surface(
                    selected = selected, onClick = { onSelect(screen) }, shape = RoundedCornerShape(18.dp),
                    color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(25.dp))
                        Text(screen.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        if (selected) Icon(SproutIcons.Check, contentDescription = null,
                            tint = colors.onPrimaryContainer, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

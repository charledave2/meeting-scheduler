package com.example.meetingscheduler

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/** Floating navigation preview; the center slot stays centered as role permissions change. */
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
    val toolsInteraction = remember { MutableInteractionSource() }
    val toolsPressed by toolsInteraction.collectIsPressedAsState()
    val toolsScale by animateFloatAsState(
        targetValue = if (toolsPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Tools press scale"
    )
    val toolsRotation by animateFloatAsState(
        targetValue = if (toolsMenuOpen) 90f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Tools menu rotation"
    )
    val labelGrowth = ((LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 32f).dp
    val bodyHeight = 84.dp + labelGrowth
    val tools = available.any { it in setOf(Screen.ASSIGNMENTS, Screen.PREVIEW, Screen.PARTICIPANTS) }
    val centerSelected = tools && current in setOf(Screen.ASSIGNMENTS, Screen.PREVIEW, Screen.PARTICIPANTS)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(bodyHeight + 24.dp)) {
            if (tools) {
                val centerSlotWidth = maxWidth / 5
                val toolsSize = minOf(64.dp, centerSlotWidth)
                Surface(
                    modifier = Modifier.fillMaxWidth().height(bodyHeight).align(Alignment.BottomCenter),
                    shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.65f)),
                    shadowElevation = 3.dp
                ) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f)) {
                            listOf(Screen.HOME, Screen.DETAILS).filter { it in available }.forEach { screen ->
                                PreviewNavItem(screen, current == screen, Modifier.weight(1f)) { onNavigate(screen) }
                            }
                        }
                        Spacer(Modifier.width(centerSlotWidth))
                        Row(Modifier.weight(1f)) {
                            if (Screen.HISTORY in available) {
                                PreviewNavItem(Screen.HISTORY, current == Screen.HISTORY, Modifier.weight(1f)) {
                                    onNavigate(Screen.HISTORY)
                                }
                            }
                            ProfileNavItem(
                                selected = current == Screen.ACCOUNTS,
                                name = profileName,
                                role = profileRole,
                                avatar = profileAvatar,
                                expanded = profileMenuOpen,
                                modifier = Modifier.weight(1f),
                                onClick = onProfileMenuToggle,
                                onDismiss = onProfileMenuDismiss,
                                onSettings = onProfileSettings,
                                onSignOut = onProfileSignOut,
                                onWorkspace = onProfileWorkspace
                            )
                        }
                    }
                }
                Column(
                    Modifier.align(Alignment.TopCenter).width(centerSlotWidth)
                        .clickable(
                            interactionSource = toolsInteraction, indication = null,
                            role = Role.Button, onClickLabel = "Open schedule tools", onClick = onCenterClick
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(toolsSize).graphicsLayer {
                            scaleX = toolsScale
                            scaleY = toolsScale
                        },
                        shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary,
                        shadowElevation = 6.dp, border = BorderStroke(4.dp, colors.primaryContainer)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(SproutIcons.ScheduleTools, contentDescription = null, modifier = Modifier.size(30.dp).graphicsLayer { rotationZ = toolsRotation })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Tools", style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold, color = if (centerSelected) colors.primary else colors.onSurfaceVariant)
                    if (centerSelected) Box(Modifier.padding(top = 4.dp).size(4.dp).background(colors.primary, CircleShape))
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(bodyHeight).align(Alignment.BottomCenter),
                    shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.65f)),
                    shadowElevation = 3.dp
                ) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        listOf(Screen.HOME, Screen.DETAILS, Screen.HISTORY).filter { it in available }.forEach { screen ->
                            PreviewNavItem(screen, current == screen, Modifier.weight(1f)) { onNavigate(screen) }
                        }
                        ProfileNavItem(
                            selected = current == Screen.ACCOUNTS,
                            name = profileName,
                            role = profileRole,
                            avatar = profileAvatar,
                            expanded = profileMenuOpen,
                            modifier = Modifier.weight(1f),
                            onClick = onProfileMenuToggle,
                            onDismiss = onProfileMenuDismiss,
                            onSettings = onProfileSettings,
                            onSignOut = onProfileSignOut,
                                onWorkspace = onProfileWorkspace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileNavItem(
    selected: Boolean,
    name: String,
    role: String,
    avatar: @Composable (Dp) -> Unit,
    expanded: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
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
    Box(modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxSize().clip(MaterialTheme.shapes.large)
                .selectable(selected = selected || expanded, role = Role.Tab, onClick = onClick)
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(32.dp).background(
                    if (selected || expanded) colors.primaryContainer else colors.surfaceContainerHigh,
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) { avatar(26.dp) }
            Spacer(Modifier.height(4.dp))
            Text(
                "Profile", style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center,
                fontWeight = if (selected || expanded) FontWeight.Bold else FontWeight.Medium,
                color = if (selected || expanded) colors.primary else colors.onSurfaceVariant
            )
            if (selected || expanded) Box(Modifier.padding(top = 4.dp).size(4.dp).background(colors.primary, CircleShape))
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
}

@Composable
private fun PreviewNavItem(screen: Screen, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = when (screen) {
        Screen.HOME -> "Home"
        Screen.DETAILS -> "Workbook"
        Screen.HISTORY -> "History"
        Screen.ACCOUNTS -> "Profile"
        else -> screen.title
    }
    val icon = when (screen) {
        Screen.HOME -> SproutIcons.Home
        Screen.DETAILS -> SproutIcons.CalendarMonth
        Screen.HISTORY -> SproutIcons.History
        Screen.ACCOUNTS -> SproutIcons.Person
        else -> SproutIcons.Person
    }
    Column(
        modifier.fillMaxHeight().clip(MaterialTheme.shapes.large)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
             .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(32.dp).background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
            CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (selected) colors.primary else colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurfaceVariant)
        if (selected) Box(Modifier.padding(top = 4.dp).size(4.dp).background(colors.primary, CircleShape))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreviewToolsSheet(available: Set<Screen>, current: Screen, onDismiss: () -> Unit, onSelect: (Screen) -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Schedule tools", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            listOf(
                Triple(Screen.ASSIGNMENTS, SproutIcons.Assignment, "Choose who will handle each part"),
                Triple(Screen.PREVIEW, SproutIcons.Preview, "Review and share the meeting schedule"),
                Triple(Screen.PARTICIPANTS, SproutIcons.Groups, "View your congregation participants")
            ).filter { it.first in available }.forEach { (screen, icon, description) ->
                val selected = current == screen
                Surface(
                    selected = selected, onClick = { onSelect(screen) }, shape = RoundedCornerShape(18.dp),
                    color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(25.dp))
                        Column(Modifier.weight(1f)) {
                            Text(screen.title, fontWeight = FontWeight.SemiBold)
                            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (selected) Icon(SproutIcons.Check, contentDescription = null,
                            tint = colors.onPrimaryContainer, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

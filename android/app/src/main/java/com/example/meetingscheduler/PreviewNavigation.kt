package com.example.meetingscheduler

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val ColorScheme.navigationSurface
    get() = surfaceContainerHigh

/** Workspace navigation uses the same destinations and permission rules in both workspaces. */
@Composable
internal fun PreviewBottomNavigation(
    current: Screen,
    available: Set<Screen>,
    onNavigate: (Screen) -> Unit,
    moreOpen: Boolean,
    onOpenMore: () -> Unit
) {
    val density = LocalDensity.current
    if (WindowInsets.ime.getBottom(density) > 0) return

    val colors = MaterialTheme.colorScheme
    val items = buildList {
        if (Screen.HOME in available) add(WorkspaceNavItem.Home)
        if (Screen.DETAILS in available) add(WorkspaceNavItem.Workbook)
        add(WorkspaceNavItem.Participants)
        if (Screen.HISTORY in available) add(WorkspaceNavItem.History)
        add(WorkspaceNavItem.More)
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
                                        WorkspaceNavItem.More -> moreOpen || current == Screen.ACCOUNTS || current in standaloneWorkflowDestinations(available)
                                        else -> !moreOpen && current == item.screen
                                    }
                                    FloatingNavItem(
                                        modifier = Modifier.weight(1f),
                                        label = item.label,
                                        selected = selected,
                                        enabled = enabled,
                                        onClick = {
                                            when (item) {
                                                WorkspaceNavItem.More -> onOpenMore()
                                                else -> onNavigate(requireNotNull(item.screen))
                                            }
                                        }
                                    ) {
                                        when (item) {
                                            WorkspaceNavItem.More ->
                                                Icon(AppIcons.MoreVert, contentDescription = null, modifier = Modifier.rotate(90f))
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
    More("More")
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
internal fun WorkspaceMoreSheet(
    available: Set<Screen>,
    onDismiss: () -> Unit,
    onSelect: (Screen) -> Unit,
    profileAvatar: (@Composable (Dp) -> Unit)? = null,
    onProfile: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    WorkspaceSheetDialog("More", onDismiss) {
        if (Screen.ACCOUNTS in available) {
            MoreDestination("Settings & Accounts", { Icon(AppIcons.Settings, contentDescription = null) }) {
                onSelect(Screen.ACCOUNTS)
            }
        }
        standaloneWorkflowDestinations(available).forEach { screen ->
            MoreDestination(screen.title, { Icon(AppIcons.destination(screen, false), contentDescription = null) }) {
                onSelect(screen)
            }
        }
        if (profileAvatar != null && onProfile != null) {
            HorizontalDivider(color = colors.outlineVariant)
            MoreDestination("Profile", { profileAvatar(40.dp) }, onProfile)
        }
    }
}

@Composable
internal fun WorkspaceSheetDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.matchParentSize().clearAndSetSemantics {}
                    .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            )
            BoxWithConstraints(
                Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = maxHeight * 0.9f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.navigationSurface
                ) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = onDismiss) {
                                Icon(AppIcons.Close, contentDescription = "Close $title")
                            }
                        }
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreDestination(title: String, leading: @Composable () -> Unit, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = leading,
        trailingContent = { Icon(AppIcons.ChevronRight, contentDescription = null) },
        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

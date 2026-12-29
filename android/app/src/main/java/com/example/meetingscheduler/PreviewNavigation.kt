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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                val labelWidthPx = constraints.maxWidth / items.size - 2 * with(density) { 2.dp.roundToPx() }
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    items.forEach { item ->
                        key(item) {
                            val enabled = item != WorkspaceNavItem.Participants || Screen.PARTICIPANTS in available
                            val selected = enabled && when (item) {
                                WorkspaceNavItem.More -> moreOpen || current == Screen.ACCOUNTS || current in standaloneWorkflowDestinations(available)
                                else -> !moreOpen && current == item.screen
                            }
                            FloatingNavItem(
                                modifier = Modifier.weight(1f),
                                item = item,
                                labelWidthPx = labelWidthPx,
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
                }
            }
        }
    }
}

@Composable
internal fun isExpandedScreen(): Boolean =
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840

@Composable
internal fun PreviewNavigationRail(
    current: Screen,
    available: Set<Screen>,
    onNavigate: (Screen) -> Unit,
    moreOpen: Boolean,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val items = buildList {
        if (Screen.HOME in available) add(WorkspaceNavItem.Home)
        if (Screen.DETAILS in available) add(WorkspaceNavItem.Workbook)
        add(WorkspaceNavItem.Participants)
        if (Screen.HISTORY in available) add(WorkspaceNavItem.History)
        add(WorkspaceNavItem.More)
    }
    Surface(
        modifier = modifier.fillMaxHeight().safeDrawingPadding().padding(start = 10.dp, top = 12.dp, bottom = 12.dp),
        shape = RoundedCornerShape(24.dp),
        color = colors.navigationSurface
    ) {
        NavigationRail(
            containerColor = Color.Transparent,
            windowInsets = WindowInsets(0),
            modifier = Modifier.padding(vertical = 8.dp),
            header = {
                Box(Modifier.padding(bottom = 12.dp)) {
                    MeetingSchedulerHeaderIcon()
                }
            }
        ) {
            Spacer(Modifier.weight(1f))
            items.forEach { item ->
                val enabled = item != WorkspaceNavItem.Participants || Screen.PARTICIPANTS in available
                val selected = enabled && when (item) {
                    WorkspaceNavItem.More -> moreOpen || current == Screen.ACCOUNTS || current in standaloneWorkflowDestinations(available)
                    else -> !moreOpen && current == item.screen
                }
                NavigationRailItem(
                    selected = selected,
                    enabled = enabled,
                    onClick = {
                        when (item) {
                            WorkspaceNavItem.More -> onOpenMore()
                            else -> onNavigate(requireNotNull(item.screen))
                        }
                    },
                    icon = {
                        when (item) {
                            WorkspaceNavItem.More -> Icon(AppIcons.MoreVert, contentDescription = null, modifier = Modifier.rotate(90f))
                            else -> Icon(AppIcons.destination(requireNotNull(item.screen), selected), contentDescription = null)
                        }
                    },
                    label = {
                        Text(
                            item.compactLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = colors.onSecondaryContainer,
                        selectedTextColor = colors.primary,
                        indicatorColor = colors.secondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant
                    )
                )
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

private enum class WorkspaceNavItem(val label: String, val screen: Screen? = null, val compactLabel: String = label) {
    Home("Home", Screen.HOME),
    Workbook("Workbook", Screen.DETAILS, compactLabel = "Week"),
    Participants("Participants", Screen.PARTICIPANTS, compactLabel = "People"),
    History("History", Screen.HISTORY, compactLabel = "Saved"),
    More("More")
}

@Composable
private fun FloatingNavItem(
    modifier: Modifier,
    item: WorkspaceNavItem,
    labelWidthPx: Int,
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
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
    // Measure the bold label so tapping a tab never changes its visible name.
    val useCompactLabel = item.label != item.compactLabel && textMeasurer.measure(
        text = item.label,
        style = labelStyle.copy(fontWeight = FontWeight.SemiBold),
        softWrap = false,
        maxLines = 1
    ).size.width > labelWidthPx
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
            text = if (useCompactLabel) item.compactLabel else item.label,
            modifier = if (useCompactLabel) Modifier.clearAndSetSemantics {
                contentDescription = item.label
            } else Modifier,
            style = labelStyle,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (!enabled) disabledColor else if (selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun WorkspaceMoreSheet(
    available: Set<Screen>,
    onDismiss: () -> Unit,
    onSelect: (Screen) -> Unit,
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
        if (onProfile != null) {
            HorizontalDivider(color = colors.outlineVariant)
            MoreDestination("Profile", { Icon(AppIcons.Person, contentDescription = null) }, onProfile)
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
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = maxHeight * 0.9f),
                    shape = RoundedCornerShape(28.dp),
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

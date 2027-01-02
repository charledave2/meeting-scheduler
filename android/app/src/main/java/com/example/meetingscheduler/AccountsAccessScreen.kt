package com.example.meetingscheduler

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Locale

internal fun normalizeAccountRole(role: String): String = when (role.trim().lowercase(Locale.ROOT)) {
    "admin", "administrator" -> "admin"
    "scheduler" -> "scheduler"
    else -> "viewer"
}

internal fun accountRolePriority(role: String): Int = when (normalizeAccountRole(role)) {
    "admin" -> 0
    "scheduler" -> 1
    else -> 2
}

internal fun accountRoleDisplayLabel(role: String): String = when (normalizeAccountRole(role)) {
    "admin" -> "Administrator"
    "scheduler" -> "Scheduler"
    else -> "Viewer"
}

internal fun defaultApprovalRole(): String = "viewer"

internal fun countActiveAdmins(accounts: List<RemoteAccount>): Int =
    accounts.count { it.status.equals("active", ignoreCase = true) && normalizeAccountRole(it.role) == "admin" }

internal fun isLastActiveAdmin(account: RemoteAccount, accounts: List<RemoteAccount>): Boolean =
    account.status.equals("active", ignoreCase = true) &&
        normalizeAccountRole(account.role) == "admin" &&
        countActiveAdmins(accounts) <= 1

internal fun sortAccountsForDisplay(accounts: List<RemoteAccount>, currentUsername: String): List<RemoteAccount> =
    accounts.sortedWith(
        compareBy<RemoteAccount> { if (it.status.equals("requested", true)) 0 else 1 }
            .thenBy { accountRolePriority(it.role) }
            .thenBy { if (it.username.equals(currentUsername, true)) 0 else 1 }
            .thenBy { it.displayName.ifBlank { it.username }.lowercase(Locale.ROOT) }
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DedicatedAccountsAccessScreen(
    modifier: Modifier,
    accounts: List<RemoteAccount>,
    linkParticipants: List<AccountLinkParticipant>,
    loading: Boolean,
    error: String?,
    currentUsername: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onUploadPhoto: (RemoteAccount) -> Unit,
    onLinkParticipant: (RemoteAccount, Int?) -> Unit,
    onAction: suspend (RemoteAccount, String, String, String) -> Unit,
    onUpdateToolAccess: (RemoteAccount, Map<String, String>) -> Unit,
    avatarContent: @Composable (RemoteAccount, androidx.compose.ui.unit.Dp) -> Unit,
    toolAccessContent: @Composable (RemoteAccount, Boolean, (Map<String, String>) -> Unit) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val actionScope = rememberCoroutineScope()
    var accountQuery by rememberSaveable { mutableStateOf("") }
    var accountStatus by rememberSaveable { mutableStateOf("all") }
    var selectedAccount by remember { mutableStateOf<RemoteAccount?>(null) }

    var dialogTarget by remember { mutableStateOf<RemoteAccount?>(null) }
    var dialogAction by remember { mutableStateOf("") }
    var dialogRole by remember { mutableStateOf(defaultApprovalRole()) }
    var temporaryPassword by remember { mutableStateOf("") }
    var actionBusy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    val totalCount = accounts.size
    val requestCount = accounts.count { it.status.equals("requested", true) }
    val activeCount = accounts.count { it.status.equals("active", true) }
    val disabledCount = accounts.count { it.status.equals("disabled", true) }

    val filtered = remember(accounts, accountQuery, accountStatus, currentUsername) {
        val q = accountQuery.trim()
        sortAccountsForDisplay(
            accounts.filter { account ->
                (accountStatus == "all" || account.status.equals(accountStatus, true)) &&
                    (q.isEmpty() ||
                        account.displayName.contains(q, ignoreCase = true) ||
                        "@${account.username}".contains(q, ignoreCase = true))
            },
            currentUsername = currentUsername
        )
    }

    fun openActionDialog(account: RemoteAccount, action: String, presetRole: String = "") {
        selectedAccount = null
        dialogTarget = account
        dialogAction = action
        actionError = null
        temporaryPassword = ""
        dialogRole = when {
            action == "approve" -> defaultApprovalRole()
            presetRole.isNotBlank() -> normalizeAccountRole(presetRole)
            else -> normalizeAccountRole(account.role)
        }
    }

    val grouped = remember(filtered) {
        val pending = filtered.filter { it.status.equals("requested", true) }
        val nonPending = filtered.filterNot { it.status.equals("requested", true) }
        buildList<Pair<String, List<RemoteAccount>>> {
            if (pending.isNotEmpty()) add("Pending Requests" to pending)
            listOf("admin" to "Administrators", "scheduler" to "Schedulers", "viewer" to "Viewers").forEach { (roleKey, label) ->
                val group = nonPending.filter { normalizeAccountRole(it.role) == roleKey }
                if (group.isNotEmpty()) add(label to group)
            }
        }
    }

    PageFrame(modifier) { page ->
        Column(page.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top bar with back navigation
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(AppIcons.ArrowBack, contentDescription = "Back to Settings")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Accounts & Access",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        if (requestCount > 0) "$requestCount pending request(s) · $totalCount total"
                        else "$totalCount account(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                if (requestCount > 0) {
                    Surface(shape = CircleShape, color = colors.errorContainer) {
                        Text(
                            "$requestCount Pending",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onErrorContainer
                        )
                    }
                }
            }

            // Sticky search bar + live-count filter chips
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceContainerLow,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactOutlinedField(
                        value = accountQuery,
                        onValueChange = { accountQuery = it },
                        label = "Search accounts",
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = if (accountQuery.isNotEmpty()) ({
                            IconButton(onClick = { accountQuery = "" }, modifier = Modifier.size(40.dp)) {
                                Icon(AppIcons.Close, contentDescription = "Clear account search", modifier = Modifier.size(20.dp))
                            }
                        }) else null
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val chips = listOf(
                            Triple("all", "All ($totalCount)", false),
                            Triple("requested", "Requests ($requestCount)", requestCount > 0),
                            Triple("active", "Active ($activeCount)", false),
                            Triple("disabled", "Disabled ($disabledCount)", false)
                        )
                        chips.forEach { (status, label, accentDot) ->
                            FilterChip(
                                selected = accountStatus == status,
                                onClick = { accountStatus = status },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        if (accentDot) {
                                            Box(Modifier.size(7.dp).clip(CircleShape).background(colors.error))
                                        }
                                        Text(label, maxLines = 1)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            error?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.errorContainer
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onErrorContainer
                    )
                }
            }

            // Native Pull-to-Refresh account list
            PullToRefreshBox(
                isRefreshing = loading && accounts.isNotEmpty(),
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                when {
                    loading && accounts.isEmpty() -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        AccountsListSkeleton(count = 5)
                    }
                    filtered.isEmpty() -> Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 32.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            if (accounts.isEmpty()) "No accounts available. Pull down to refresh."
                            else "No accounts match your search or filter.",
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        grouped.forEach { (groupTitle, members) ->
                            item(key = "header:$groupTitle") {
                                Text(
                                    "$groupTitle (${members.size})".uppercase(Locale.ROOT),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp).semantics { heading() }
                                )
                            }
                            items(members, key = { it.id }) { account ->
                                val isYou = account.username.equals(currentUsername, true)
                                AccountListRow(
                                    account = account,
                                    isYou = isYou,
                                    avatarContent = { avatarContent(account, 42.dp) },
                                    onClick = { selectedAccount = account }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedAccount?.let { selected ->
        val account = accounts.firstOrNull { it.id == selected.id } ?: selected
        val isSelf = account.username.equals(currentUsername, true)
        val lastAdmin = isLastActiveAdmin(account, accounts)
        AccountManagementBottomSheet(
            account = account,
            isSelf = isSelf,
            isLastAdmin = lastAdmin,
            participants = linkParticipants,
            loading = loading,
            avatarContent = { avatarContent(account, 46.dp) },
            toolAccessContent = toolAccessContent,
            onDismiss = { selectedAccount = null },
            onLinkParticipant = { onLinkParticipant(account, it) },
            onUploadPhoto = { onUploadPhoto(account) },
            onUpdateToolAccess = { onUpdateToolAccess(account, it) },
            onRequestRoleChange = { nextRole ->
                openActionDialog(account, "change_role", presetRole = nextRole)
            },
            onAction = { action -> openActionDialog(account, action) }
        )
    }

    dialogTarget?.let { target ->
        val isSelfDemotion = dialogAction == "change_role" &&
            target.username.equals(currentUsername, true) &&
            normalizeAccountRole(target.role) == "admin" &&
            normalizeAccountRole(dialogRole) != "admin"
        val needsPassword = dialogAction == "approve" || dialogAction == "reset"
        val needsRole = dialogAction == "approve" || dialogAction == "change_role"
        val confirmOnly = dialogAction in listOf("decline", "disable", "enable", "delete")

        SchedulerAlertDialog(
            onDismissRequest = { if (!actionBusy) dialogTarget = null },
            title = {
                Text(
                    when {
                        isSelfDemotion -> "Demote your own account?"
                        dialogAction == "approve" -> "Approve account"
                        dialogAction == "reset" -> "Reset password"
                        dialogAction == "change_role" -> "Confirm role change"
                        dialogAction == "decline" -> "Reject access request?"
                        dialogAction == "disable" -> "Disable account?"
                        dialogAction == "delete" -> "Delete account permanently?"
                        else -> "Enable account?"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${target.displayName.ifBlank { target.username }} · @${target.username}",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (isSelfDemotion) {
                        Surface(shape = MaterialTheme.shapes.medium, color = colors.errorContainer) {
                            Text(
                                "You are about to remove your own Administrator privileges and sign out. You will lose access to Accounts & Access unless another active admin promotes you again.",
                                modifier = Modifier.padding(10.dp),
                                color = colors.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (needsRole && !isSelfDemotion) {
                        Text(
                            when (dialogAction) {
                                "approve" -> "Default role is Viewer (read-only) to prevent accidental edits."
                                else -> "Change role to ${accountRoleDisplayLabel(dialogRole)}? The user will be asked to sign in again."
                            },
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (dialogAction == "approve") {
                            RoleSelectorPills(
                                selectedRole = dialogRole,
                                allowAdmin = false,
                                enabled = !actionBusy,
                                onSelect = { dialogRole = it }
                            )
                        }
                    }
                    if (needsPassword) {
                        OutlinedTextField(
                            value = temporaryPassword,
                            onValueChange = { temporaryPassword = it; actionError = null },
                            enabled = !actionBusy,
                            isError = actionError != null,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            label = { Text("Temporary password (min 10 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (confirmOnly) {
                        Text(
                            when (dialogAction) {
                                "decline" -> "This access request will be rejected and removed."
                                "disable" -> "This account will lose access immediately and be signed out."
                                "delete" -> "This removes the login permanently and revokes its sessions. Saved schedules and audit records are retained."
                                else -> "This account will regain access to the workspace."
                            },
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    actionError?.let {
                        Text(it, color = colors.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !actionBusy && (!needsPassword || temporaryPassword.length >= 10),
                    onClick = {
                        actionBusy = true
                        actionError = null
                        actionScope.launch {
                            try {
                                onAction(target, dialogAction, if (needsRole) dialogRole else "", temporaryPassword)
                                temporaryPassword = ""
                                dialogTarget = null
                            } catch (err: Exception) {
                                if (err is kotlinx.coroutines.CancellationException) throw err
                                actionError = err.message ?: "Could not update account. Try again."
                            } finally {
                                actionBusy = false
                            }
                        }
                    }
                ) {
                    Text(
                        if (actionBusy) "Saving…"
                        else when {
                            isSelfDemotion -> "Demote myself"
                            dialogAction == "approve" -> "Approve as ${accountRoleDisplayLabel(dialogRole)}"
                            dialogAction == "reset" -> "Set password"
                            dialogAction == "decline" -> "Reject"
                            dialogAction == "disable" -> "Disable"
                            dialogAction == "enable" -> "Enable"
                            dialogAction == "delete" -> "Delete"
                            else -> "Save role"
                        },
                        color = if (dialogAction in listOf("delete", "decline") || isSelfDemotion) colors.error
                        else colors.primary
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !actionBusy, onClick = { dialogTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AccountListRow(
    account: RemoteAccount,
    isYou: Boolean,
    avatarContent: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isPending = account.status.equals("requested", true)
    val isDisabled = account.status.equals("disabled", true)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPending) colors.error.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            avatarContent()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        account.displayName.ifBlank { account.username },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isYou) {
                        Surface(shape = CircleShape, color = colors.primaryContainer) {
                            Text(
                                "You",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onPrimaryContainer
                            )
                        }
                    }
                }
                Text(
                    "@${account.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isPending) {
                        RoleBadgePill(account.role)
                    }
                    if (isPending) {
                        StatusBadgePill("Pending", colors.errorContainer, colors.onErrorContainer)
                    } else if (isDisabled) {
                        StatusBadgePill("Disabled", colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                }
            }
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun RoleBadgePill(role: String) {
    val colors = MaterialTheme.colorScheme
    val (bg, fg) = when (normalizeAccountRole(role)) {
        "admin" -> colors.primaryContainer to colors.onPrimaryContainer
        "scheduler" -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Surface(shape = CircleShape, color = bg) {
        Text(
            accountRoleDisplayLabel(role),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
private fun StatusBadgePill(label: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
private fun RoleSelectorPills(
    selectedRole: String,
    allowAdmin: Boolean,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val options = buildList {
        if (allowAdmin) add("admin" to "Administrator")
        add("scheduler" to "Scheduler")
        add("viewer" to "Viewer")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (key, label) ->
            val selected = normalizeAccountRole(selectedRole) == key
            Surface(
                onClick = { if (enabled && !selected) onSelect(key) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant)
            ) {
                Box(Modifier.padding(vertical = 10.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountManagementBottomSheet(
    account: RemoteAccount,
    isSelf: Boolean,
    isLastAdmin: Boolean,
    participants: List<AccountLinkParticipant>,
    loading: Boolean,
    avatarContent: @Composable () -> Unit,
    toolAccessContent: @Composable (RemoteAccount, Boolean, (Map<String, String>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onLinkParticipant: (Int?) -> Unit,
    onUploadPhoto: () -> Unit,
    onUpdateToolAccess: (Map<String, String>) -> Unit,
    onRequestRoleChange: (String) -> Unit,
    onAction: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPending = account.status.equals("requested", true)
    val isActive = account.status.equals("active", true)
    val isDisabled = account.status.equals("disabled", true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                avatarContent()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            account.displayName.ifBlank { account.username },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSelf) {
                            Surface(shape = CircleShape, color = colors.primaryContainer) {
                                Text(
                                    "You",
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onPrimaryContainer
                                )
                            }
                        }
                    }
                    Text("@${account.username}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isPending) RoleBadgePill(account.role)
                        if (isPending) StatusBadgePill("Pending", colors.errorContainer, colors.onErrorContainer)
                        else if (isDisabled) StatusBadgePill("Disabled", colors.surfaceContainerHighest, colors.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Close account sheet")
                }
            }

            if (isPending) {
                Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Message for administrator", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            account.requestNote.ifBlank { "No message was included with this request." },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onAction("approve") },
                        enabled = !loading,
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Approve (Viewer)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onAction("decline") },
                        enabled = !loading,
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f))
                    ) {
                        Text("Reject", maxLines = 1)
                    }
                }
            } else {
                HorizontalDivider(color = colors.outlineVariant)

                // 2. Role Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Access role", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    RoleSelectorPills(
                        selectedRole = account.role,
                        allowAdmin = true,
                        enabled = !loading && !isLastAdmin,
                        onSelect = onRequestRoleChange
                    )
                    if (isLastAdmin) {
                        Text(
                            "This is the last active Administrator. Promote another account before changing this role.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                // 3. Link to Participant
                if (isActive) {
                    HorizontalDivider(color = colors.outlineVariant)
                    var selectedMemberId by remember(account.id, account.memberId) { mutableStateOf(account.memberId) }
                    var menuOpen by remember(account.id) { mutableStateOf(false) }
                    val currentLabel = participants.firstOrNull { it.id == selectedMemberId }?.name
                        ?: account.memberName.takeIf { selectedMemberId != null && selectedMemberId == account.memberId && it.isNotBlank() }
                        ?: "Not linked"
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Linked participant", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val w = maxWidth
                            OutlinedButton(
                                onClick = { menuOpen = true },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(currentLabel, modifier = Modifier.weight(1f), textAlign = TextAlign.Start, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(AppIcons.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                modifier = Modifier.width(w).heightIn(max = 280.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Not linked") },
                                    onClick = { selectedMemberId = null; menuOpen = false }
                                )
                                participants.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        onClick = { selectedMemberId = p.id; menuOpen = false }
                                    )
                                }
                            }
                        }
                        if (selectedMemberId != account.memberId) {
                            FilledTonalButton(
                                onClick = { onLinkParticipant(selectedMemberId) },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Save participant link")
                            }
                        }
                    }
                }

                // 4. Per-account tool access overrides (non-admin only)
                if (normalizeAccountRole(account.role) != "admin") {
                    HorizontalDivider(color = colors.outlineVariant)
                    toolAccessContent(account, loading, onUpdateToolAccess)
                }

                // 5. Status & Account Controls
                HorizontalDivider(color = colors.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account status & security", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (isActive) "Active" else "Disabled", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                when {
                                    isSelf -> "You cannot disable your own account."
                                    isLastAdmin -> "Cannot disable the last active Administrator."
                                    isActive -> "Toggle off to revoke access and sign out."
                                    else -> "Toggle on to restore workspace access."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isActive,
                            enabled = !loading && !isSelf && !isLastAdmin,
                            onCheckedChange = { shouldEnable ->
                                onAction(if (shouldEnable) "enable" else "disable")
                            }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onUploadPhoto,
                            enabled = !loading,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (account.photoDataUrl.isBlank()) "Add photo" else "Change photo", maxLines = 1)
                        }
                        if (!isSelf) {
                            OutlinedButton(
                                onClick = { onAction("reset") },
                                enabled = !loading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Reset password", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (!isSelf && normalizeAccountRole(account.role) != "admin") {
                        TextButton(
                            onClick = { onAction("delete") },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                        ) {
                            Text("Delete account permanently")
                        }
                    }
                }
            }
        }
    }
}

package com.example.meetingscheduler

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun BiometricLockPreference(lock: AppLockController) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(color = colors.primaryContainer, shape = RoundedCornerShape(12.dp)) {
            Row(
                Modifier.fillMaxWidth().toggleable(value = lock.state.enabled, enabled = lock.state.attempt == null, role = Role.Switch, onValueChange = { lock.changeEnabled(it) }).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(AppIcons.Fingerprint, contentDescription = null,
                    tint = colors.primary, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text("Biometric lock", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                        color = colors.onPrimaryContainer)
                    Text("Locks when you leave the app", style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer)
                }
                Switch(checked = lock.state.enabled, enabled = lock.state.attempt == null,
                    onCheckedChange = null, modifier = Modifier.clearAndSetSemantics { })
            }
        }
        lock.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error)
            TextButton(onClick = { lock.openSecuritySettings() }) {
                Icon(AppIcons.Settings, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Security settings", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun AppLockScreen(lock: AppLockController) {
    val activity = LocalActivity.current as MainActivity
    val colors = MaterialTheme.colorScheme
    BackHandler { activity.moveTaskToBack(true) }
    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MeetingSchedulerBrandIcon(Modifier.size(72.dp), stringResource(R.string.app_name))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = colors.onSurface)
                Surface(shape = RoundedCornerShape(18.dp), color = colors.primaryContainer) {
                    Icon(AppIcons.Lock, contentDescription = null,
                        tint = colors.primary, modifier = Modifier.padding(16.dp).size(28.dp))
                }
                Text("Your workspace is locked", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Text("Use your fingerprint, face, or device screen lock to continue.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                lock.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error, textAlign = TextAlign.Center)
                }
                Button(onClick = { lock.unlock() }, enabled = lock.state.attempt == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)) {
                    if (lock.state.attempt != null) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp,
                            color = colors.onPrimary)
                    } else Icon(AppIcons.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (lock.state.attempt != null) "Authenticating…" else "Unlock")
                }
                if (lock.error != null) TextButton(onClick = { lock.openSecuritySettings() }) {
                    Icon(AppIcons.Settings, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Android security settings")
                }
            }
        }
    }
}

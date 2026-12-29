package com.example.meetingscheduler

import android.Manifest
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.BroadcastReceiver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import android.os.Bundle
import android.os.Build
import android.view.View
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun AppAboutSettingsCard(localWorkspace: Boolean = false) {
    val context = LocalContext.current
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    M3Card {
        AboutRow(
            title = "About this App",
            description = "Version, changelog, links and privacy",
            icon = SproutIcons.Description,
            onClick = { aboutOpen = true }
        )
    }
    if (aboutOpen) AboutThisAppDialog(
        localWorkspace = localWorkspace,
        onDismiss = { aboutOpen = false },
        onOpenLink = { url ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                .onFailure { Toast.makeText(context, context.getString(R.string.ui_no_app_is_available_to_open_this_link), Toast.LENGTH_SHORT).show() }
        }
    )
}

@Composable
private fun AboutRow(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Forest, modifier = Modifier.size(23.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Icon(SproutIcons.ArrowForward, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutThisAppDialog(
    localWorkspace: Boolean,
    onDismiss: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    val context = LocalContext.current
    var changelogOpen by rememberSaveable { mutableStateOf(false) }
    var developerOpen by rememberSaveable { mutableStateOf(false) }
    var licenseInfoOpen by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = AppSurface) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                TopAppBar(
                    title = { Text("About this App") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(SproutIcons.ArrowBack, contentDescription = "Back", tint = Ink)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = AppSurface)
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MeetingSchedulerBrandIcon(Modifier.size(58.dp), "JW Meeting Manager")
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    M3Card {
                        Text("App", style = MaterialTheme.typography.titleMedium)
                        AboutRow("Changelog", "What changed in this version", SproutIcons.History) {
                            changelogOpen = true
                        }
                        AboutRow("Developer", "Charle Dave", SproutIcons.Person) {
                            developerOpen = true
                        }
                    }
                    M3Card {
                        Text("Links", style = MaterialTheme.typography.titleMedium)
                        AboutRow("GitHub Repository", "Source code, issues and documentation", SproutIcons.Description) {
                            onOpenLink("https://github.com/charledave2/meeting-scheduler")
                        }
                        AboutRow("License", "License information", SproutIcons.Lock) { licenseInfoOpen = true }
                    }
                    M3Card {
                        Text("Privacy", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (localWorkspace) "Participants and schedules for this workspace are stored on this device. Workbook capture and app updates use the internet." else
                            "The app uses its connected cloud service to sync account, profile, participant and meeting schedule data with authorized users. Theme and font preferences are stored on this device. If notifications are enabled, Firebase Cloud Messaging is used to deliver assignment alerts. The app contains no ads or analytics SDK.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Muted,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }
    }
    if (changelogOpen) InstalledBuildChangelogDialog(onDismiss = { changelogOpen = false })
    if (developerOpen) DeveloperInfoDialog(onDismiss = { developerOpen = false })
    if (licenseInfoOpen) AlertDialog(
        onDismissRequest = { licenseInfoOpen = false },
        title = { Text("License information") },
        text = { Text(context.getString(R.string.ui_an_app_level_open_source_license_has_not_been_specified_in_this_repository)) },
        confirmButton = { TextButton(onClick = { licenseInfoOpen = false }) { Text("Okay") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}



@Composable
private fun DeveloperInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Developer") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.developer_avatar),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(88.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
                Text("Charle Dave", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text("Developer of JW Meeting Manager", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Text("@charledave2", style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun InstalledBuildChangelogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = BuildConfig.VERSION_NAME
    var notes by remember(context, version) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(context, version) {
        notes = withContext(Dispatchers.IO) {
            val installedRelease = version.removeSuffix("-preview")
            runCatching {
                context.assets.open("app-changelog.md").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    val heading = "## v$installedRelease"
                    lines.dropWhile { it != heading && !it.startsWith("$heading ") }
                        .drop(1)
                        .takeWhile { !it.startsWith("## ") }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .toList()
                }
            }.getOrDefault(emptyList())
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Changelog") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Version $version", style = MaterialTheme.typography.titleSmall)
                val changes = notes
                when {
                    changes == null -> CircularProgressIndicator(Modifier.size(24.dp))
                    changes.isEmpty() -> Text("No changelog was included for this build.", color = Muted)
                    else -> changes.forEach { change ->
                        if (change.startsWith("- ")) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("•", color = Forest)
                                Text(change.removePrefix("- "), modifier = Modifier.weight(1f))
                            }
                        } else Text(change)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

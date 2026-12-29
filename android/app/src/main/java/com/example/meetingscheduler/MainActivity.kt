package com.example.meetingscheduler

import android.Manifest

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.BroadcastReceiver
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHARE_RESULT_PREFS = "schedule_share_result"
private const val SHARE_CHOSEN_ACTION = "com.example.meetingscheduler.SHARE_TARGET_CHOSEN"
private const val LEGACY_WORKBOOK_WEEK_START = "2026-11-09"

class ShareTargetChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra("share_type") ?: return
        context.getSharedPreferences(SHARE_RESULT_PREFS, Context.MODE_PRIVATE)
            .edit().putString("selected_type", type).apply()
    }
}


private fun fitScheduleWebView(
    view: WebView,
    targetWidthPx: Int,
    targetHeightPx: Int,
    density: Float,
    onReady: () -> Unit,
    onFailure: () -> Unit
) {
    var widthExpanded = false
    var layoutWidthCss = SCHEDULE_EXPORT_CSS_WIDTH.toFloat()
    fun measureContent(attempt: Int) {
        val measureScript = "(document.fonts && document.fonts.status === 'loading') ? -1 : document.body.scrollHeight"
        view.evaluateJavascript(measureScript) { rawHeight ->
            val contentHeight = rawHeight?.trim()?.toFloatOrNull() ?: -1f
            if (contentHeight <= 0f) {
                if (attempt < 30) view.postDelayed({ measureContent(attempt + 1) }, 100L) else onFailure()
                return@evaluateJavascript
            }
            if (!widthExpanded) {
                widthExpanded = true
                // A tall schedule used to shrink the fixed-width page, leaving a blank
                // strip on the right. Give its columns that space before fitting to A4.
                val pageWidthCss = (targetWidthPx * contentHeight / targetHeightPx)
                    .coerceIn(SCHEDULE_EXPORT_CSS_WIDTH.toFloat(), SCHEDULE_EXPORT_CSS_WIDTH * 1.8f)
                if (pageWidthCss > SCHEDULE_EXPORT_CSS_WIDTH + 1f) {
                    layoutWidthCss = pageWidthCss
                    view.evaluateJavascript("document.body.style.width='${pageWidthCss}px'; true") {
                        measureContent(attempt + 1)
                    }
                    return@evaluateJavascript
                }
            }
            val widthScale = targetWidthPx / (layoutWidthCss * density)
            val heightScale = targetHeightPx / (contentHeight * density)
            val fitScale = minOf(widthScale, heightScale).coerceAtLeast(0.01f)
            view.evaluateJavascript("document.body.style.zoom='$fitScale'; true") {
                view.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) { view.postDelayed(onReady, 100L) }
                })
            }
        }
    }
    measureContent(0)
}

private data class PaletteAccents(
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondary: Color, val onSecondary: Color, val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiary: Color, val onTertiary: Color, val tertiaryContainer: Color, val onTertiaryContainer: Color
)

private fun paletteAccents(id: String, dark: Boolean) = when (id) {
    "ocean" -> if (dark) PaletteAccents(
        Color(0xFFA4C9F0), Color(0xFF17324B), Color(0xFF294B69), Color(0xFFD8EAFA),
        Color(0xFFB8CADB), Color(0xFF243746), Color(0xFF394F61), Color(0xFFD6E5F2),
        Color(0xFF9ED4D7), Color(0xFF00373A), Color(0xFF004F53), Color(0xFFB6ECEF)
    ) else PaletteAccents(
        Color(0xFF315F8C), Color.White, Color(0xFFD4E6F7), Color(0xFF0D1D2F),
        Color(0xFF496981), Color.White, Color(0xFFD5E8F1), Color(0xFF10212B),
        Color(0xFF22666A), Color.White, Color(0xFFB6ECEF), Color(0xFF002021)
    )
    "teal" -> if (dark) PaletteAccents(Color(0xFF80D5C4), Color(0xFF00382F), Color(0xFF005144), Color(0xFF9CF2DF), Color(0xFFB0CCC4), Color(0xFF203732), Color(0xFF354C45), Color(0xFFD0E8DF), Color(0xFFAFCBCB), Color(0xFF1C3535), Color(0xFF324B4B), Color(0xFFCAE7E6))
        else PaletteAccents(Color(0xFF006B5F), Color.White, Color(0xFF9CF2DF), Color(0xFF00201B), Color(0xFF4B635C), Color.White, Color(0xFFD0E8DF), Color(0xFF0A211B), Color(0xFF456364), Color.White, Color(0xFFCAE7E6), Color(0xFF062020))
    "amber" -> if (dark) PaletteAccents(Color(0xFFE8C66D), Color(0xFF352900), Color(0xFF564310), Color(0xFFF8E6A9), Color(0xFFD1C49E), Color(0xFF352F1F), Color(0xFF4D442E), Color(0xFFEDE1C2), Color(0xFFE0C2A5), Color(0xFF3E2D1C), Color(0xFF58432E), Color(0xFFF9DEBF))
        else PaletteAccents(Color(0xFF6D5300), Color.White, Color(0xFFF2E5B7), Color(0xFF241A00), Color(0xFF625B43), Color.White, Color(0xFFEDE1C2), Color(0xFF1F1B0D), Color(0xFF76573A), Color.White, Color(0xFFF9DEBF), Color(0xFF2B1708))
    "terracotta" -> if (dark) PaletteAccents(
        Color(0xFFFFB49A), Color(0xFF53220F), Color(0xFF723923), Color(0xFFFFDBCE),
        Color(0xFFE7BEAE), Color(0xFF462A20), Color(0xFF604034), Color(0xFFFFDBCE),
        Color(0xFFD5C589), Color(0xFF37300C), Color(0xFF50471F), Color(0xFFF3E1A5)
    ) else PaletteAccents(
        Color(0xFF8D472E), Color.White, Color(0xFFFFDBCE), Color(0xFF351004),
        Color(0xFF77564A), Color.White, Color(0xFFF6DDCF), Color(0xFF2C160E),
        Color(0xFF665A2D), Color.White, Color(0xFFF3E1A5), Color(0xFF211A03)
    )
    "graphite" -> if (dark) PaletteAccents(
        Color(0xFFC8CDD4), Color(0xFF2E3339), Color(0xFF454B52), Color(0xFFE4E8ED),
        Color(0xFFC5C7CA), Color(0xFF2E3033), Color(0xFF45474B), Color(0xFFE2E3E6),
        Color(0xFFC1CAD1), Color(0xFF2B333A), Color(0xFF414A52), Color(0xFFDDE6ED)
    ) else PaletteAccents(
        Color(0xFF4A5159), Color.White, Color(0xFFDFE3E9), Color(0xFF191E24),
        Color(0xFF56595D), Color.White, Color(0xFFE4E5E8), Color(0xFF1A1C1F),
        Color(0xFF4F5C65), Color.White, Color(0xFFDEE7EE), Color(0xFF17222A)
    )
    else -> if (dark) PaletteAccents(
            Color(0xFF96D5A9), Color(0xFF00391C), Color(0xFF12512E), Color(0xFFB1F1C5),
            Color(0xFFB7CBBD), Color(0xFF243529), Color(0xFF3A4B3F), Color(0xFFD3E8D8),
            Color(0xFFA0CFD7), Color(0xFF00363D), Color(0xFF1E4D54), Color(0xFFBBEBF2)
        )
        else PaletteAccents(
            Color(0xFF2E6A45), Color.White, Color(0xFFB0F1C2), Color(0xFF00210F),
            Color(0xFF516356), Color.White, Color(0xFFD3E8D8), Color(0xFF102016),
            Color(0xFF206480), Color.White, Color(0xFFC2E8FF), Color(0xFF001E2C)
        )
}

private fun schedulerColorScheme(dark: Boolean, palette: String): ColorScheme {
    val accent = paletteAccents(palette, dark)
    val inverse = paletteAccents(palette, !dark)
    val colors = if (dark) darkColorScheme(
        primary = accent.primary, onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer, onPrimaryContainer = accent.onPrimaryContainer,
        secondary = accent.secondary, onSecondary = accent.onSecondary,
        secondaryContainer = accent.secondaryContainer, onSecondaryContainer = accent.onSecondaryContainer,
        tertiary = accent.tertiary, onTertiary = accent.onTertiary,
        tertiaryContainer = accent.tertiaryContainer, onTertiaryContainer = accent.onTertiaryContainer,
        background = Color(0xFF181C1A), onBackground = Color(0xFFDEE4E0), surface = Color(0xFF101411), onSurface = Color(0xFFDEE4E0),
        surfaceDim = Color(0xFF101411), surfaceBright = Color(0xFF383E3A),
        surfaceContainerLowest = Color(0xFF101411), surfaceContainerLow = Color(0xFF181C1A),
        surfaceContainer = Color(0xFF1C211E), surfaceContainerHigh = Color(0xFF272B28), surfaceContainerHighest = Color(0xFF313633),
        onSurfaceVariant = Color(0xFFBDCAC0), outline = Color(0xFF87948B), outlineVariant = Color(0xFF3E4941),
        surfaceVariant = Color(0xFF1C211E), surfaceTint = accent.primary,
        error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), scrim = Color.Black,
        inverseSurface = Color(0xFFDEE4E0), inverseOnSurface = Color(0xFF2D312E), inversePrimary = inverse.primary
    ) else lightColorScheme(
        primary = accent.primary, onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer, onPrimaryContainer = accent.onPrimaryContainer,
        secondary = accent.secondary, onSecondary = accent.onSecondary,
        secondaryContainer = accent.secondaryContainer, onSecondaryContainer = accent.onSecondaryContainer,
        tertiary = accent.tertiary, onTertiary = accent.onTertiary,
        tertiaryContainer = accent.tertiaryContainer, onTertiaryContainer = accent.onTertiaryContainer,
        background = Color(0xFFF0F5EE), onBackground = Color(0xFF181D18), surface = Color(0xFFF6FBF4), onSurface = Color(0xFF181D18),
        surfaceDim = Color(0xFFD6DBD4), surfaceBright = Color(0xFFF6FBF4),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F5EE),
        surfaceContainer = Color(0xFFEAF0E8), surfaceContainerHigh = Color(0xFFE4EAE2), surfaceContainerHighest = Color(0xFFDEE4DC),
        outline = Color(0xFF707972), outlineVariant = Color(0xFFBFC9C0),
        surfaceVariant = Color(0xFFEAF0E8), onSurfaceVariant = Color(0xFF414941), surfaceTint = accent.primary,
        error = Color(0xFFBA1A1A), onError = Color.White,
        errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002), scrim = Color.Black,
        inverseSurface = Color(0xFF2D322D), inverseOnSurface = Color(0xFFEEF2EB), inversePrimary = inverse.primary
    )
    if (palette == "forest") return colors

    // Keep neutral surfaces quiet while reflecting the selected palette in both modes.
    fun tinted(neutral: Color): Color = lerp(neutral, accent.primary, .07f)
    return colors.copy(
        background = tinted(if (dark) Color(0xFF181A19) else Color(0xFFF4F4F4)),
        onBackground = if (dark) Color(0xFFE4E4E4) else Color(0xFF191919),
        surface = tinted(if (dark) Color(0xFF111212) else Color(0xFFFAFAFA)),
        surfaceDim = tinted(if (dark) Color(0xFF111212) else Color(0xFFDBDBDB)),
        surfaceBright = tinted(if (dark) Color(0xFF383939) else Color(0xFFFAFAFA)),
        surfaceContainerLowest = tinted(if (dark) Color(0xFF0C0D0D) else Color.White),
        surfaceContainerLow = tinted(if (dark) Color(0xFF181A19) else Color(0xFFF4F4F4)),
        surfaceContainer = tinted(if (dark) Color(0xFF1F2020) else Color(0xFFEEEEEE)),
        surfaceContainerHigh = tinted(if (dark) Color(0xFF282929) else Color(0xFFE8E8E8)),
        surfaceContainerHighest = tinted(if (dark) Color(0xFF323333) else Color(0xFFE2E2E2)),
        surfaceVariant = tinted(if (dark) Color(0xFF282929) else Color(0xFFE8E8E8)),
        onSurface = if (dark) Color(0xFFE4E4E4) else Color(0xFF191919),
        onSurfaceVariant = if (dark) Color(0xFFC8C8C8) else Color(0xFF444444),
        outline = tinted(if (dark) Color(0xFF909090) else Color(0xFF747474)),
        outlineVariant = tinted(if (dark) Color(0xFF454545) else Color(0xFFC6C6C6)),
        inverseSurface = if (dark) Color(0xFFE4E4E4) else Color(0xFF303030),
        inverseOnSurface = if (dark) Color(0xFF303030) else Color(0xFFF1F1F1)
    )
}

// The enum keys also identify stored preferences and Android launcher aliases.
private enum class AppPaletteStyle(val label: String, private val palette: String, val launcherAlias: String) {
    TONAL_SPOT("Forest", "forest", "LauncherTonalSpot"),
    NEUTRAL("Ocean", "ocean", "LauncherNeutral"),
    VIBRANT("Teal", "teal", "LauncherVibrant"),
    EXPRESSIVE("Amber", "amber", "LauncherExpressive"),
    TERRACOTTA("Terracotta", "terracotta", "LauncherTerracotta"),
    GRAPHITE("Graphite", "graphite", "LauncherGraphite");

    fun launcherAlias(darkMode: Boolean): String = if (darkMode) "${launcherAlias}Dark" else launcherAlias

    val swatch: Color get() = paletteAccents(palette, false).primary

    fun colorScheme(dark: Boolean): ColorScheme = schedulerColorScheme(dark, palette)
}

private enum class AppThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

/**
 * Apply launcher icon changes only after the activity has left the foreground.
 * Some OEM launchers stop the task when a currently running launcher alias is disabled.
 */
private fun syncLauncherPalette(context: Context, selected: AppPaletteStyle, darkMode: Boolean) {
    val preferenceKey = "${selected.name}:${if (darkMode) "dark" else "light"}"
    val iconPrefs = context.getSharedPreferences("meeting_scheduler_launcher", Context.MODE_PRIVATE)
    if (iconPrefs.getString("applied_palette", null) == preferenceKey) return

    val packageManager = context.packageManager
    val activeAlias = selected.launcherAlias(darkMode)
    val aliases = AppPaletteStyle.entries.flatMap { listOf(it.launcherAlias, it.launcherAlias(darkMode = true)) }
    val changes = aliases.map { alias ->
        val component = ComponentName(context, "${context.packageName}.$alias")
        val state = if (alias == activeAlias) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        Triple(alias, component, state)
    }

    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.setComponentEnabledSettings(changes.map { (_, component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            // Apply while the activity is stopped, enable the new entry before disabling the old one.
            changes.firstOrNull { it.first == activeAlias }?.let { (_, component, state) ->
                packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
            changes.filterNot { it.first == activeAlias }.forEach { (_, component, state) ->
                packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
        iconPrefs.edit().putString("applied_palette", preferenceKey).apply()
    }
}

private val Forest @Composable get() = MaterialTheme.colorScheme.primary
private val ForestContainer @Composable get() = MaterialTheme.colorScheme.primaryContainer
private val AppSurface @Composable get() = MaterialTheme.colorScheme.background
private val SurfaceContainer @Composable get() = MaterialTheme.colorScheme.surfaceVariant
private val Ink @Composable get() = MaterialTheme.colorScheme.onSurface
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val IsDarkPalette @Composable get() = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f

class MainActivity : FragmentActivity() {
    internal var pendingSchedulePreviewId by mutableIntStateOf(0)
        private set

    private fun scheduleIdFromIntent(openIntent: Intent?): Int {
        val raw = runCatching { openIntent?.getStringExtra("scheduleId")?.toIntOrNull() }.getOrNull()
            ?: runCatching { openIntent?.getIntExtra("scheduleId", 0) ?: 0 }.getOrDefault(0)
        return raw.takeIf { it > 0 } ?: 0
    }

    internal fun consumeSchedulePreview(id: Int) {
        if (pendingSchedulePreviewId == id) pendingSchedulePreviewId = 0
    }

    internal lateinit var appLock: AppLockController
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingSchedulePreviewId = scheduleIdFromIntent(intent)
        MeetingPushNotifications.createChannel(this)
        appLock = AppLockController(this)
        appLock.updatePrivacy()
        setContent { MeetingSchedulerRoot(window) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingSchedulePreviewId = scheduleIdFromIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::appLock.isInitialized) appLock.onForeground()
    }

    override fun onPause() {
        if (::appLock.isInitialized) appLock.onBackground()
        super.onPause()
    }

    override fun onStop() {
        if (::appLock.isInitialized) appLock.onBackground()
        runCatching {
            val store = LocalWorkspaceStore(this)
            val darkMode = when (store.themeMode) {
                AppThemeMode.SYSTEM -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            syncLauncherPalette(this, store.paletteStyle, darkMode)
        }
        super.onStop()
    }
}

internal data class Participant(
    val name: String,
    val appointment: String = "Publisher",
    val service: String = "Publisher",
    val gender: String = "Brother",
    val enabled: Boolean = true,
    val id: Int = 0,
    val unbaptized: Boolean = false
) {
    val isRegularPioneer: Boolean
        get() = service.replace('_', ' ').equals("Regular Pioneer", ignoreCase = true)
}

private fun JSONObject.toSharedParticipant() = Participant(
    name = optString("name"),
    appointment = optString("appointment"),
    service = optString("serviceStatus"),
    gender = optString("gender").ifBlank { "unspecified" },
    enabled = optBoolean("active", true),
    id = optInt("id"),
    unbaptized = optBoolean("unbaptized")
)

private fun Participant.isBrother() = gender.equals("brother", true)
private fun Participant.isAppointedBrother() = isBrother() && appointment.lowercase().replace('_',' ').let { it=="elder" || it=="ministerial" || it=="ministerial servant" || it=="ministerialservant" }

internal data class Assignment(
    val title: String, val detail: String = "", val person: String = "", val id: Int = 0,
    val time: String = "", val section: String = "", val duration: String = "",
    val assistant: String = "", val secondaryAssignee: String = "", val secondaryAssistant: String = "",
    val hasAssistant: Boolean = false, val hasSecondary: Boolean = false, val hasSecondaryAssistant: Boolean = false
)
private data class ScheduleAssignmentValue(val key: String, val label: String, val person: String)
private enum class ScheduleChangeKind { ADDED, REPLACED, REMOVED }
private data class ScheduleAssignmentChange(
    val kind: ScheduleChangeKind,
    val label: String,
    val previousPerson: String = "",
    val currentPerson: String = ""
)

private fun scheduleAssignmentValues(
    parts: List<Assignment>, chairman: String, openingPrayer: String, adviser: String, audienceGroup: String
): List<ScheduleAssignmentValue> = buildList {
    add(ScheduleAssignmentValue("role:chairman", "Chairman", chairman))
    add(ScheduleAssignmentValue("role:openingPrayer", "Opening prayer", openingPrayer))
    add(ScheduleAssignmentValue("role:adviser", "Second Hall adviser", adviser))
    add(ScheduleAssignmentValue("role:group", "Group", audienceGroup))
    parts.forEachIndexed { index, part ->
        val title = part.title.trim().replace(Regex("\\s+"), " ").ifBlank { "Part ${index + 1}" }
            .let { if (it.length > 54) it.take(51).trimEnd() + "…" else it }
        val partKey = part.id.takeIf { it > 0 }?.toString() ?: "index:$index"
        fun slot(name: String, suffix: String, person: String) {
            add(ScheduleAssignmentValue("part:$partKey:$suffix", "$title · $name", person))
        }
        val lowerTitle = part.title.lowercase(Locale.ROOT)
        val bibleStudy = lowerTitle.contains("pag-aaral ng kongregasyon sa bibliya")
        val bibleReading = lowerTitle.contains("pagbabasa ng bibliya")
        val what = lowerTitle.contains("ano ang sasabihin mo")
        val dualHall = (part.section == "ministry" && !what) || bibleReading
        val qualified = !what && (part.section == "living" || (part.section == "treasures" && !bibleReading))
        val mainRole = when {
            bibleStudy -> "Conductor"
            dualHall -> "Main Hall"
            what -> "Brother"
            qualified -> "Qualified brother"
            else -> "Participant"
        }
        slot(mainRole, "main", part.person)
        if (part.hasAssistant || part.assistant.isNotBlank()) {
            slot(if (bibleStudy) "Reader" else if (dualHall) "Main Hall assistant" else "Assistant", "assistant", part.assistant)
        }
        if (part.hasSecondary || part.secondaryAssignee.isNotBlank()) slot("Second Hall", "second", part.secondaryAssignee)
        if (part.hasSecondaryAssistant || part.secondaryAssistant.isNotBlank()) slot("Second Hall assistant", "secondAssistant", part.secondaryAssistant)
    }
}

private fun summarizeScheduleChanges(
    previous: List<ScheduleAssignmentValue>, current: List<ScheduleAssignmentValue>
): List<ScheduleAssignmentChange> {
    val previousByKey = previous.associateBy { it.key }
    val currentByKey = current.associateBy { it.key }
    val orderedKeys = (previous.map { it.key } + current.map { it.key }).distinct()
    return buildList {
        orderedKeys.forEach { key ->
            val before = previousByKey[key]
            val after = currentByKey[key]
            val oldPerson = before?.person.orEmpty().trim()
            val newPerson = after?.person.orEmpty().trim()
            val label = after?.label ?: before?.label.orEmpty()
            when {
                oldPerson.isBlank() && newPerson.isNotBlank() -> add(ScheduleAssignmentChange(ScheduleChangeKind.ADDED, label, currentPerson = newPerson))
                oldPerson.isNotBlank() && newPerson.isBlank() -> add(ScheduleAssignmentChange(ScheduleChangeKind.REMOVED, label, previousPerson = oldPerson))
                oldPerson.isNotBlank() && !oldPerson.equals(newPerson, ignoreCase = true) -> add(ScheduleAssignmentChange(ScheduleChangeKind.REPLACED, label, oldPerson, newPerson))
            }
        }
    }
}

private data class MissingAssignmentSlot(val key: String, val label: String)

private fun missingRequiredAssignmentSlots(
    parts: List<Assignment>, chairman: String, openingPrayer: String, adviser: String
): List<String> = missingAssignmentTargets(parts, chairman, openingPrayer, adviser).map { it.label }

private fun missingAssignmentTargets(
    parts: List<Assignment>, chairman: String, openingPrayer: String, adviser: String
): List<MissingAssignmentSlot> = buildList {
    if (chairman.isBlank()) add(MissingAssignmentSlot("chairman", "Chairman"))
    if (openingPrayer.isBlank()) add(MissingAssignmentSlot("opening_prayer", "Opening prayer"))
    if (adviser.isBlank()) add(MissingAssignmentSlot("adviser", "Second Hall adviser"))
    parts.forEachIndexed { index, part ->
        val displayTitle = assignmentPartTitle(part.title)
        val title = displayTitle.replace(Regex("\\s+"), " ").ifBlank { "Bahagi ${index + 1}" }
            .let { if (it.length > 54) it.take(51).trimEnd() + "…" else it }
        val lowerTitle = displayTitle.lowercase(Locale.ROOT)
        val bibleStudy = lowerTitle.contains("pag-aaral ng kongregasyon sa bibliya")
        val bibleReading = lowerTitle.contains("pagbabasa ng bibliya")
        val what = lowerTitle.contains("ano ang sasabihin mo")
        val dualHall = (part.section == "ministry" && !what) || bibleReading
        val qualified = !what && (part.section == "living" || (part.section == "treasures" && !bibleReading))
        val mainRole = when {
            bibleStudy -> "Conductor"
            dualHall -> "Main Hall"
            what -> "Brother"
            qualified -> "Qualified brother"
            else -> "Participant"
        }
        if (part.person.isBlank()) add(MissingAssignmentSlot("$index:main", "$title · $mainRole"))
        if (part.hasAssistant && part.assistant.isBlank()) add(MissingAssignmentSlot("$index:assistant", "$title · ${if (bibleStudy) "Reader" else if (dualHall) "Main Hall assistant" else "Assistant"}"))
        if (part.hasSecondary && part.secondaryAssignee.isBlank()) add(MissingAssignmentSlot("$index:secondary", "$title · Second Hall"))
        if (part.hasSecondaryAssistant && part.secondaryAssistant.isBlank()) add(MissingAssignmentSlot("$index:secondaryAssistant", "$title · Second Hall assistant"))
    }
}

private fun deduplicateAssignmentParticipants(parts: List<Assignment>): List<Assignment> {
    val assigned = mutableSetOf<String>()
    fun keepFirst(name: String): String {
        val key = name.trim().lowercase(Locale.ROOT)
        if (key.isBlank()) return name
        return if (assigned.add(key)) name else ""
    }
    return parts.map { part ->
        part.copy(
            person = keepFirst(part.person),
            assistant = keepFirst(part.assistant),
            secondaryAssignee = keepFirst(part.secondaryAssignee),
            secondaryAssistant = keepFirst(part.secondaryAssistant)
        )
    }
}

private fun assignParticipantToOneSlot(parts: MutableList<Assignment>, partIndex: Int, slot: String, name: String) {
    if (partIndex !in parts.indices) return
    if (name.isNotBlank()) {
        parts.indices.forEach { index ->
            val part = parts[index]
            fun keep(field: String): Boolean = index == partIndex && slot == field
            fun clearDuplicate(value: String, field: String): String =
                if (!keep(field) && value.trim().equals(name.trim(), ignoreCase = true)) "" else value
            parts[index] = part.copy(
                person = clearDuplicate(part.person, "main"),
                assistant = clearDuplicate(part.assistant, "assistant"),
                secondaryAssignee = clearDuplicate(part.secondaryAssignee, "secondary"),
                secondaryAssistant = clearDuplicate(part.secondaryAssistant, "secondaryAssistant")
            )
        }
    }
    val part = parts[partIndex]
    parts[partIndex] = when (slot) {
        "assistant" -> part.copy(assistant = name)
        "secondary" -> part.copy(secondaryAssignee = name)
        "secondaryAssistant" -> part.copy(secondaryAssistant = name)
        else -> part.copy(person = name)
    }
}

private fun Assignment.withoutParticipant(name: String): Assignment {
    if (name.isBlank()) return this
    fun clear(value: String): String =
        if (value.trim().equals(name.trim(), ignoreCase = true)) "" else value
    return copy(
        person = clear(person),
        assistant = clear(assistant),
        secondaryAssignee = clear(secondaryAssignee),
        secondaryAssistant = clear(secondaryAssistant)
    )
}


internal data class SavedSchedule(
    val week: String,
    val reading: String,
    val saved: String,
    val weekStart: String = "",
    val openingSong: String = "27",
    val closingSong: String = "132",
    val assignments: List<Assignment> = emptyList(),
    val chairman: String = "", val openingPrayer: String = "", val adviser: String = "", val audienceGroup: String = "",
    val meetingDate: LocalDate? = null, val meetingStart: java.time.LocalTime? = null,
    val closingPrayer: String = ""
)
internal enum class Screen(val title: String, val section: String) {
    HOME("Home", "OVERVIEW"),
    DETAILS("Workbook", "SCHEDULE TOOLS"),
    ASSIGNMENTS("Assignments", "SCHEDULE TOOLS"),
    PREVIEW("Preview & Export", "SCHEDULE TOOLS"),
    PARTICIPANTS("Participants", "CONGREGATION"),
    HISTORY("History", "CONGREGATION"),
    ACCOUNTS("Account & Settings", "ACCOUNT")
}

private fun sharedToolKey(screen: Screen): String = when (screen) {
    Screen.HOME -> "home"
    Screen.DETAILS -> "workbook"
    Screen.ASSIGNMENTS -> "assignments"
    Screen.PREVIEW -> "preview"
    Screen.PARTICIPANTS -> "participants"
    Screen.HISTORY -> "history"
    Screen.ACCOUNTS -> "accounts"
}

private fun sharedToolMode(screen: Screen, role: String, overrides: Map<String, String>): String {
    if (role.equals("admin", true) || role.equals("administrator", true)) return "edit"
    val key = sharedToolKey(screen)
    if (key == "accounts") return "hidden"
    val defaults = if (role.equals("scheduler", true)) mapOf(
        "home" to "view", "workbook" to "edit", "assignments" to "edit",
        "preview" to "edit", "participants" to "hidden", "history" to "view"
    ) else mapOf("home" to "view", "workbook" to "hidden", "assignments" to "hidden", "preview" to "hidden", "participants" to "hidden", "history" to "hidden")
    return overrides[key] ?: defaults[key] ?: "hidden"
}

internal fun canAccessSharedScreen(screen: Screen, signedIn: Boolean, role: String, overrides: Map<String, String>): Boolean =
    if (screen == Screen.ACCOUNTS) signedIn else sharedToolMode(screen, role, overrides) != "hidden"

internal fun canEditSharedScreen(screen: Screen, role: String, overrides: Map<String, String>): Boolean =
    role.equals("admin", true) || (role.equals("scheduler", true) && sharedToolMode(screen, role, overrides) == "edit")

private class LocalWorkspaceStore(context: Context, account: String? = null) {
    private val prefs = context.getSharedPreferences(account?.let { "shared_account_$it" } ?: "meeting_scheduler_workspace", Context.MODE_PRIVATE)
    private fun profileKey(kind: String, username: String) = "${kind}_${username.trim().lowercase(Locale.ROOT).ifBlank { "account" }}"
    fun profileName(username: String, default: String) = prefs.getString(profileKey("profile_name", username), null)?.takeIf { it.isNotBlank() } ?: default
    fun saveProfileName(username: String, value: String) { prefs.edit().putString(profileKey("profile_name", username), value).apply() }
    fun profilePhoto(username: String) = prefs.getString(profileKey("profile_photo_path", username), null)
    fun saveProfilePhoto(username: String, path: String) { prefs.edit().putString(profileKey("profile_photo_path", username), path).apply() }
    var themeMode: AppThemeMode
        get() = prefs.getString("theme_mode", null)?.let { saved ->
            runCatching { AppThemeMode.valueOf(saved) }.getOrNull()
        } ?: if (prefs.contains("dark_mode")) {
            if (prefs.getBoolean("dark_mode", true)) AppThemeMode.DARK else AppThemeMode.LIGHT
        } else AppThemeMode.SYSTEM
        set(value) { prefs.edit().putString("theme_mode", value.name).apply() }
    var paletteStyle: AppPaletteStyle
        get() = runCatching { AppPaletteStyle.valueOf(prefs.getString("palette_style", AppPaletteStyle.TONAL_SPOT.name) ?: AppPaletteStyle.TONAL_SPOT.name) }
            .getOrDefault(AppPaletteStyle.TONAL_SPOT)
        set(value) { prefs.edit().putString("palette_style", value.name).apply() }
    var appFontScale: Float
        get() = prefs.getFloat("app_font_scale", 1f).coerceIn(0.85f, 1.35f)
        set(value) { prefs.edit().putFloat("app_font_scale", value.coerceIn(0.85f, 1.35f)).apply() }
    fun detail(key: String, fallback: String) = prefs.getString("detail_$key", fallback) ?: fallback
    fun setDetail(key: String, value: String) { prefs.edit().putString("detail_$key", value).apply() }
    fun removeDetail(key: String) { prefs.edit().remove("detail_$key").apply() }
    fun workbookWeekStart(fallback: String): String {
        val saved = prefs.getString("detail_week", null) ?: return fallback
        if (saved == LEGACY_WORKBOOK_WEEK_START && loadHistory().none { it.weekStart == LEGACY_WORKBOOK_WEEK_START }) {
            setDetail("week", fallback)
            return fallback
        }
        return saved
    }
    fun saveDetails(week: String, bible: String, opening: String, closing: String, workbook: String) {
        prefs.edit().putString("detail_week", week).putString("detail_bible", bible)
            .putString("detail_opening", opening).putString("detail_closing", closing)
            .putString("detail_workbook", workbook).apply()
    }
    fun loadParticipants(): List<Participant> = readList("participants") { o ->
        Participant(o.optString("name"), o.optString("appointment", "publisher"), o.optString("service", "none"), o.optString("gender", "brother"), o.optBoolean("enabled", true),o.optInt("id"),o.optBoolean("unbaptized",false))
    } ?: emptyList()
    fun saveParticipants(items: List<Participant>) = writeList("participants", items.map { o -> JSONObject().put("name",o.name).put("appointment",o.appointment).put("service",o.service).put("gender",o.gender).put("enabled",o.enabled).put("id",o.id).put("unbaptized",o.unbaptized) })
    fun loadAssignments(): List<Assignment> = readList("assignments") { o -> o.toAssignment() } ?: emptyList()
    fun saveAssignments(items: List<Assignment>) = writeList("assignments", items.map { it.toJson() })
    fun loadHistory(): List<SavedSchedule> = readList("history") { o ->
        val a = o.optJSONArray("assignments") ?: JSONArray()
        val assignments = buildList { for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(it.toAssignment()) } }
        SavedSchedule(o.optString("week"),o.optString("reading"),o.optString("saved"),o.optString("weekStart"),o.optString("openingSong","27"),o.optString("closingSong","132"),assignments,o.optString("chairman"),o.optString("openingPrayer"),o.optString("adviser"),o.optString("audienceGroup"),closingPrayer=o.optString("closingPrayer"))
    } ?: emptyList()
    fun saveHistory(items: List<SavedSchedule>) = writeList("history", items.map { item ->
        val assignments = JSONArray().apply { item.assignments.forEach { put(it.toJson()) } }
        JSONObject().put("week",item.week).put("reading",item.reading).put("saved",item.saved).put("weekStart",item.weekStart).put("openingSong",item.openingSong).put("closingSong",item.closingSong).put("assignments",assignments).put("chairman",item.chairman).put("openingPrayer",item.openingPrayer).put("closingPrayer",item.closingPrayer).put("adviser",item.adviser).put("audienceGroup",item.audienceGroup)
    })
    fun loadSharedDrafts(): List<SavedSchedule> = readList("shared_drafts") { o ->
        val a = o.optJSONArray("assignments") ?: JSONArray()
        val assignments = buildList { for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(it.toAssignment()) } }
        SavedSchedule(o.optString("week"),o.optString("reading"),o.optString("saved"),o.optString("weekStart"),o.optString("openingSong","27"),o.optString("closingSong","132"),assignments,o.optString("chairman"),o.optString("openingPrayer"),o.optString("adviser"),o.optString("audienceGroup"),closingPrayer=o.optString("closingPrayer"))
    }?.filter { it.weekStart.isNotBlank() } ?: emptyList()
    fun saveSharedDrafts(items: List<SavedSchedule>) = writeList("shared_drafts", items.map { item ->
        val assignments = JSONArray().apply { item.assignments.forEach { put(it.toJson()) } }
        JSONObject().put("week",item.week).put("reading",item.reading).put("saved",item.saved).put("weekStart",item.weekStart).put("openingSong",item.openingSong).put("closingSong",item.closingSong).put("assignments",assignments).put("chairman",item.chairman).put("openingPrayer",item.openingPrayer).put("closingPrayer",item.closingPrayer).put("adviser",item.adviser).put("audienceGroup",item.audienceGroup)
    })
    private fun <T> readList(key: String, map: (JSONObject) -> T): List<T>? {
        val raw = prefs.getString(key, null) ?: return null
        return runCatching { val a=JSONArray(raw); buildList { for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(map(it)) } } }.getOrNull()
    }
    private fun writeList(key: String, values: List<JSONObject>) { prefs.edit().putString(key,JSONArray(values).toString()).apply() }
}

private fun JSONObject.toAssignment() = Assignment(
    title=optString("title"), detail=optString("detail"), person=optString("person", optString("assignee")),
    id=optInt("id"), time=optString("time"), section=optString("section"), duration=optString("duration"),
    assistant=optString("assistant"), secondaryAssignee=optString("secondaryAssignee"), secondaryAssistant=optString("secondaryAssistant"),
    hasAssistant=optBoolean("hasAssistant", has("assistant")), hasSecondary=optBoolean("hasSecondary", has("secondaryAssignee")),
    hasSecondaryAssistant=optBoolean("hasSecondaryAssistant", has("secondaryAssistant"))
).withValidMeetingSlots()

private fun Assignment.toJson() = JSONObject().put("title",title).put("detail",detail).put("person",person).put("assignee",person).put("id",id)
    .put("time",time).put("section",section).put("duration",duration).put("assistant",assistant)
    .put("secondaryAssignee",secondaryAssignee).put("secondaryAssistant",secondaryAssistant)
    .put("hasAssistant",hasAssistant).put("hasSecondary",hasSecondary).put("hasSecondaryAssistant",hasSecondaryAssistant)

internal data class AvailableAppUpdate(val version: String, val apkUrl: String, val notes: String)

@Composable
private fun AppUpdatePrompt() {
    val context = LocalContext.current
    var update by remember { mutableStateOf<AvailableAppUpdate?>(null) }
    var downloadId by rememberSaveable { mutableStateOf<Long?>(null) }
    var downloadProgress by remember { mutableStateOf<AppUpdateDownloadProgress?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var installPermissionMissing by remember { mutableStateOf(false) }

    val updateCheckScope = rememberCoroutineScope()
    val activity = context as? MainActivity
    DisposableEffect(activity) {
        var checkJob: kotlinx.coroutines.Job? = null
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                checkJob?.cancel()
                checkJob = updateCheckScope.launch {
                    val latest = runCatching {
                        withContext(Dispatchers.IO) { AppUpdateClient.checkForUpdate(BuildConfig.VERSION_NAME) }
                    }.getOrNull()
                    if (latest != null) update = latest
                }
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            checkJob?.cancel()
            activity?.lifecycle?.removeObserver(observer)
        }
    }

    LaunchedEffect(downloadId) {
        val id = downloadId ?: return@LaunchedEffect
        while (true) {
            val state = runCatching {
                withContext(Dispatchers.IO) { AppUpdateClient.downloadProgress(context, id) }
            }.getOrNull()
            downloadProgress = state
            if (state == null || state.complete || state.failed) break
            delay(500)
        }
        if (downloadProgress?.failed == true) downloadError = context.getString(R.string.ui_the_download_failed_try_again)
    }

    update?.let { available ->
        val downloading = downloadId != null && downloadProgress?.complete != true && downloadProgress?.failed != true
        val complete = downloadProgress?.complete == true
        val progressValue = (downloadProgress?.percent ?: 0).coerceIn(0, 100) / 100f
        val notes = available.notes.lineSequence()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .take(3)
            .toList()

        SchedulerAlertDialog(
            onDismissRequest = { if (!downloading) update = null },
            icon = {
                Surface(shape = CircleShape, color = ForestContainer, modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(AppIcons.SystemUpdateAlt, contentDescription = null, tint = Forest, modifier = Modifier.size(29.dp))
                    }
                }
            },
            title = { Text(context.getString(R.string.ui_update_available), fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.48f).dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(context.getString(R.string.ui_update_version_ready, context.getString(R.string.app_name), available.version), color = Ink)
                    if (notes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(context.getString(R.string.ui_what_s_new), color = Muted, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            notes.forEach { Text("• $it", color = Muted, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    if (downloadId != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                when {
                                    complete -> context.getString(R.string.ui_ready_to_install)
                                    downloadProgress?.failed == true -> context.getString(R.string.ui_download_failed)
                                    else -> context.getString(R.string.ui_downloading_update)
                                },
                                color = if (downloadProgress?.failed == true) MaterialTheme.colorScheme.error else Forest,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            LinearProgressIndicator(
                                progress = { if (complete) 1f else progressValue },
                                modifier = Modifier.fillMaxWidth(),
                                color = Forest,
                                trackColor = ForestContainer
                            )
                            Text(
                                if (complete) "100%" else downloadProgress?.percent?.let { "$it%" } ?: context.getString(R.string.ui_preparing_download),
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (installPermissionMissing) {
                        Text(context.getString(R.string.ui_allow_installs_from_this_app_in_android_settings_then_tap_install_update_again), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    downloadError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (complete) Text(context.getString(R.string.ui_android_will_ask_you_to_confirm_the_installation), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    enabled = !downloading,
                    onClick = {
                        val activity = context as? MainActivity ?: return@Button
                        downloadError = null
                        if (complete && downloadId != null) {
                            if (AppUpdateClient.canInstallPackages(activity)) {
                                runCatching { AppUpdateClient.install(activity, downloadId!!) }
                                    .onFailure { downloadError = it.message ?: context.getString(R.string.ui_could_not_open_the_installer) }
                            } else {
                                installPermissionMissing = true
                                runCatching { AppUpdateClient.openInstallSettings(activity) }
                                    .onFailure { downloadError = it.message ?: context.getString(R.string.ui_could_not_open_android_settings) }
                            }
                        } else if (downloadProgress?.failed == true || downloadId == null) {
                            runCatching {
                                downloadId = AppUpdateClient.download(activity, available.apkUrl)
                                downloadProgress = null
                                installPermissionMissing = false
                            }.onFailure { downloadError = it.message ?: context.getString(R.string.ui_could_not_start_the_download) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Icon(AppIcons.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            downloading -> "Downloading…"
                            complete -> "Install update"
                            downloadProgress?.failed == true -> "Try again"
                            else -> "Download update"
                        }
                    )
                }
            },
            dismissButton = {
                if (!downloading) TextButton(onClick = { update = null }) { Text(stringResource(R.string.ui_later), color = Forest) }
            },
            containerColor = AppSurface
        )
    }
}

@Composable
private fun MeetingSchedulerRoot(window: android.view.Window) {
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current as MainActivity
    val appLock = activity.appLock
    var localIntroFinished by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(SPLASH_MIN_DURATION_MS); localIntroFinished = true }
    val workspaceState = rememberSaveableStateHolder()
    val store = remember(context) { LocalWorkspaceStore(context) }
    val workspacePreferences = remember(context) { context.getSharedPreferences("meeting_scheduler_workspace_choice", Context.MODE_PRIVATE) }
    var deviceMode by remember { mutableStateOf(workspacePreferences.getBoolean("local", false)) }
    fun setWorkspace(local: Boolean) {
        workspacePreferences.edit().putBoolean("local", local).apply()
        deviceMode = local
    }
    LaunchedEffect(activity.pendingSchedulePreviewId) {
        if (activity.pendingSchedulePreviewId > 0 && deviceMode) setWorkspace(false)
    }
    var themeMode by rememberSaveable { mutableStateOf(store.themeMode) }
    val darkMode = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    var paletteStyle by rememberSaveable { mutableStateOf(store.paletteStyle) }
    var appFontScale by rememberSaveable { mutableFloatStateOf(store.appFontScale) }
    val scheme = paletteStyle.colorScheme(darkMode)
    val systemDensity = LocalDensity.current
    SideEffect {
        window.statusBarColor = scheme.background.toArgb()
        window.navigationBarColor = scheme.background.toArgb()
        val lightNavigation = if (android.os.Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        window.decorView.systemUiVisibility = if (darkMode) 0 else (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or lightNavigation)
    }
    CompositionLocalProvider(LocalDensity provides Density(systemDensity.density, systemDensity.fontScale * appFontScale)) {
        MaterialTheme(colorScheme = scheme, shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ), typography = SchedulerTypography) {
            Box(Modifier.fillMaxSize()) {
                if (appLock.state.locked) {
                    AppLockScreen(appLock)
                } else if (deviceMode && !localIntroFinished) {
                    MeetingSplashScreen(onOpenLocal = null)
                } else if (deviceMode) {
                    workspaceState.SaveableStateProvider("deviceWorkspace") {
                        DeviceWorkspaceApp(
                            onOpenShared = { setWorkspace(false) },
                            themeMode = themeMode,
                            onThemeModeChange = { themeMode = it; store.themeMode = it },
                            paletteStyle = paletteStyle,
                            onPaletteStyleChange = { paletteStyle = it; store.paletteStyle = it },
                            fontScale = appFontScale,
                            onFontScaleChange = { appFontScale = it.coerceIn(0.85f, 1.35f); store.appFontScale = appFontScale },
                            appLock = appLock
                        )
                    }
                } else {
                    workspaceState.SaveableStateProvider("workspace") {
                        MeetingSchedulerApp(
                            themeMode = themeMode,
                            onThemeModeChange = { themeMode = it; store.themeMode = it },
                            paletteStyle = paletteStyle,
                            onPaletteStyleChange = { paletteStyle = it; store.paletteStyle = it },
                            profileStore = store,
                            fontScale = appFontScale,
                            onFontScaleChange = { appFontScale = it.coerceIn(0.85f, 1.35f); store.appFontScale = appFontScale },
                            appLock = appLock,
                            onOpenLocal = { setWorkspace(true) }
                        )
                    }
                }
                if (!appLock.state.locked) AppUpdatePrompt()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MeetingSchedulerApp(themeMode: AppThemeMode, onThemeModeChange: (AppThemeMode) -> Unit, paletteStyle: AppPaletteStyle, onPaletteStyleChange: (AppPaletteStyle) -> Unit, profileStore: LocalWorkspaceStore, fontScale: Float, onFontScaleChange: (Float) -> Unit, appLock: AppLockController, onOpenLocal: () -> Unit) {
    val context = LocalContext.current
    val api = remember(context) { SchedulerApi(context) }
    val authScope = rememberCoroutineScope()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) MeetingPushNotifications.syncToken(context, api)
    }
    var signedIn by remember { mutableStateOf(false) }
    var authReady by remember { mutableStateOf(false) }
    var loginBusy by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var passwordChangeRequired by rememberSaveable { mutableStateOf(false) }
    var splashFinished by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(SPLASH_MIN_DURATION_MS); splashFinished = true }
    var identityName by rememberSaveable { mutableStateOf("") }
    var identityUsername by rememberSaveable { mutableStateOf("") }
    var identityRole by rememberSaveable { mutableStateOf("") }
    var identityToolAccess by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var profilePhotoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var profilePhotoDataUrl by remember { mutableStateOf("") }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var profileSheetOpen by rememberSaveable { mutableStateOf(false) }
    var workspacePickerOpen by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }
    var workbookStatus by rememberSaveable { mutableStateOf(context.getString(R.string.ui_waiting_for_the_selected_meeting_week)) }
    var workbookBusy by remember { mutableStateOf(false) }
    var pendingWorkbook by remember(identityUsername) { mutableStateOf<WorkbookImport?>(null) }
    var pendingWorkbookWeek by remember(identityUsername) { mutableStateOf("") }
    var workbookCaptureLog by remember { mutableStateOf(listOf("READY · waiting for the selected meeting week")) }
    var cloudStatus by rememberSaveable { mutableStateOf(context.getString(R.string.ui_connected_to_shared_workspace)) }
    var cloudSaveBusy by remember { mutableStateOf(false) }
    var cloudSaveFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var participantAdmin by remember(identityUsername) { mutableStateOf(false) }
    var participantCanEdit by remember(identityUsername) { mutableStateOf(false) }
    var showNotificationPermissionPrompt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(signedIn, identityUsername, splashFinished) {
        if (!signedIn || identityUsername.isBlank() || !splashFinished) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val permissionPrefs = context.getSharedPreferences("meeting_notification_permission", Context.MODE_PRIVATE)
            if (!permissionPrefs.getBoolean("asked", false)) showNotificationPermissionPrompt = true
        } else {
            MeetingPushNotifications.syncToken(context, api)
        }
    }
    LaunchedEffect(api) {
        if (!api.hasStoredSession()) {
            authReady = true
            return@LaunchedEffect
        }
        runCatching { api.currentUser() }.onSuccess {
            identityName = profileStore.profileName(it.username, it.name); identityUsername = it.username
            profilePhotoPath = profileStore.profilePhoto(it.username); profilePhotoDataUrl = it.photoDataUrl; identityRole = it.role; identityToolAccess = it.toolAccess
            if (it.mustChangePassword) passwordChangeRequired = true else signedIn = true
        }
        authReady = true
    }
    if (showNotificationPermissionPrompt) {
        SchedulerAlertDialog(
            onDismissRequest = {
                showNotificationPermissionPrompt = false
                context.getSharedPreferences("meeting_notification_permission", Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply()
            },
            title = { Text("Get assignment notifications") },
            text = { Text("We can notify you when a newly saved cloud schedule includes an assignment for you.") },
            confirmButton = {
                TextButton(onClick = {
                    showNotificationPermissionPrompt = false
                    context.getSharedPreferences("meeting_notification_permission", Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNotificationPermissionPrompt = false
                    context.getSharedPreferences("meeting_notification_permission", Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply()
                }) { Text("Not now") }
            }
        )
    }
    if (!splashFinished || !authReady) {
        MeetingSplashScreen(onOpenLocal = onOpenLocal.takeIf { !authReady })
        return
    }
    if (!signedIn) {
        LoginScreen(
            busy = loginBusy, error = loginError, mustChangePassword = passwordChangeRequired,
            onOpenLocal = onOpenLocal,
            onRequestAccess = { name, username, note -> api.requestAccess(name, username, note); Unit },
            onChangePassword = { currentPassword, newPassword ->
                authScope.launch {
                    loginBusy = true; loginError = null
                    runCatching { api.changePassword(currentPassword, newPassword) }
                        .onSuccess { passwordChangeRequired = false; signedIn = true }
                        .onFailure { loginError = it.message ?: "Could not change your password." }
                    loginBusy = false
                }
            },
            onLogin = { username, password ->
                authScope.launch {
                    loginBusy = true; loginError = null
                    runCatching { api.login(username, password) }
                        .onSuccess {
                            identityName = profileStore.profileName(it.username, it.name); identityUsername = it.username
                            profilePhotoPath = profileStore.profilePhoto(it.username); profilePhotoDataUrl = it.photoDataUrl; identityRole = it.role; identityToolAccess = it.toolAccess
                            if (it.mustChangePassword) passwordChangeRequired = true else signedIn = true
                        }
                        .onFailure { loginError = it.message ?: "Could not sign in." }
                    loginBusy = false
                }
            }
        )
        return
    }

    key(identityUsername) {
    val accountScope = rememberCoroutineScope()
    val store = remember(identityUsername) { LocalWorkspaceStore(context, identityUsername.lowercase(Locale.ROOT)) }
    var returnPages by rememberSaveable(identityUsername) { mutableStateOf(arrayListOf<String>()) }
    var current by rememberSaveable { mutableStateOf(Screen.HOME) }
    val officialPreviewWebView = remember { mutableStateOf<WebView?>(null) }
    suspend fun refreshNavigationAccess() {
        runCatching { api.currentUser() }
            .onSuccess { profilePhotoDataUrl = it.photoDataUrl; identityToolAccess = it.toolAccess; identityRole = it.role }
    }
    LaunchedEffect(current, profileSheetOpen) {
        if (current == Screen.ACCOUNTS || profileSheetOpen) refreshNavigationAccess()
    }
    val currentWorkbookWeekStart = remember {
        LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    }
    var weekStart by rememberSaveable {
        mutableStateOf(store.workbookWeekStart(currentWorkbookWeekStart.toString()))
    }
    var bible by rememberSaveable { mutableStateOf(store.detail("bible", "Jeremias 31")) }
    var openingSong by rememberSaveable { mutableStateOf(store.detail("opening", "27")) }
    var closingSong by rememberSaveable { mutableStateOf(store.detail("closing", "132")) }
    var workbook by rememberSaveable { mutableStateOf(store.detail("workbook", "https://www.jw.org/finder?srcid=jwlshare&wtlocale=TG&prefer=lang&docid=202026249")) }
    var datePicker by remember { mutableStateOf(false) }
    var chairman by rememberSaveable { mutableStateOf(store.detail("chairman", "")) }
    var openingPrayer by rememberSaveable { mutableStateOf(store.detail("opening_prayer", "")) }
    var closingPrayer by rememberSaveable { mutableStateOf(store.detail("closing_prayer", "")) }
    var adviser by rememberSaveable { mutableStateOf(store.detail("adviser", "")) }
    var audienceGroup by rememberSaveable { mutableStateOf(store.detail("audience_group", "")) }
    val participants = remember(store) { mutableStateListOf<Participant>().apply { addAll(store.loadParticipants()) } }
    val storedAssignments = remember(store) { store.loadAssignments() }
    val parts = remember(store) {
        mutableStateListOf<Assignment>().apply { addAll(deduplicateAssignmentParticipants(storedAssignments)) }
    }
    LaunchedEffect(storedAssignments) {
        val unique = deduplicateAssignmentParticipants(storedAssignments)
        if (unique != storedAssignments) store.saveAssignments(unique)
    }
    val history = remember(store) { mutableStateListOf<SavedSchedule>().apply { addAll(store.loadHistory()) } }
    var participantsLoaded by remember { mutableStateOf(false) }
    var participantsBusy by remember { mutableStateOf(false) }
    var participantsLoadError by remember { mutableStateOf<String?>(null) }
    var rotationStats by remember { mutableStateOf<Map<Int, ParticipantRotation>>(emptyMap()) }
    var rotationBusy by remember { mutableStateOf(false) }
    var rotationError by remember { mutableStateOf<String?>(null) }
    var remoteRows by remember { mutableStateOf<List<RemoteSchedule>>(emptyList()) }
    var homeSchedules by remember { mutableStateOf<List<RemoteSchedule>>(emptyList()) }
    var homeLoaded by remember { mutableStateOf(false) }
    var homeBusy by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var schedulePreviewHtml by remember { mutableStateOf<String?>(null) }
    var schedulePreviewRequest by remember { mutableIntStateOf(0) }
    var schedulePreviewWeek by remember { mutableStateOf<String?>(null) }
    var sharedDraftWeek by remember { mutableStateOf(store.detail("active_draft_week", "")) }
    val sharedDrafts = remember(store) { mutableStateListOf<SavedSchedule>().apply { addAll(store.loadSharedDrafts()) } }
    var sharedCloudBaseline by remember {
        mutableStateOf(runCatching { JSONObject(store.detail("cloud_draft_baseline", "")) }.getOrNull())
    }
    val initialCloudSnapshot = remember(weekStart, sharedCloudBaseline) {
        runCatching {
            sharedCloudBaseline?.getJSONObject("schedule")?.toLocalSchedule()?.takeIf { it.weekStart == weekStart }
        }.getOrNull()
    }
    var editingRemoteId by rememberSaveable {
        mutableIntStateOf(if (initialCloudSnapshot != null) sharedCloudBaseline?.optInt("id") ?: 0 else 0)
    }
    var originalCloudUpdatedAt by rememberSaveable {
        mutableStateOf(if (initialCloudSnapshot != null) sharedCloudBaseline?.optString("updatedAt").orEmpty() else "")
    }
    var cloudSaveReviewVisible by remember { mutableStateOf(false) }
    var cloudConflictVisible by remember { mutableStateOf(false) }
    var originalCloudAssignments by remember {
        mutableStateOf(initialCloudSnapshot?.let {
            scheduleAssignmentValues(it.assignments, it.chairman, it.openingPrayer, it.adviser, it.audienceGroup)
        }.orEmpty())
    }
    var remoteScheduleLoadedWeek by rememberSaveable { mutableStateOf("") }
    var weekLoadNonce by remember { mutableIntStateOf(0) }
    var workbookRefreshRequested by remember { mutableStateOf(false) }
    var historyLoaded by remember { mutableStateOf(false) }
    var historyBusy by remember { mutableStateOf(false) }
    var historyLoadingMore by remember { mutableStateOf(false) }
    var historyHasMore by remember { mutableStateOf(false) }
    var historyNextOffset by remember { mutableIntStateOf(0) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var historyReloadTick by remember { mutableIntStateOf(0) }
    var remoteAccounts by remember { mutableStateOf<List<RemoteAccount>>(emptyList()) }
    var accountLinkParticipants by remember { mutableStateOf<List<AccountLinkParticipant>>(emptyList()) }
    var accountsLoaded by remember { mutableStateOf(false) }
    var accountsBusy by remember { mutableStateOf(false) }
    var accountsError by remember { mutableStateOf<String?>(null) }
    var testNotificationBusy by remember { mutableStateOf(false) }
    var testNotificationFeedback by remember { mutableStateOf<NotificationFeedback?>(null) }
    var accountReloadTick by remember { mutableIntStateOf(0) }
    var accountPhotoTarget by remember { mutableStateOf<RemoteAccount?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var shareSuccessType by rememberSaveable { mutableStateOf<String?>(null) }
    var exportBusyType by remember { mutableStateOf<String?>(null) }
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val prefs = context.getSharedPreferences(SHARE_RESULT_PREFS, Context.MODE_PRIVATE)
        val pending = prefs.getString("pending_type", null)
        val selected = prefs.getString("selected_type", null)
        if (pending != null && pending == selected) shareSuccessType = pending
        prefs.edit().remove("pending_type").remove("selected_type").apply()
    }
    fun launchScheduleShare(intent: Intent, type: String, chooserTitle: String) {
        val prefs = context.getSharedPreferences(SHARE_RESULT_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString("pending_type", type).remove("selected_type").apply()
        val callback = Intent(context, ShareTargetChosenReceiver::class.java)
            .setAction(SHARE_CHOSEN_ACTION)
            .putExtra("share_type", type)
        val requestCode = when (type) { "png" -> 451; "slips_image" -> 454; else -> 452 }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            callback,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val chooser = Intent.createChooser(intent, chooserTitle, pendingIntent.intentSender)
        runCatching { shareLauncher.launch(chooser) }.onSuccess {
            exportBusyType = null
        }.onFailure {
            prefs.edit().remove("pending_type").remove("selected_type").apply()
            exportBusyType = null
            toastMessage = "Could not open the share menu: ${it.message ?: "try again"}"
        }
    }
    var accessNoticeOpen by rememberSaveable { mutableStateOf(false) }
    val week = remember(weekStart, currentWorkbookWeekStart) {
        runCatching { LocalDate.parse(weekStart) }.getOrDefault(currentWorkbookWeekStart)
    }
    val weekLabel = remember(week) { week.format(DateTimeFormatter.ofPattern("MMM d")) + " – " + week.plusDays(6).format(DateTimeFormatter.ofPattern("MMM d, yyyy")) }
    fun canAccess(screen: Screen): Boolean =
        canAccessSharedScreen(screen, signedIn, identityRole, identityToolAccess)
    fun canEdit(screen: Screen): Boolean = canEditSharedScreen(screen, identityRole, identityToolAccess)
    fun navigateTo(screen: Screen) {
        if (canAccess(screen)) {
            if (current != screen) {
                returnPages = workflowHistoryOnNavigate(current, screen, returnPages)
                current = screen
            }
        }
        else {
            accessNoticeOpen = true
        }
    }

    LaunchedEffect(signedIn, identityToolAccess, identityRole) {
        if (signedIn && !canAccess(current)) current = Screen.values().firstOrNull { canAccess(it) } ?: Screen.HOME
    }

    LaunchedEffect(current, signedIn, homeLoaded) {
        if (current == Screen.HOME && signedIn && !homeLoaded && !homeBusy) {
            homeBusy = true
            homeError = null
            runCatching { api.schedules() }
                .onSuccess { homeSchedules = it; homeLoaded = true }
                .onFailure { homeError = it.message ?: context.getString(R.string.ui_could_not_load_upcoming_meetings); homeLoaded = true }
            homeBusy = false
        }
    }

    LaunchedEffect(weekStart, signedIn, participantsLoaded) {
        if (signedIn && participantsLoaded) {
            rotationBusy = true
            rotationError = null
            runCatching { api.participantRotation(weekStart) }
                .onSuccess { stats -> rotationStats = stats.associateBy { it.memberId } }
                .onFailure { error ->
                    rotationStats = emptyMap()
                    rotationError = error.message ?: context.getString(R.string.ui_could_not_load_participant_rotation)
                }
            rotationBusy = false
        } else {
            rotationStats = emptyMap()
            rotationBusy = false
            rotationError = null
        }
    }

    LaunchedEffect(signedIn, participantsLoaded, current) {
        val participantDataNeeded = current == Screen.PARTICIPANTS || current == Screen.ASSIGNMENTS || current == Screen.DETAILS
        if(signedIn && participantDataNeeded && !participantsLoaded && !participantsBusy && (canAccess(Screen.PARTICIPANTS) || canAccess(Screen.ASSIGNMENTS))) {
            participantsBusy=true
            participantsLoadError=null
            runCatching { api.members(includeInactive=true) }.onSuccess { response ->
                participantAdmin=response.optBoolean("isAdmin",participantAdmin); participantCanEdit=response.optBoolean("canManageRoles",participantCanEdit)
                val rows=response.getJSONArray("members"); participants.clear()
                for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { participants.add(it.toSharedParticipant()) }
                store.saveParticipants(participants.toList()); participantsLoaded=true; participantsLoadError=null; cloudStatus="Nakuha ang participants mula sa website"
            }.onFailure { participantsLoadError=it.message ?: context.getString(R.string.ui_check_your_connection_and_try_again); cloudStatus="Could not load participants: ${it.message ?: "server error"}"; participantsLoaded=true }
            participantsBusy=false
        }
    }

    fun saveSchedule() {
        val saved = SavedSchedule(weekLabel, bible, LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d, yyyy")), weekStart, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, closingPrayer = closingPrayer)
        history.removeAll { it.weekStart == weekStart }
        history.add(0, saved)
        store.saveHistory(history.toList())
        store.saveDetails(weekStart, bible, openingSong, closingSong, workbook)
        store.saveAssignments(parts.toList())
        toastMessage = context.getString(R.string.ui_saved_to_device)
    }
    fun setMeetingRoles(draft: SavedSchedule) {
        chairman = draft.chairman
        openingPrayer = draft.openingPrayer
        closingPrayer = draft.closingPrayer
        adviser = draft.adviser
        audienceGroup = draft.audienceGroup
        store.setDetail("chairman", chairman)
        store.setDetail("opening_prayer", openingPrayer)
        store.setDetail("closing_prayer", closingPrayer)
        store.setDetail("adviser", adviser)
        store.setDetail("audience_group", audienceGroup)
    }
    fun currentSharedDraft() = SavedSchedule(
        weekLabel, bible, "", weekStart, openingSong, closingSong, parts.toList(),
        chairman, openingPrayer, adviser, audienceGroup, closingPrayer = closingPrayer
    )
    fun rememberDraftWeek(value: String) {
        sharedDraftWeek = value
        store.setDetail("active_draft_week", value)
    }
    fun upsertSharedDraft(draft: SavedSchedule = currentSharedDraft()) {
        if (draft.weekStart.isBlank()) return
        val stamped = draft.copy(saved = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
        sharedDrafts.removeAll { it.weekStart == stamped.weekStart }
        sharedDrafts.add(0, stamped)
        store.saveSharedDrafts(sharedDrafts.toList())
        rememberDraftWeek(stamped.weekStart)
    }
    fun rememberCloudBaseline(draft: SavedSchedule, id: Int, updatedAt: String) {
        val snapshot = JSONObject().put("id", id).put("updatedAt", updatedAt).put("schedule", draft.toLocalJson())
        sharedCloudBaseline = snapshot
        store.setDetail("cloud_draft_baseline", snapshot.toString())
        rememberDraftWeek(draft.weekStart)
    }
    fun hasSharedDraft(): Boolean {
        val draft = currentSharedDraft()
        if (draft.assignments.isEmpty() || sharedDraftWeek != draft.weekStart) return false
        return initialCloudSnapshot?.copy(week = draft.week) != draft
    }
    fun saveToCloud() {
        if (!signedIn || identityRole != "admin") {
            toastMessage = "Admin account lang ang puwedeng mag-save sa cloud"
            return
        }
        if (cloudSaveBusy || cloudSaveReviewVisible) return
        cloudSaveFeedback = null
        cloudSaveReviewVisible = true
    }
    fun confirmSaveToCloud() {
        if (!signedIn || identityRole != "admin" || cloudSaveBusy) return
        cloudSaveReviewVisible = false
        val submittedDraft = currentSharedDraft()
        val submittedWorkbook = workbook
        val submittedRemoteId = editingRemoteId
        val submittedUpdatedAt = originalCloudUpdatedAt
        accountScope.launch {
        cloudSaveBusy = true
        cloudSaveFeedback = null
        cloudStatus = "Saving to Shared Workspace…"
        runCatching {
            api.saveSchedule(
                submittedDraft.week, submittedDraft.weekStart, submittedDraft.reading,
                submittedDraft.openingSong, submittedDraft.closingSong, submittedDraft.assignments.map { it.toJson() },
                submittedDraft.chairman, submittedDraft.openingPrayer, submittedDraft.adviser, submittedDraft.audienceGroup,
                submittedWorkbook, submittedRemoteId, submittedUpdatedAt, submittedDraft.closingPrayer
            )
        }
            .onSuccess { result ->
                val historySaved = result.optBoolean("historySaved", true)
                homeLoaded = false
                cloudStatus = if (historySaved) "Schedule saved to Shared Workspace." else "Schedule saved to Shared Workspace. Assignment history could not be updated."
                cloudSaveFeedback = cloudStatus to historySaved
                toastMessage = cloudStatus
                historyLoaded=false
                val saved = result.getJSONObject("schedule")
                val savedId = saved.getInt("id")
                val savedUpdatedAt = saved.optString("updatedAt")
                if (weekStart == submittedDraft.weekStart) {
                    originalCloudAssignments = scheduleAssignmentValues(submittedDraft.assignments, submittedDraft.chairman, submittedDraft.openingPrayer, submittedDraft.adviser, submittedDraft.audienceGroup)
                    editingRemoteId = savedId
                    originalCloudUpdatedAt = savedUpdatedAt
                    rememberCloudBaseline(submittedDraft, savedId, savedUpdatedAt)
                }
                sharedDrafts.removeAll { it.weekStart == submittedDraft.weekStart }
                store.saveSharedDrafts(sharedDrafts.toList())
            }
            .onFailure {
                cloudStatus = "Could not save: ${it.message ?: "server error"}"
                cloudSaveFeedback = cloudStatus to false
                toastMessage = cloudStatus
                if (it.message?.startsWith("SCHEDULE_CONFLICT:") == true) cloudConflictVisible = true
            }
        cloudSaveBusy = false
        }
    }
    fun persistDetails() = store.saveDetails(weekStart, bible, openingSong, closingSong, workbook)
    fun loadSharedDraft(draft: SavedSchedule, sourceUrl: String) {
        weekStart = draft.weekStart
        bible = draft.reading
        openingSong = draft.openingSong
        closingSong = draft.closingSong
        workbook = sourceUrl
        setMeetingRoles(draft)
        parts.clear()
        parts.addAll(deduplicateAssignmentParticipants(draft.assignments))
        persistDetails()
        store.saveAssignments(parts.toList())
    }
    fun deleteSharedDraft() {
        if (!canEdit(Screen.DETAILS) || !hasSharedDraft() || cloudSaveBusy) return
        val baseline = initialCloudSnapshot
        pendingWorkbook = null
        pendingWorkbookWeek = ""
        workbookRefreshRequested = false
        workbookBusy = false
        workbookCaptureLog = emptyList()
        store.removeDetail("workbook_draft_$weekStart")
        if (baseline != null) {
            loadSharedDraft(baseline, workbook)
            rememberDraftWeek(weekStart)
            workbookStatus = context.getString(R.string.ui_saved_cloud_schedule_loaded)
        } else {
            val date = LocalDate.parse(weekStart)
            loadSharedDraft(blankLocalSchedule(date), "")
            editingRemoteId = 0
            originalCloudAssignments = emptyList()
            originalCloudUpdatedAt = ""
            sharedCloudBaseline = null
            store.removeDetail("cloud_draft_baseline")
            rememberDraftWeek("")
            store.setDetail("discarded_workbook_draft_$weekStart", "true")
            workbookStatus = "Draft deleted. Capture the workbook to start again."
        }
        remoteScheduleLoadedWeek = weekStart
        weekLoadNonce++
        toastMessage = "Draft deleted."
    }
    fun removeSharedDraftByWeek(targetWeekStart: String) {
        if (sharedDrafts.removeAll { it.weekStart == targetWeekStart }) {
            store.saveSharedDrafts(sharedDrafts.toList())
        }
        if (targetWeekStart == weekStart && hasSharedDraft()) {
            deleteSharedDraft()
        } else if (sharedDraftWeek == targetWeekStart) {
            rememberDraftWeek(sharedDrafts.firstOrNull()?.weekStart ?: "")
        }
    }
    fun selectWorkbookWeek(selectedWeek: LocalDate) {
        val selected = selectedWeek.toString()
        if (selected == weekStart || !canEdit(Screen.DETAILS)) return
        if (hasSharedDraft()) {
            val archived = JSONObject().put("draft", currentSharedDraft().toLocalJson())
                .put("sourceUrl", workbook)
            if (sharedCloudBaseline?.optJSONObject("schedule")?.optString("weekStart") == weekStart) {
                archived.put("baseline", sharedCloudBaseline)
            }
            store.setDetail("workbook_draft_$weekStart", archived.toString())
        }
        pendingWorkbook = null
        pendingWorkbookWeek = ""
        workbookRefreshRequested = false
        remoteScheduleLoadedWeek = ""
        editingRemoteId = 0
        originalCloudAssignments = emptyList()
        originalCloudUpdatedAt = ""
        sharedCloudBaseline = null
        store.removeDetail("cloud_draft_baseline")
        rememberDraftWeek("")
        workbookBusy = true
        workbookStatus = "Loading the selected week…"
        workbookCaptureLog = emptyList()
        store.removeDetail("discarded_workbook_draft_$selected")
        val archiveKey = "workbook_draft_$selected"
        val archived = runCatching { JSONObject(store.detail(archiveKey, "")) }.getOrNull()
        val draft = runCatching { archived?.getJSONObject("draft")?.toLocalSchedule() }
            .getOrNull()?.takeIf { it.weekStart == selected }
        if (draft != null) {
            loadSharedDraft(draft, archived?.optString("sourceUrl").orEmpty())
            archived?.optJSONObject("baseline")?.let { baseline ->
                sharedCloudBaseline = baseline
                store.setDetail("cloud_draft_baseline", baseline.toString())
                editingRemoteId = baseline.optInt("id")
                originalCloudUpdatedAt = baseline.optString("updatedAt")
                originalCloudAssignments = baseline.getJSONObject("schedule").toLocalSchedule().let {
                    scheduleAssignmentValues(it.assignments, it.chairman, it.openingPrayer, it.adviser, it.audienceGroup)
                }
            }
            rememberDraftWeek(selected)
            store.removeDetail(archiveKey)
        } else {
            loadSharedDraft(blankLocalSchedule(selectedWeek), "")
        }
        weekLoadNonce++
    }
    fun capturedSharedDraft(result: WorkbookImport, previous: SavedSchedule) = SavedSchedule(
        previous.week, result.meta.optString("reading", previous.reading), "", previous.weekStart,
        result.meta.optString("openingSong", previous.openingSong),
        result.meta.optString("closingSong", previous.closingSong),
        result.parts.map { it.toAssignment() }
    )
    fun applySharedWorkbook(result: WorkbookImport, review: WorkbookReapply) {
        loadSharedDraft(review.draft, result.link)
        store.removeDetail("discarded_workbook_draft_$weekStart")
        rememberDraftWeek(weekStart)
        workbookStatus = "✓ ${result.parts.size} meeting parts imported from JW.ORG"
        remoteScheduleLoadedWeek = weekStart
        workbookCaptureLog = (workbookCaptureLog + "DONE · program applied").takeLast(7)
    }
    fun requestWorkbookRefresh() {
        if (workbookBusy || !canEdit(Screen.DETAILS)) return
        workbookRefreshRequested = remoteScheduleLoadedWeek == weekStart
        workbookBusy = true
        workbookStatus = "Loading the selected week…"
        weekLoadNonce++
    }
    suspend fun applyRemoteSchedule(
        remote: RemoteSchedule,
        openInWorkbook: Boolean = false,
        expectedWeek: LocalDate? = null,
        requestNonce: Int = weekLoadNonce
    ) {
        val row = api.schedule(remote.id)
        val meta = row.optJSONObject("meta") ?: JSONObject()
        val raw = row.optJSONArray("parts") ?: JSONArray()
        val savedWeek = meta.optString("weekStart").ifBlank { remoteScheduleStartDate(remote)?.toString() ?: weekStart }
        if (expectedWeek != null) check(savedWeek == expectedWeek.toString()) { "The saved schedule belongs to a different week." }
        kotlin.coroutines.coroutineContext.ensureActive()
        if (weekLoadNonce != requestNonce || (expectedWeek != null && weekStart != expectedWeek.toString())) return
        val label = remote.weekLabel
        val draft = SavedSchedule(
            label, meta.optString("reading", remote.reading), "", savedWeek,
            meta.optString("openingSong"), meta.optString("closingSong"),
            (0 until raw.length()).mapNotNull { raw.optJSONObject(it)?.toAssignment() },
            meta.optString("chairman"), meta.optString("openingPrayer"),
            meta.optString("adviser"), meta.optString("audienceGroup")
        )
        pendingWorkbook = null
        loadSharedDraft(draft, row.optString("sourceUrl"))
        remoteScheduleLoadedWeek = savedWeek
        originalCloudAssignments = scheduleAssignmentValues(parts.toList(), chairman, openingPrayer, adviser, audienceGroup)
        originalCloudUpdatedAt = row.optString("updatedAt")
        editingRemoteId = remote.id
        // Keep the same date label as the active draft for baseline comparisons.
        rememberCloudBaseline(currentSharedDraft().copy(week = label), remote.id, originalCloudUpdatedAt)
        workbookStatus = context.getString(R.string.ui_saved_cloud_schedule_loaded)
        if (openInWorkbook) {
            weekLoadNonce++
            navigateTo(Screen.DETAILS)
        }
    }
    val canCaptureWorkbook = canEdit(Screen.DETAILS)
    val canViewWorkbook = canAccess(Screen.DETAILS)
    LaunchedEffect(weekStart, signedIn, weekLoadNonce, canCaptureWorkbook, canViewWorkbook) {
        val nonce = weekLoadNonce
        val requestedWeek = weekStart
        val refresh = workbookRefreshRequested
        workbookRefreshRequested = false
        fun isCurrent() = weekStart == requestedWeek && weekLoadNonce == nonce
        try {
            if (!signedIn || !canViewWorkbook) return@LaunchedEffect
            if (!refresh && remoteScheduleLoadedWeek == requestedWeek) return@LaunchedEffect
            if (!refresh && hasSharedDraft() && canCaptureWorkbook) {
                remoteScheduleLoadedWeek = requestedWeek
                workbookStatus = "Your draft is available on this device."
                return@LaunchedEffect
            }
            workbookBusy = true
            workbookCaptureLog = emptyList()
            if (!refresh) {
                workbookStatus = "Checking for a saved schedule…"
                val selectedDate = LocalDate.parse(requestedWeek)
                val saved = findSharedScheduleForWeek(api, selectedDate)
                if (!isCurrent()) return@LaunchedEffect
                if (saved != null) {
                    applyRemoteSchedule(saved, expectedWeek = selectedDate, requestNonce = nonce)
                    return@LaunchedEffect
                }
                // Unmarked legacy state may still contain the previous week's assignments.
                if (sharedDraftWeek != requestedWeek) loadSharedDraft(blankLocalSchedule(selectedDate), "")
                if (!canCaptureWorkbook) {
                    workbookStatus = "No saved schedule for this week."
                    return@LaunchedEffect
                }
            }
            if (!refresh && store.detail("discarded_workbook_draft_$requestedWeek", "") == "true") {
                remoteScheduleLoadedWeek = requestedWeek
                workbookStatus = "Draft deleted. Capture the workbook to start again."
                return@LaunchedEffect
            }
            if (!canCaptureWorkbook) return@LaunchedEffect
            workbookStatus = "Loading the selected workbook…"
            workbookCaptureLog = listOf("INIT · preparing workbook capture")
            val result = api.importForWeek(requestedWeek) { step ->
                withContext(Dispatchers.Main.immediate) {
                    if (isCurrent()) workbookCaptureLog = (workbookCaptureLog + step).takeLast(7)
                }
            }
            if (!isCurrent()) return@LaunchedEffect
            val previous = currentSharedDraft()
            val review = capturedSharedDraft(result, previous).applyLocalWorkbookTo(previous, retime = false)
            if (review.dropped > 0) {
                pendingWorkbook = result
                pendingWorkbookWeek = requestedWeek
                workbookStatus = "Capture ready. Review the changes before applying."
            } else {
                applySharedWorkbook(result, review)
            }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            if (isCurrent()) {
                val message = error.message ?: "Could not load this week. Check your connection and try again."
                workbookCaptureLog = (workbookCaptureLog + "ERROR · $message").takeLast(7)
                workbookStatus = message
            }
        } finally {
            if (isCurrent()) workbookBusy = false
        }
    }
    fun saveDraft() {
        rememberDraftWeek(weekStart)
        persistDetails()
        store.saveAssignments(parts.toList())
        store.saveParticipants(participants.toList())
        toastMessage = context.getString(R.string.ui_draft_saved_to_device)
    }
    fun printSchedule() {
        val html = buildOfficialScheduleHtml(context, weekStart, bible, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, closingPrayer = closingPrayer)
        val web = WebView(context)
        web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean = true
            override fun onPageFinished(view: WebView, url: String?) {
                val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                manager.print("Meeting schedule", view.createPrintDocumentAdapter("Meeting schedule"), android.print.PrintAttributes.Builder().build())
            }
        }
        web.loadDataWithBaseURL("file:///android_asset/", html, "text/HTML", "UTF-8", null)
    }
    fun shareAssignmentSlipsImages(selectedSlips: List<AssignmentSlip>? = null) {
        if (exportBusyType != null) return
        val date = runCatching { LocalDate.parse(weekStart).plusDays(3) }.getOrNull() ?: return
        val slips = selectedSlips ?: buildAssignmentSlips(date, parts, chairman, openingPrayer, adviser, closingPrayer)
        if (slips.isEmpty()) { toastMessage = "Magtalaga muna ng participant para sa assignment slips."; return }
        val exportWeek = weekStart
        val exportLabel = weekLabel
        exportBusyType = "slips_image"
        accountScope.launch {
            runCatching { assignmentSlipsShareIntent(context, slips, exportWeek, exportLabel) }
                .onSuccess { intent -> launchScheduleShare(intent, "slips_image", "Share assignment slips images") }
                .onFailure { exportBusyType = null; toastMessage = "Could not create assignment slip images: ${it.message ?: "try again"}" }
        }
    }
    fun shareSchedulePng() {
        if (exportBusyType != null) return
        exportBusyType = "png"
        renderSchedulePng(
            context,
            buildOfficialScheduleHtml(context, weekStart, bible, openingSong, closingSong, parts.toList(),
                chairman, openingPrayer, adviser, audienceGroup, exportMode = true, closingPrayer = closingPrayer),
            onSuccess = { intent -> launchScheduleShare(intent, "png", "Share schedule image") },
            onFailure = { error -> exportBusyType = null; toastMessage = error }
        )
    }
    fun openSaved(item: SavedSchedule) {
        editingRemoteId = 0; originalCloudAssignments = emptyList(); originalCloudUpdatedAt = ""
        if (item.weekStart.isNotBlank()) weekStart = item.weekStart
        bible = item.reading; openingSong = item.openingSong; closingSong = item.closingSong
        chairman=item.chairman; openingPrayer=item.openingPrayer; adviser=item.adviser; audienceGroup=item.audienceGroup
        if (item.assignments.isNotEmpty()) { val unique=deduplicateAssignmentParticipants(item.assignments); parts.clear(); parts.addAll(unique); store.saveAssignments(unique) }
        remoteScheduleLoadedWeek = weekStart
        rememberDraftWeek(weekStart)
        persistDetails(); navigateTo(Screen.DETAILS); toastMessage = context.getString(R.string.ui_saved_schedule_opened)
    }
    fun duplicateSaved(item: SavedSchedule) {
        editingRemoteId = 0; originalCloudAssignments = emptyList(); originalCloudUpdatedAt = ""
        val sourceDate = runCatching { LocalDate.parse(item.weekStart) }.getOrDefault(week.plusDays(-7))
        weekStart = sourceDate.plusWeeks(1).toString()
        bible = item.reading; openingSong = item.openingSong; closingSong = item.closingSong
        chairman=item.chairman; openingPrayer=item.openingPrayer; adviser=item.adviser; audienceGroup=item.audienceGroup
        if (item.assignments.isNotEmpty()) { val unique=deduplicateAssignmentParticipants(item.assignments); parts.clear(); parts.addAll(unique); store.saveAssignments(unique) }
        remoteScheduleLoadedWeek = weekStart
        rememberDraftWeek(weekStart)
        persistDetails(); navigateTo(Screen.DETAILS); toastMessage = "Naduplicate para sa susunod na linggo"
    }
    fun editRemoteSchedule(remote: RemoteSchedule) {
        accountScope.launch {
            runCatching { applyRemoteSchedule(remote, openInWorkbook = true) }
                .onFailure { toastMessage = it.message ?: context.getString(R.string.ui_could_not_open_the_schedule) }
        }
    }

    fun closeSchedulePreview() {
        schedulePreviewRequest++
        schedulePreviewWeek = null
        schedulePreviewHtml = null
    }

    fun openSavedSchedulePreview(remote: RemoteSchedule) {
        val request = ++schedulePreviewRequest
        schedulePreviewWeek = remote.weekLabel
        schedulePreviewHtml = null
        accountScope.launch {
            runCatching {
                val saved = api.schedule(remote.id)
                if (request != schedulePreviewRequest) return@launch
                val meta = saved.optJSONObject("meta") ?: JSONObject()
                schedulePreviewWeek = meta.optString("date").ifBlank { remote.weekLabel.ifBlank { "Schedule preview" } }
                val rawParts = saved.optJSONArray("parts") ?: JSONArray()
                val assignments = (0 until rawParts.length()).mapNotNull { rawParts.optJSONObject(it)?.toAssignment() }
                val start = meta.optString("weekStart").ifBlank { scheduleStartDate(meta.optString("date").ifBlank { remote.weekLabel }, remote.updatedAt)?.toString() ?: LocalDate.now().toString() }
                buildOfficialScheduleHtml(
                    context, start,
                    meta.optString("reading", remote.reading),
                    meta.optString("openingSong", "27"),
                    meta.optString("closingSong", "132"),
                    assignments,
                    meta.optString("chairman"),
                    meta.optString("openingPrayer"),
                    meta.optString("adviser"),
                    meta.optString("audienceGroup"),
                    exportMode = true
                )
            }.onSuccess { if (request == schedulePreviewRequest) schedulePreviewHtml = it }
                .onFailure { if (request == schedulePreviewRequest) {
                    toastMessage = it.message ?: "Could not open the schedule preview."
                    closeSchedulePreview()
                } }
        }
    }

    val notificationActivity = context as? MainActivity
    val notificationScheduleId = notificationActivity?.pendingSchedulePreviewId ?: 0
    LaunchedEffect(notificationScheduleId, signedIn) {
        if (signedIn && notificationScheduleId > 0) {
            notificationActivity?.consumeSchedulePreview(notificationScheduleId)
            openSavedSchedulePreview(RemoteSchedule(notificationScheduleId, "Schedule preview", "", ""))
        }
    }

    val accountPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val account = accountPhotoTarget
        if (uri != null && account != null) accountScope.launch {
            accountsBusy = true
            accountsError = null
            runCatching {
                val dataUrl = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1) / sample > 720) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error(context.getString(R.string.ui_could_not_read_the_selected_image))
                    val scale = minOf(1f, 512f / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
                    val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
                    val output = ByteArrayOutputStream()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)) { context.getString(R.string.ui_could_not_compress_the_image) }
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    check(encoded.length <= 600_000) { context.getString(R.string.ui_the_image_is_too_large_choose_a_smaller_image) }
                    "data:image/jpeg;base64,$encoded"
                }
                api.uploadAccountPhoto(account.id, dataUrl)
            }.onSuccess {
                toastMessage = context.getString(R.string.ui_account_photo_saved_to_cloud)
                accountsLoaded = false
                accountReloadTick++
            }.onFailure { accountsError = it.message ?: context.getString(R.string.ui_could_not_upload_the_account_photo) }
            accountsBusy = false
        }
        accountPhotoTarget = null
    }

    val availableScreens = Screen.entries.filter(::canAccess).toSet()
    fun signOut() {
        moreOpen = false
        profileSheetOpen = false
        val oldSession = api.signOut()
        authScope.launch {
            api.revokeSession(oldSession)
        }
        signedIn = false
        identityName = ""
        identityUsername = ""
        identityToolAccess = emptyMap()
        passwordChangeRequired = false
        identityRole = ""
        loginError = null
        authReady = true
    }
    val profilePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) accountScope.launch {
            profileError = null
            val dataUrl = runCatching {
                withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1) / sample > 720) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error(context.getString(R.string.ui_could_not_read_the_selected_image))
                    val scale = minOf(1f, 512f / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
                    val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
                    val output = ByteArrayOutputStream()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)) { context.getString(R.string.ui_could_not_compress_the_image) }
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    check(encoded.length <= 600_000) { context.getString(R.string.ui_the_image_is_too_large_choose_a_smaller_image) }
                    "data:image/jpeg;base64,$encoded"
                }
            }.getOrElse { error ->
                profileError = error.message ?: context.getString(R.string.ui_could_not_prepare_the_image)
                null
            }
            if (dataUrl != null) runCatching { api.uploadOwnProfilePhoto(dataUrl) }
                .onSuccess {
                    profilePhotoDataUrl = dataUrl
                    profilePhotoPath = null
                    toastMessage = context.getString(R.string.ui_profile_photo_saved_to_cloud)
                    if (identityRole == "admin") { accountsLoaded = false; accountReloadTick++ }
                }
                .onFailure { profileError = it.message ?: context.getString(R.string.ui_could_not_save_the_profile_photo) }
        }
    }
    val allowedDestinations = Screen.entries.filter(::canAccess).toSet()
    val backDestination = sharedBackDestination(current, returnPages, allowedDestinations)
    BackHandler(enabled = backDestination != null && !moreOpen && !profileSheetOpen) {
        val previous = backDestination ?: return@BackHandler
        current = previous
        val index = returnPages.lastIndexOf(previous.name)
        returnPages = if (index < 0) arrayListOf() else ArrayList(returnPages.take(index))
    }
    LaunchedEffect(current, signedIn, identityRole, accountReloadTick) {
        if (current == Screen.ACCOUNTS && signedIn && identityRole.equals("admin", true) && !accountsLoaded) {
            accountsBusy = true
            accountsError = null
            try {
                val data = api.accountsWithParticipants()
                remoteAccounts = data.first
                accountLinkParticipants = data.second
                accountsLoaded = true
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                accountsError = error.message ?: context.getString(R.string.ui_could_not_load_accounts_and_participants)
            } finally {
                accountsBusy = false
            }
        }
    }

    if (moreOpen) WorkspaceMoreSheet(
        available = availableScreens,
        onDismiss = { moreOpen = false },
        onSelect = { screen -> moreOpen = false; navigateTo(screen) },
        onProfile = { moreOpen = false; profileSheetOpen = true }
    )
    if (profileSheetOpen) SharedProfileSheet(
        name = identityName,
        username = identityUsername,
        role = identityRole,
        photoPath = profilePhotoPath,
        photoDataUrl = profilePhotoDataUrl,
        error = profileError,
        onDismiss = { profileSheetOpen = false },
        onChangePhoto = { profileError = null; profilePhotoPicker.launch(arrayOf("image/*")) },
        onSaveName = { value ->
            identityName = value
            profileStore.saveProfileName(identityUsername, value)
        },
        onSignOut = ::signOut
    )
    if (workspacePickerOpen) {
        val localName = remember(context) {
            val prefs = context.getSharedPreferences("meeting_scheduler_device_only", Context.MODE_PRIVATE)
            prefs.getString("workspace", null)?.let { raw ->
                runCatching { JSONObject(raw).optString("name").takeIf { it.isNotBlank() } }.getOrNull()
            }
        }
        WorkspacePickerDialog(
            localActive = false,
            localName = localName,
            onDismiss = { workspacePickerOpen = false },
            canSwitch = exportBusyType == null,
            onSwitch = { workspacePickerOpen = false; onOpenLocal() }
        )
    }

    val expandedNav = isExpandedScreen()
    Scaffold(
        containerColor = AppSurface,
        topBar = {},
        bottomBar = {
            if (!expandedNav) PreviewBottomNavigation(
                current = current,
                available = availableScreens,
                onNavigate = { if (canAccess(it)) { returnPages = arrayListOf(); current = it } },
                moreOpen = moreOpen,
                onOpenMore = { moreOpen = true }
            )
        },
        snackbarHost = { SnackbarHost(hostState = remember { SnackbarHostState() }) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { insets ->
        Row(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
            if (expandedNav) {
                PreviewNavigationRail(
                    current = current,
                    available = availableScreens,
                    onNavigate = { if (canAccess(it)) { returnPages = arrayListOf(); current = it } },
                    moreOpen = moreOpen,
                    onOpenMore = { moreOpen = true }
                )
            }
            val scroll = Modifier.fillMaxSize()
            Box(Modifier.weight(1f).fillMaxHeight()) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                    (fadeOut(tween(120)) +
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 18 })
            },
            label = "screen transition"
        ) { destination ->
            val studioSteps = buildList {
                if (canAccess(Screen.DETAILS)) add(Screen.DETAILS to "Week")
                if (canAccess(Screen.ASSIGNMENTS)) add(Screen.ASSIGNMENTS to "Assign")
                if (canAccess(Screen.PREVIEW)) add(Screen.PREVIEW to "Export")
            }
            val currentCompletion = computeAssignmentCompletion(parts, chairman, openingPrayer)
            when (destination) {
            Screen.HOME -> {
                val myName = identityName.trim()
                val myAssignmentSummary = if (myName.isNotEmpty()) {
                    val matchedPart = parts.firstOrNull { p ->
                        listOf(p.person, p.assistant, p.secondaryAssignee, p.secondaryAssistant).any { it.equals(myName, true) }
                    }
                    when {
                        chairman.equals(myName, true) -> MyAssignmentSummary("Chairman", weekLabel, "This week")
                        openingPrayer.equals(myName, true) -> MyAssignmentSummary("Opening Prayer", weekLabel, "This week")
                        adviser.equals(myName, true) -> MyAssignmentSummary("2nd Hall Adviser", weekLabel, "This week")
                        closingPrayer.equals(myName, true) -> MyAssignmentSummary("Closing Prayer", weekLabel, "This week")
                        matchedPart != null -> MyAssignmentSummary(assignmentPartTitle(matchedPart.title), weekLabel, if (matchedPart.secondaryAssignee.equals(myName, true) || matchedPart.secondaryAssistant.equals(myName, true)) "2nd Hall" else "Main Hall")
                        else -> homeSchedules.firstOrNull { sched -> sched.assignedNames.any { it.equals(myName, true) } }?.let { sched ->
                            MyAssignmentSummary("Assigned part", sched.weekLabel.ifBlank { sched.reading }, "Upcoming")
                        }
                    }
                } else null
                HomeScreen(
                    modifier = scroll,
                    accountName = identityName,
                    canCreateSchedule = canEdit(Screen.DETAILS),
                    schedules = homeSchedules.map { it.workspaceEntry() },
                    loading = homeBusy,
                    error = homeError,
                    onRefresh = { homeLoaded = false },
                    onOpenSchedule = ::openSavedSchedulePreview,
                    onCreateSchedule = { navigateTo(Screen.DETAILS) },
                    congregationName = stringResource(R.string.shared_congregation_name),
                    nextCompletion = if (parts.isNotEmpty()) currentCompletion else null,
                    myAssignment = myAssignmentSummary,
                    onQuickAssign = if (canAccess(Screen.ASSIGNMENTS)) ({ navigateTo(Screen.ASSIGNMENTS) }) else null,
                    onQuickPreview = if (canAccess(Screen.PREVIEW)) ({ navigateTo(Screen.PREVIEW) }) else null
                ) {
                    if (canEdit(Screen.DETAILS) && !cloudSaveBusy) {
                        val draftsToShow = buildList {
                            addAll(sharedDrafts)
                            if (hasSharedDraft() && none { it.weekStart == weekStart }) add(0, currentSharedDraft())
                        }.sortedByDescending { it.weekStart }
                        draftsToShow.forEach { draft ->
                            val totalParts = draft.assignments.size
                            val filledParts = draft.assignments.count { it.person.isNotBlank() }
                            val summary = if (totalParts > 0) "$filledParts/$totalParts parts assigned" else "No parts yet"
                            ContinueDraftCard(
                                dateLabel = draft.week.ifBlank { draft.weekStart },
                                subtitle = summary,
                                onContinue = {
                                    if (draft.weekStart.isNotBlank() && draft.weekStart != weekStart) {
                                        remoteScheduleLoadedWeek = draft.weekStart
                                        editingRemoteId = 0
                                        originalCloudAssignments = emptyList()
                                        originalCloudUpdatedAt = ""
                                        loadSharedDraft(draft, workbook)
                                    }
                                    rememberDraftWeek(draft.weekStart)
                                    navigateTo(if (canAccess(Screen.ASSIGNMENTS)) Screen.ASSIGNMENTS else Screen.DETAILS)
                                },
                                onDelete = { removeSharedDraftByWeek(draft.weekStart) }
                            )
                        }
                    }
                }
            }
            Screen.DETAILS -> DetailsScreen(
                modifier = scroll, weekLabel = weekLabel, hasProgram = parts.isNotEmpty(),
                onPickDate = { datePicker = true }, onImport = ::requestWorkbookRefresh,
                workbookStatus = workbookStatus,
                workbookBusy = workbookBusy, workbookCaptureLog = workbookCaptureLog,
                canContinue = !workbookBusy && parts.isNotEmpty() && participantsLoaded && !participantsBusy && participants.isNotEmpty(),
                participantsLoadFailed = participantsLoadError != null, rosterEmpty = participantsLoaded && participants.isEmpty(),
                onRetryParticipants = { participantsLoadError = null; participantsLoaded = false },
                canContinueToAssignments = canAccess(Screen.ASSIGNMENTS),
                readOnly = !canEdit(Screen.DETAILS),
                isCurrentWeek = weekStart == currentWorkbookWeekStart.toString(),
                onThisWeek = { selectWorkbookWeek(currentWorkbookWeekStart) },
                onNext = { navigateTo(Screen.ASSIGNMENTS) },
                studioSteps = studioSteps,
                onNavigateStep = ::navigateTo
            )
            Screen.ASSIGNMENTS -> AssignmentsScreen(
                modifier = scroll, parts = parts, participants = participants, rotation = rotationStats,
                rotationBusy = rotationBusy, rotationError = rotationError,
                chairman=chairman, openingPrayer=openingPrayer, closingPrayer=closingPrayer, adviser=adviser, audienceGroup=audienceGroup,
                onRole = { role, value ->
                    if (role != "audience_group" && value.isNotBlank()) {
                        parts.indices.forEach { index -> parts[index] = parts[index].withoutParticipant(value) }
                        store.saveAssignments(parts.toList())
                        if (role != "chairman" && chairman.equals(value, true)) { chairman = ""; store.setDetail("chairman", "") }
                        if (role != "opening_prayer" && openingPrayer.equals(value, true)) { openingPrayer = ""; store.setDetail("opening_prayer", "") }
                        if (role != "adviser" && adviser.equals(value, true)) { adviser = ""; store.setDetail("adviser", "") }
                    }
                    when (role) {
                        "chairman" -> chairman = value
                        "opening_prayer" -> openingPrayer = value
                        "adviser" -> adviser = value
                        else -> audienceGroup = value
                    }
                    store.setDetail(role, value)
                    upsertSharedDraft()
                },
                isAdmin = signedIn && identityRole == "admin", readOnly = !canEdit(Screen.ASSIGNMENTS), canContinueExport = canAccess(Screen.PREVIEW),
                onAssign = { index, slot, name ->
                    if (name.isNotBlank()) {
                        parts.indices.forEach { i -> parts[i] = parts[i].withoutParticipant(name) }
                        if (chairman.equals(name, true)) { chairman = ""; store.setDetail("chairman", "") }
                        if (openingPrayer.equals(name, true)) { openingPrayer = ""; store.setDetail("opening_prayer", "") }
                        if (adviser.equals(name, true)) { adviser = ""; store.setDetail("adviser", "") }
                    }
                    assignParticipantToOneSlot(parts, index, slot, name)
                    store.saveAssignments(parts.toList())
                    upsertSharedDraft()
                },
                cloudSaveBusy = cloudSaveBusy, cloudSaveFeedback = cloudSaveFeedback,
                onSaveCloud = ::saveToCloud, onContinueExport = { navigateTo(Screen.PREVIEW) }, meetingLabel = weekLabel,
                studioSteps = studioSteps,
                onNavigateStep = ::navigateTo,
                onSmartFill = {
                    val plan = computeSmartFillPlan(parts.toList(), participants.toList(), rotationStats, chairman, openingPrayer, adviser, closingPrayer)
                    if (plan.isEmpty()) {
                        toastMessage = "No eligible participants available to fill open slots."
                    } else {
                        plan.forEach { action ->
                            if (action.isRole) {
                                when (action.roleKey) {
                                    "chairman" -> chairman = action.name
                                    "opening_prayer" -> openingPrayer = action.name
                                }
                                store.setDetail(action.roleKey, action.name)
                            } else {
                                assignParticipantToOneSlot(parts, action.partIndex, action.slot, action.name)
                            }
                        }
                        store.saveAssignments(parts.toList())
                        upsertSharedDraft()
                        toastMessage = "Smart Fill assigned ${plan.size} slot(s)."
                    }
                },
                livePreviewPane = if (canAccess(Screen.PREVIEW)) ({
                    val liveHtml = remember(weekStart, bible, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, closingPrayer) {
                        buildOfficialScheduleHtml(
                            context, weekStart, bible, openingSong, closingSong, parts.toList(),
                            chairman, openingPrayer, adviser, audienceGroup,
                            exportMode = true, closingPrayer = closingPrayer
                        )
                    }
                    val paneWebView = remember { mutableStateOf<WebView?>(null) }
                    val pageAspect = SCHEDULE_EXPORT_WIDTH_PX.toFloat() / SCHEDULE_EXPORT_HEIGHT_PX
                    val completion = computeAssignmentCompletion(parts, chairman, openingPrayer)
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("LIVE PREVIEW", style = MaterialTheme.typography.labelSmall, color = Forest, fontWeight = FontWeight.Bold)
                                Text(weekLabel, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = { navigateTo(Screen.PREVIEW) }) {
                                Text("Full Export")
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth().aspectRatio(pageAspect),
                            shape = MaterialTheme.shapes.medium,
                            color = Color.White,
                            shadowElevation = 2.dp
                        ) {
                            OfficialScheduleWebPreview(
                                html = liveHtml,
                                previewWebView = paneWebView,
                                modifier = Modifier.fillMaxSize(),
                                fitPage = true,
                                onPageRendered = {}
                            )
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Schedule status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${completion.filled}/${completion.total} filled",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Forest,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    if (completion.missing == 0) "All meeting parts are assigned and ready to export or share."
                                    else "${completion.missing} slot(s) still open — use Smart Fill or tap any slot on the left.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { navigateTo(Screen.PREVIEW) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Export / Slips", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (signedIn && identityRole == "admin" && canEdit(Screen.ASSIGNMENTS)) {
                                        Button(
                                            onClick = ::saveToCloud,
                                            enabled = !cloudSaveBusy,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(if (cloudSaveBusy) "Saving…" else "Save Cloud", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }) else null
            ) {
                if (canAccess(Screen.DETAILS)) MeetingDetailsFields(
                    bible = bible,
                    onBible = { bible = it; persistDetails() },
                    openingSong = openingSong,
                    onOpeningSong = { openingSong = it; persistDetails() },
                    closingSong = closingSong,
                    onClosingSong = { closingSong = it; persistDetails(); upsertSharedDraft() },
                    readOnly = !canEdit(Screen.DETAILS),
                    closingPrayer = closingPrayer,
                    onClosingPrayer = { closingPrayer = it; store.setDetail("closing_prayer", it); upsertSharedDraft() }
                )
            }
            Screen.PREVIEW -> PreviewScreen(
                modifier = scroll, weekStart = weekStart, bible = bible, openingSong = openingSong,
                closingSong = closingSong, parts = parts, chairman=chairman, openingPrayer=openingPrayer,
                adviser=adviser, audienceGroup=audienceGroup, closingPrayer=closingPrayer, previewWebView=officialPreviewWebView, allowExport=canEdit(Screen.PREVIEW),
                exportBusyType = exportBusyType,
                onExportText = {
                    if (exportBusyType == null) {
                        exportBusyType = "text"
                        val text = buildOfficialScheduleText(weekStart, bible, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, closingPrayer = closingPrayer)
                        val exportWeekStart = weekStart
                        accountScope.launch {
                            runCatching {
                                scheduleTextShareIntent(context, text, exportWeekStart, weekLabel)
                            }.onSuccess { intent -> launchScheduleShare(intent, "text", "Share schedule text") }
                                .onFailure { exportBusyType = null; toastMessage = "Could not prepare the text export: ${it.message ?: "try again"}" }
                        }
                    }
                }, onPng = ::shareSchedulePng, onAssignmentSlipImages = { shareAssignmentSlipsImages() }, meetingLabel = weekLabel,
                onShareSelectedSlips = { selected -> shareAssignmentSlipsImages(selected) },
                studioSteps = studioSteps,
                onNavigateStep = ::navigateTo
            )
            Screen.PARTICIPANTS -> {
                ParticipantsScreen(modifier = scroll, participants = participants, loading = participantsBusy, loadError = participantsLoadError,
                    onAdd = { name ->
                        val normalizedName = name.replace(Regex("\\s+"), " ")
                        check(participants.none { it.id > 0 && it.name.equals(normalizedName, ignoreCase = true) }) {
                            "A participant already uses that name."
                        }
                        val added = api.addMember(normalizedName).toSharedParticipant()
                        participants.removeAll { it.id == added.id || (it.id <= 0 && it.name.equals(added.name, ignoreCase = true)) }
                        participants.add(0, added)
                        store.saveParticipants(participants.toList())
                        toastMessage = "Added ${added.name}"
                    },
                    onEdit = { original, changed ->
                        check(original.id > 0) { "Add this device-only participant to Shared Workspace first." }
                        val saved = api.updateMember(original.id, changed.name, changed.appointment, changed.service,
                            changed.gender, changed.unbaptized).toSharedParticipant()
                        val index = participants.indexOfFirst { it.id == saved.id }
                        if (index >= 0) participants[index] = saved
                        store.saveParticipants(participants.toList())
                        toastMessage = "Updated ${saved.name}"
                    },
                    isAdmin=participantAdmin,
                    canEdit=canEdit(Screen.PARTICIPANTS) && participantCanEdit,
                    onRefresh={participantsLoadError=null;participantsLoaded=false},
                    onSetActive={ person,active -> accountScope.launch {
                        runCatching { api.setMemberActive(person.id,active) }.onSuccess {
                            val i=participants.indexOfFirst { it.id==person.id }; if(i>=0){participants[i]=participants[i].copy(enabled=active);store.saveParticipants(participants.toList())};toastMessage=if(active)"Activated ${person.name}" else "Set ${person.name} inactive"
                        }.onFailure{toastMessage=it.message?:context.getString(R.string.ui_could_not_update_the_status)}
                    } },
                    onDelete={ person -> accountScope.launch {
                        runCatching { api.deleteMember(person.id) }.onSuccess { response -> if(response.optBoolean("deleted",false)){participants.removeAll { it.id==person.id };store.saveParticipants(participants.toList());toastMessage="Deleted ${person.name}"}else toastMessage=context.getString(R.string.ui_the_server_does_not_support_permanent_deletion_yet) }
                            .onFailure{toastMessage=it.message?:context.getString(R.string.ui_could_not_delete_the_participant)}
                    } },
                    rotation = rotationStats)
            }
            Screen.HISTORY -> {
                LaunchedEffect(current, signedIn, historyReloadTick) {
                    if (current == Screen.HISTORY && signedIn && !historyLoaded && !historyBusy) {
                        historyBusy = true
                        historyError = null
                        runCatching { api.schedulePage() }
                            .onSuccess { page -> remoteRows = page.schedules; historyNextOffset = page.nextOffset; historyHasMore = page.hasMore; historyLoaded = true; cloudStatus = "History mula sa website" }
                            .onFailure { historyError = it.message ?: context.getString(R.string.ui_check_your_connection_and_try_again); cloudStatus = "Could not load history: ${it.message}" }
                        historyBusy = false
                    }
                }
                HistoryScreen(modifier = scroll, schedules = remoteRows.map { it.workspaceEntry() }, loading = historyBusy, error = historyError,
                    hasMore = historyHasMore, loadingMore = historyLoadingMore,
                    onLoadMore = {
                        if (!historyLoadingMore && historyHasMore) accountScope.launch {
                            historyLoadingMore = true
                            runCatching { api.schedulePage(historyNextOffset) }
                                .onSuccess { page ->
                                    val knownWeeks = remoteRows.map { it.weekLabel.trim().lowercase(Locale.ROOT) }.toMutableSet()
                                    remoteRows = remoteRows + page.schedules.filter { knownWeeks.add(it.weekLabel.trim().lowercase(Locale.ROOT)) }
                                    historyNextOffset = page.nextOffset
                                    historyHasMore = page.hasMore
                                }
                                .onFailure { historyError = it.message ?: "Could not load more schedules." }
                            historyLoadingMore = false
                        }
                    },
                    isAdmin=signedIn && identityRole=="admin", canEdit=canEdit(Screen.HISTORY),
                    onRefresh={historyLoaded=false;historyReloadTick++}, onView=::openSavedSchedulePreview, onEdit=::editRemoteSchedule,
                    onDelete={remote -> accountScope.launch { runCatching { api.deleteSchedule(remote.id) }.onSuccess { homeLoaded=false;historyLoaded=false;historyReloadTick++;toastMessage=context.getString(R.string.ui_schedule_deleted) }.onFailure { toastMessage=it.message ?: context.getString(R.string.ui_could_not_delete_the_schedule) } }}
                )
            }
            Screen.ACCOUNTS -> {
                AccountsScreen(
                    modifier=scroll, onSwitchWorkspace = { workspacePickerOpen = true }, accounts=remoteAccounts, linkParticipants=accountLinkParticipants, loading=accountsBusy, error=accountsError,
                    testNotificationBusy=testNotificationBusy, testNotificationFeedback=testNotificationFeedback,
                    onTestNotification={
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            testNotificationFeedback = NotificationFeedback(false, "Allow notifications, then tap Send test notification again.")
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                            testNotificationFeedback = NotificationFeedback(false, "Turn on notifications in Android Settings, then try again.")
                        } else if (!testNotificationBusy) accountScope.launch {
                            testNotificationBusy = true
                            testNotificationFeedback = null
                            try {
                                val token = MeetingPushNotifications.savedToken(context)
                                    ?: throw IllegalStateException("Notifications are still being set up. Try again in a few seconds.")
                                api.registerPushToken(token)
                                val sent = api.sendTestNotification()
                                testNotificationFeedback = if (sent > 0) NotificationFeedback(true, "Test notification sent to this account.") else NotificationFeedback(false, "No test notification was sent. Check app notifications and try again.")
                            } catch (error: Exception) {
                                testNotificationFeedback = NotificationFeedback(false, error.message ?: "Could not send the test notification. Try again.")
                            } finally {
                                testNotificationBusy = false
                            }
                        }
                    },
                    currentUsername=identityUsername, isAdmin=identityRole.equals("admin", true),
                    fontScale=fontScale, onFontScaleChange=onFontScaleChange,
                    themeMode=themeMode, onThemeModeChange=onThemeModeChange, paletteStyle=paletteStyle, onPaletteStyleChange=onPaletteStyleChange, appLock=appLock,
                    onRefresh={accountsLoaded=false;accountReloadTick++},
                    onUploadPhoto={ account -> accountPhotoTarget=account; accountPhotoPicker.launch("image/*") },
                    onLinkParticipant={ account, memberId -> accountScope.launch {
                        accountsBusy=true; accountsError=null
                        runCatching { api.linkAccountParticipant(account.id, memberId) }
                            .onSuccess { response -> toastMessage=response.optString("message","Participant link updated."); accountsLoaded=false; accountReloadTick++ }
                            .onFailure { accountsError=it.message ?: context.getString(R.string.ui_could_not_link_the_participant) }
                        accountsBusy=false
                    } },
                    onAction={ account, action, role, password ->
                        accountsBusy = true
                        try {
                            val response = api.accountAction(account.id, action, role, password)
                            toastMessage = response.optString("message", "Account updated.")
                            accountsLoaded = false
                            accountReloadTick++
                        } finally { accountsBusy = false }
                    },
                    onUpdateToolAccess={ account, modes -> accountScope.launch {
                        accountsBusy=true; accountsError=null
                        runCatching { api.updateAccountToolAccess(account.id, modes) }
                            .onSuccess { response -> toastMessage=response.optString("message","Tool access updated."); accountsLoaded=false; accountReloadTick++ }
                            .onFailure { accountsError=it.message ?: context.getString(R.string.ui_could_not_save_tool_access) }
                        accountsBusy=false
                    } }
                )
            }
        } }
            }
        }
    }
    pendingWorkbook?.let { captured ->
        val previous = currentSharedDraft()
        val review = capturedSharedDraft(captured, previous).applyLocalWorkbookTo(previous, retime = false)
        SchedulerAlertDialog(
            onDismissRequest = { pendingWorkbook = null; workbookStatus = "Capture cancelled. Your draft is available." },
            title = { Text("Review workbook changes") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${review.retained} assignments kept · ${review.dropped} cleared")
                    review.changedParts.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (pendingWorkbookWeek != weekStart) Text("The selected week changed. Cancel and capture the new week.")
                }
            },
            confirmButton = { TextButton(enabled = pendingWorkbookWeek == weekStart && canEdit(Screen.DETAILS), onClick = {
                applySharedWorkbook(captured, review)
                pendingWorkbook = null
            }) { Text("Apply workbook") } },
            dismissButton = { TextButton(onClick = { pendingWorkbook = null; workbookStatus = "Capture cancelled. Your draft is available." }) { Text("Cancel") } }
        )
    }
    if (cloudSaveReviewVisible) {
        val changes = summarizeScheduleChanges(
            originalCloudAssignments,
            scheduleAssignmentValues(parts.toList(), chairman, openingPrayer, adviser, audienceGroup)
        )
        SchedulerAlertDialog(
            onDismissRequest = { cloudSaveReviewVisible = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Review schedule changes", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(weekLabel, color = Forest, fontWeight = FontWeight.Medium)
                    Text(
                        if (editingRemoteId > 0) "Check what changed from the saved cloud schedule." else "Review the assignments before saving this schedule to Shared Workspace.",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 18.sp
                    )
                    if (changes.isEmpty()) {
                        Text("No assignment changes detected. The current schedule will be saved as-is.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        listOf(
                            ScheduleChangeKind.ADDED to "Added",
                            ScheduleChangeKind.REPLACED to "Changed",
                            ScheduleChangeKind.REMOVED to "Removed"
                        ).forEach { (kind, heading) ->
                            val grouped = changes.filter { it.kind == kind }
                            if (grouped.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("$heading · ${grouped.size}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = when (kind) {
                                        ScheduleChangeKind.ADDED -> Forest
                                        ScheduleChangeKind.REPLACED -> MaterialTheme.colorScheme.primary
                                        ScheduleChangeKind.REMOVED -> MaterialTheme.colorScheme.error
                                    })
                                    grouped.forEach { change ->
                                        Column(
                                            Modifier.fillMaxWidth().padding(start = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                when (kind) {
                                                    ScheduleChangeKind.ADDED -> change.currentPerson
                                                    ScheduleChangeKind.REPLACED -> "${change.previousPerson} → ${change.currentPerson}"
                                                    ScheduleChangeKind.REMOVED -> change.previousPerson
                                                },
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(change.label, color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text("This review covers assignment changes. Group remains optional.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = ::confirmSaveToCloud, colors = ButtonDefaults.buttonColors(containerColor = Forest)) {
                    Text("Confirm save")
                }
            },
            dismissButton = {
                TextButton(onClick = { cloudSaveReviewVisible = false }) { Text("Back to assignments", color = Forest) }
            }
        )
    }
    if (cloudConflictVisible) {
        SchedulerAlertDialog(
            onDismissRequest = { cloudConflictVisible = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Cloud schedule changed", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Another admin updated or removed this schedule after you opened it. Your edits are still on this screen, and they were not saved. Reload the cloud version before making further changes.",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = RemoteSchedule(editingRemoteId, weekLabel, bible, originalCloudUpdatedAt, weekStart)
                        accountScope.launch {
                            runCatching { applyRemoteSchedule(target) }
                                .onSuccess {
                                    cloudConflictVisible = false
                                    historyLoaded = false
                                    toastMessage = "Loaded the latest cloud schedule. Review it before saving."
                                }
                                .onFailure { toastMessage = it.message ?: "Could not reload the cloud schedule." }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Forest)
                ) { Text("Reload latest") }
            },
            dismissButton = {
                TextButton(onClick = { cloudConflictVisible = false }) { Text("Keep editing", color = Forest) }
            }
        )
    }
    schedulePreviewWeek?.let { title ->
        SavedSchedulePreviewDialog(title, schedulePreviewHtml, onDismiss = ::closeSchedulePreview)
    }
    if (datePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = week.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        SchedulerDatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            selectWorkbookWeek(localWeek(date))
                        }
                        datePicker = false
                    },
                    enabled = pickerState.selectedDateMillis != null
                ) { Text("Select week") }
            },
            dismissButton = { TextButton(onClick = { datePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState, colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
        }
    }
    toastMessage?.let { msg -> LaunchedEffect(msg) { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show(); toastMessage = null } }
    shareSuccessType?.let { type ->
        SchedulerAlertDialog(
            onDismissRequest = { shareSuccessType = null },
            icon = { Icon(AppIcons.CheckCircle, contentDescription = null, tint = Forest, modifier = Modifier.size(28.dp)) },
            title = { Text("Binuksan ang sharing app", fontWeight = FontWeight.Bold) },
            text = { Text("Tapusin ang pag-share sa napiling app.") },
            confirmButton = { TextButton(onClick = { shareSuccessType = null }) { Text("Okay", color = Forest) } }
        )
    }
    if (accessNoticeOpen) {
        SchedulerAlertDialog(
            onDismissRequest = { accessNoticeOpen = false },
            icon = { Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Access restricted") },
            text = { Text("Contact your administrator to request access to this tool.") },
            confirmButton = { TextButton(onClick = { accessNoticeOpen = false }) { Text("OK") } }
        )
    }
    }
}

private const val SPLASH_MIN_DURATION_MS = 850L

@Composable
private fun MeetingSplashScreen(onOpenLocal: (() -> Unit)?) {
    var showLocalShortcut by remember { mutableStateOf(false) }
    val canOfferLocal = onOpenLocal != null
    LaunchedEffect(canOfferLocal) {
        showLocalShortcut = false
        if (canOfferLocal) {
            delay(2_500L)
            showLocalShortcut = true
        }
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background,
        contentColor = colors.onBackground
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            MeetingSchedulerBrandIcon(Modifier.size(72.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = colors.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp).semantics { contentDescription = "Loading workspace" },
                        color = colors.onPrimaryContainer,
                        trackColor = colors.onPrimaryContainer.copy(alpha = 0.16f),
                        strokeWidth = 3.dp,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
            if (showLocalShortcut && onOpenLocal != null) {
                OutlinedButton(onClick = onOpenLocal) { Text("Open Local Workspace") }
            }
        }
    }
}

@Composable
private fun LoginScreen(
    busy: Boolean,
    error: String?,
    mustChangePassword: Boolean,
    onLogin: (String, String) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onRequestAccess: suspend (String, String, String) -> Unit,
    onOpenLocal: () -> Unit
) {
    val context = LocalContext.current
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var changePasswordOpen by rememberSaveable { mutableStateOf(false) }
    var currentTemporaryPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmNewPassword by rememberSaveable { mutableStateOf("") }
    var showNewPassword by rememberSaveable { mutableStateOf(false) }
    var changePasswordError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mustChangePassword) {
        if (mustChangePassword) {
            currentTemporaryPassword = password
            changePasswordError = null
            changePasswordOpen = true
        } else changePasswordOpen = false
    }
    var requestOpen by remember { mutableStateOf(false) }
    var requestSuccess by rememberSaveable { mutableStateOf(false) }
    var requestBusy by remember { mutableStateOf(false) }
    var requestError by remember { mutableStateOf<String?>(null) }
    var requestName by rememberSaveable { mutableStateOf("") }
    var requestUsername by rememberSaveable { mutableStateOf("") }
    var requestMessage by rememberSaveable { mutableStateOf("") }
    val requestScope = rememberCoroutineScope()
    Surface(color = AppSurface, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            val compact = maxHeight < 700.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = if (compact) 18.dp else 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MeetingSchedulerBrandIcon(Modifier.size(if (compact) 62.dp else 72.dp), "JW Meeting Manager")
                Spacer(Modifier.height(13.dp))
                Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("Midweek meeting workspace", color = Muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(if (compact) 22.dp else 30.dp))
                AnimatedVisibility(visible = true, enter = fadeIn(tween(520)) + slideInVertically(tween(520)) { it / 10 }) {
                    Card(
                        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(if (compact) 18.dp else 22.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Text("Welcome back", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Sign in with your account.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                            OutlinedTextField(
                                username,
                                { username = it },
                                label = { Text("Username") },
                                leadingIcon = { Icon(AppIcons.Person, contentDescription = null, tint = Forest) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                password,
                                { password = it },
                                label = { Text("Password") },
                                leadingIcon = { Icon(AppIcons.Lock, contentDescription = null, tint = Forest) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility, contentDescription = if (showPassword) "Hide password" else "Show password", tint = Forest)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            error?.let {
                                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(it, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                                }
                            }
                            Button(
                                onClick = { onLogin(username, password) },
                                enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Forest)
                            ) {
                                Text(if (busy) "Signing in…" else "Sign in", fontWeight = FontWeight.SemiBold)
                                if (busy) {
                                    Spacer(Modifier.width(8.dp))
                                    CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                            OutlinedButton(onClick = onOpenLocal, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)) {
                                Text("Open Local Workspace")
                            }
                            HorizontalDivider(Modifier.padding(vertical = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            TextButton(
                                onClick = { requestError = null; requestOpen = true },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Request access", textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }
    }
    if (changePasswordOpen) {
        SchedulerAlertDialog(
            onDismissRequest = { if (!busy && !mustChangePassword) changePasswordOpen = false },
            containerColor = AppSurface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Set a new password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("You’re using a temporary password. Choose a new password to continue.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(currentTemporaryPassword, { currentTemporaryPassword = it; changePasswordError = null }, label = { Text("Temporary password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(newPassword, { newPassword = it; changePasswordError = null }, label = { Text("New password") }, singleLine = true, visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton(onClick = { showNewPassword = !showNewPassword }) { Icon(if (showNewPassword) AppIcons.VisibilityOff else AppIcons.Visibility, contentDescription = "Toggle password visibility", tint = Forest) } }, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(confirmNewPassword, { confirmNewPassword = it; changePasswordError = null }, label = { Text("Confirm new password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    (changePasswordError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (newPassword.isNotBlank() && newPassword.length < 10) Text("Use at least 10 characters.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    else if (confirmNewPassword.isNotBlank() && confirmNewPassword != newPassword) Text("The new passwords do not match.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && currentTemporaryPassword.isNotBlank() && newPassword.length >= 10 && confirmNewPassword == newPassword,
                    onClick = { changePasswordError = null; onChangePassword(currentTemporaryPassword, newPassword) }
                ) { if (busy) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = Forest) else Text("Change Password", color = Forest) }
            },
            dismissButton = { if (!mustChangePassword) TextButton(onClick = { changePasswordOpen = false }) { Text("Cancel", color = Muted) } }
        )
    }
    if (requestOpen) {
        SchedulerAlertDialog(
            onDismissRequest = { if (!requestBusy) requestOpen = false },
            containerColor = AppSurface,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Request Access", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Send your name, username, and a message to the administrator.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(requestName, { requestName = it; requestError = null }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(requestUsername, { requestUsername = it; requestError = null }, label = { Text("Username") }, singleLine = true, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(requestMessage, { requestMessage = it; requestError = null }, label = { Text("Message for Administrator") }, minLines = 2, maxLines = 4, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth())
                    requestError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !requestBusy && requestName.trim().length >= 2 && requestUsername.trim().length >= 3,
                    onClick = {
                        requestScope.launch {
                            requestBusy = true
                            requestError = null
                            runCatching { onRequestAccess(requestName.trim(), requestUsername.trim(), requestMessage.trim()) }
                                .onSuccess { requestOpen = false; requestSuccess = true }
                                .onFailure { requestError = it.message ?: context.getString(R.string.ui_could_not_send_the_request) }
                            requestBusy = false
                        }
                    }
                ) {
                    if (requestBusy) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = Forest)
                    else Text("Send Request", color = Forest)
                }
            },
            dismissButton = { TextButton(enabled = !requestBusy, onClick = { requestOpen = false }) { Text("Cancel", color = Muted) } }
        )
    }
    if (requestSuccess) {
        SchedulerAlertDialog(
            onDismissRequest = { requestSuccess = false },
            title = { Text("Request sent") },
            text = { Text("Wait for your administrator to approve your account before signing in.") },
            confirmButton = { TextButton(onClick = { requestSuccess = false }) { Text("OK") } }
        )
    }
}

private val avatarCache = object : android.util.LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

@Composable
private fun rememberAvatarBitmap(dataUrl: String, photoPath: String? = null): ImageBitmap? {
    var bitmap by remember(dataUrl, photoPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(dataUrl, photoPath) {
        bitmap = withContext(Dispatchers.IO) {
            val cacheKey = dataUrl.takeIf { it.isNotBlank() }?.let {
                Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray()), Base64.NO_WRAP)
            }
            if (cacheKey != null) avatarCache.get(cacheKey)?.let { return@withContext it }
            runCatching {
                if (dataUrl.length > 800_000) return@runCatching null
                val bytes = dataUrl.substringAfter("base64,", "").takeIf { it.isNotBlank() }
                    ?.let { Base64.decode(it, Base64.DEFAULT) }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                else if (photoPath != null) BitmapFactory.decodeFile(photoPath, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    else photoPath?.let { BitmapFactory.decodeFile(it, options) }
                decoded?.asImageBitmap()?.also { if (cacheKey != null) avatarCache.put(cacheKey, it) }
            }.getOrNull()
        }
    }
    return bitmap
}

@Composable
private fun SharedProfileSheet(
    name: String,
    username: String,
    role: String,
    photoPath: String?,
    photoDataUrl: String,
    error: String?,
    onDismiss: () -> Unit,
    onChangePhoto: () -> Unit,
    onSaveName: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var editingName by rememberSaveable(username) { mutableStateOf(false) }
    var nameDraft by rememberSaveable(username) { mutableStateOf(name) }
    WorkspaceSheetDialog("Profile", onDismiss) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ProfileAvatar(name, photoPath, 56.dp, photoDataUrl)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name.ifBlank { username }, style = MaterialTheme.typography.titleMedium)
                Text("@$username · ${accountRoleLabel(role)}", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        if (editingName) {
            CompactOutlinedField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                label = "Display name",
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { editingName = false }) { Text("Cancel") }
                TextButton(
                    onClick = { onSaveName(nameDraft.trim()); editingName = false },
                    enabled = nameDraft.isNotBlank()
                ) { Text("Save") }
            }
        } else {
            SettingsDetailRow("Edit name", icon = AppIcons.Edit) {
                nameDraft = name
                editingName = true
            }
        }
        SettingsDetailRow("Change photo", icon = AppIcons.AddAPhoto, onClick = onChangePhoto)
        error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
        HorizontalDivider(color = colors.outlineVariant)
        TextButton(
            onClick = onSignOut,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            modifier = Modifier.align(Alignment.End)
        ) {
            Icon(AppIcons.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign out")
        }
    }
}

@Composable
private fun ProfileAvatar(name: String, photoPath: String?, size: androidx.compose.ui.unit.Dp, photoDataUrl: String = "") {
    val bitmap = rememberAvatarBitmap(photoDataUrl, photoPath)
    if (bitmap != null) {
        Image(bitmap, contentDescription = "Profile photo", contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(Modifier.size(size).background(ForestContainer, CircleShape), contentAlignment = Alignment.Center) {
            Text(name.split(" ").filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull() }.joinToString("").ifBlank { "?" }.uppercase(), color = Forest, fontWeight = FontWeight.Bold, fontSize = (size.value * .34f).sp)
        }
    }
}

@Composable
private fun PageHeading(
    title: String,
    subtitle: String? = null,
    subtitleDescription: String? = null,
    inlineTrailing: Boolean = false,
    titleStyle: TextStyle = MaterialTheme.typography.headlineSmall,
    trailing: (@Composable () -> Unit)? = null
) {
    val heading: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MeetingSchedulerHeaderIcon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, modifier = Modifier.semantics { heading() }, style = titleStyle)
                if (subtitle != null) {
                    val subtitleModifier = if (subtitleDescription == null) Modifier else Modifier.clearAndSetSemantics {
                        if (subtitleDescription.isNotEmpty()) contentDescription = subtitleDescription
                    }
                    Text(subtitle, modifier = subtitleModifier, style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
        }
    }
    if (trailing == null) {
        heading(Modifier.fillMaxWidth())
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (!inlineTrailing && maxWidth < 340.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
                Column(Modifier.fillMaxWidth()) {
                    heading(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        trailing()
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    heading(Modifier.weight(1f))
                    trailing()
                }
            }
        }
    }
}

@Composable
private fun M3Card(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Muted, style = MaterialTheme.typography.labelMedium)
}

private data class WorkspaceScheduleEntry<T>(
    val source: T,
    val key: String,
    val weekLabel: String,
    val reading: String,
    val weekStart: LocalDate?,
    val updatedAt: String,
    val assignedNames: List<String>,
    val meetingDate: LocalDate? = null,
    val meetingStart: LocalTime? = null
)

private fun RemoteSchedule.workspaceEntry() = WorkspaceScheduleEntry(
    this, id.toString(), weekLabel, reading, remoteScheduleStartDate(this), updatedAt, assignedNames
)

private fun SavedSchedule.workspaceEntry() = WorkspaceScheduleEntry(
    this, weekStart, week, reading, LocalDate.parse(weekStart), saved,
    scheduleAssignmentValues(assignments, chairman, openingPrayer, adviser, audienceGroup)
        .map { it.person }.filter { it.isNotBlank() },
    meetingDate, meetingStart
)

@Composable
private fun <T> HomeScreen(
    modifier: Modifier,
    accountName: String,
    canCreateSchedule: Boolean,
    schedules: List<WorkspaceScheduleEntry<T>>,
    loading: Boolean,
    error: String?,
    onRefresh: (() -> Unit)?,
    onOpenSchedule: (T) -> Unit,
    onCreateSchedule: () -> Unit,
    congregationName: String,
    dayOffset: Long = 3,
    localMeetingStart: LocalTime? = null,
    emptyMessage: String = "Create a workbook and save the schedule to the cloud to see it here.",
    nextCompletion: AssignmentCompletion? = null,
    myAssignment: MyAssignmentSummary? = null,
    onQuickAssign: (() -> Unit)? = null,
    onQuickPreview: (() -> Unit)? = null,
    draftCard: @Composable () -> Unit = {}
) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(60_000)
            value = LocalDateTime.now()
        }
    }
    val today = now.toLocalDate()
    val upcoming = remember(schedules, today, dayOffset) {
        schedules.mapNotNull { remote ->
            val weekStart = remote.weekStart ?: return@mapNotNull null
            val meetingDate = remote.meetingDate ?: weekStart.plusDays(dayOffset)
            if (meetingDate.isBefore(today)) null else meetingDate to remote
        }.sortedBy { it.first }
    }
    var showAllMeetings by rememberSaveable { mutableStateOf(false) }
    val greeting = when (now.hour) {
        in 0..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val firstName = accountName.trim().takeWhile { !it.isWhitespace() }
    val colors = MaterialTheme.colorScheme
    val nextMeeting = upcoming.firstOrNull()
    val nextSchedule = nextMeeting?.second
    val heroDate = nextMeeting?.first ?: localMeetingStart?.let {
        val meetingDay = java.time.DayOfWeek.of(dayOffset.toInt() + 1)
        nextLocalMeetingWeek(today, meetingDay).plusDays(dayOffset)
    }
    val heroBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (heroDate != null) {
                val meetingTime = nextSchedule?.meetingStart ?: localMeetingStart
                val countdown = countdownLabel(heroDate, today)
                val date = heroDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
                val time = meetingTime?.format(localMeetingClock)
                Surface(
                    onClick = {
                        if (nextSchedule != null) onOpenSchedule(nextSchedule.source) else onCreateSchedule()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = colors.surface.copy(alpha = 0.85f)) {
                                Text(
                                    if (time == null) countdown else "$countdown · $time",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary
                                )
                            }
                            Text(
                                nextSchedule?.reading?.ifBlank { nextSchedule.weekLabel } ?: "Next meeting",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Next meeting", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer.copy(alpha = 0.78f), modifier = Modifier.semantics { heading() })
                                Text(
                                    heroDate.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)) + " Meeting",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    buildString {
                                        append(date)
                                        if (nextCompletion != null) {
                                            append(" · ")
                                            append(if (nextCompletion.missing == 0) "Ready to share" else "${nextCompletion.missing} slot(s) open")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onPrimaryContainer.copy(alpha = 0.88f)
                                )
                            }
                            if (nextCompletion != null) {
                                ReadinessRing(percent = nextCompletion.percentage, indicatorColor = colors.primary)
                            }
                        }
                        if (onQuickAssign != null || onQuickPreview != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onQuickAssign != null) {
                                    Button(
                                        onClick = onQuickAssign,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text("Assign", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (onQuickPreview != null) {
                                    FilledTonalButton(
                                        onClick = onQuickPreview,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.surface, contentColor = colors.onSurface),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text("Preview", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (nextSchedule == null) "Open Workbook" else "View schedule", style = MaterialTheme.typography.labelLarge)
                                Icon(AppIcons.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }
            if (myAssignment != null) {
                MyUpcomingAssignmentCard(
                    summary = myAssignment,
                    onClick = { onQuickPreview?.invoke() ?: onCreateSchedule() }
                )
            }
        }
    }
    val upcomingBlock: @Composable () -> Unit = {
        val showRefresh = onRefresh != null && (upcoming.isNotEmpty() || (!loading && error == null))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Upcoming meetings", modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (onRefresh != null && showRefresh) {
                        IconButton(onClick = onRefresh, enabled = !loading) {
                            Icon(AppIcons.Refresh, contentDescription = "Refresh upcoming meetings")
                        }
                    }
                }
                when {
                    loading && upcoming.isEmpty() -> Surface(color = SurfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Forest)
                            Text("Loading upcoming meetings…", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    error != null && upcoming.isEmpty() -> Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(AppIcons.ErrorOutline, contentDescription = "Schedule unavailable", tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(22.dp))
                            Text(error, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (onRefresh != null) TextButton(onClick = onRefresh) { Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer) }
                        }
                    }
                    upcoming.isEmpty() -> {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No upcoming saved meetings", fontWeight = FontWeight.SemiBold)
                            Text(emptyMessage, color = Muted, style = MaterialTheme.typography.bodySmall)
                            if (canCreateSchedule && heroDate == null) FilledTonalButton(onClick = onCreateSchedule, shape = MaterialTheme.shapes.medium) {
                                Text("Open Workbook")
                            }
                        }
                    }
                    else -> {
                        if (loading || error != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (loading) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = Forest)
                            Text(if (loading) "Updating · showing saved meetings" else "Couldn’t refresh · showing saved meetings", color = Muted, style = MaterialTheme.typography.bodySmall)
                            if (error != null && onRefresh != null) TextButton(onClick = onRefresh) { Text("Retry", style = MaterialTheme.typography.bodySmall) }
                        }
                        (if (showAllMeetings) upcoming else upcoming.take(3)).forEach { (date, schedule) ->
                            Surface(
                                onClick = { onOpenSchedule(schedule.source) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = colors.surfaceContainer
                            ) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(date.format(DateTimeFormatter.ofPattern("EEEE · MMM d", Locale.ENGLISH)), style = MaterialTheme.typography.bodyLarge)
                                        val time = (schedule.meetingStart ?: localMeetingStart)?.format(localMeetingClock)
                                        val subtitle = time ?: schedule.reading.ifBlank { schedule.weekLabel }
                                        if (subtitle.isNotBlank()) Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
                                }
                            }
                        }
                        if (upcoming.size > 3) {
                            TextButton(
                                onClick = { showAllMeetings = !showAllMeetings },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(if (showAllMeetings) "Show fewer meetings" else "Show all ${upcoming.size} upcoming meetings")
                            }
                        }
                    }
                }
            }
            draftCard()
        }
    }
    val expanded = isExpandedScreen()
    PageColumn(modifier) {
        Box(Modifier.padding(bottom = 10.dp)) {
            PageHeading(congregationName, titleStyle = MaterialTheme.typography.titleMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                today.format(DateTimeFormatter.ofPattern("EEEE · MMMM d", Locale.ENGLISH)).uppercase(Locale.ENGLISH),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                letterSpacing = 1.sp
            )
            Text(
                if (firstName.isEmpty()) greeting else "$greeting, $firstName",
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge
            )
        }
        if (expanded) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1.12f)) { heroBlock() }
                Box(Modifier.weight(1f)) { upcomingBlock() }
            }
        } else {
            heroBlock()
            upcomingBlock()
        }
    }
}

@Composable
private fun ContinueDraftCard(dateLabel: String, onContinue: () -> Unit, onDelete: () -> Unit, subtitle: String? = null) {
    var menuOpen by rememberSaveable(dateLabel) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(dateLabel) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onContinue)
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Description, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text("Continue draft", style = MaterialTheme.typography.titleMedium)
                    Text(dateLabel, style = MaterialTheme.typography.bodySmall)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f))
                    }
                }
            }
            Box(Modifier.padding(end = 4.dp)) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(AppIcons.MoreVert, contentDescription = "Draft actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete draft", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(AppIcons.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; confirmDelete = true }
                    )
                }
            }
        }
    }
    if (confirmDelete) SchedulerAlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete draft?") },
        text = { Text("Delete your unsaved changes for $dateLabel?") },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; onDelete() }) {
                Text("Delete draft", color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
private fun WorkbookContinueButton(onNext: () -> Unit, canContinue: Boolean, label: String = "Continue to assignments") {
    Button(
        onClick = onNext,
        enabled = canContinue,
        modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = Forest),
        contentPadding = WorkflowActionPadding
    ) {
        Text(label, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WorkflowHeading(title: String, step: Int, showProgress: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeading(title)
        if (showProgress) {
            val colors = MaterialTheme.colorScheme
            Surface(
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                shape = CircleShape
            ) {
                Text(
                    "Step $step of 3",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) { index ->
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(CircleShape)
                            .background(
                                if (index < step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkbookWeekCard(
    weekLabel: String,
    readOnly: Boolean,
    onThisWeek: (() -> Unit)?,
    onPickDate: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    SchedulerSection {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Meeting week",
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            if (onThisWeek != null && !readOnly) TextButton(onClick = onThisWeek) { Text("This week") }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer
        ) {
            val dateAction = if (readOnly) Modifier else Modifier.clickable(
                role = Role.Button,
                onClickLabel = "Change meeting week",
                onClick = onPickDate
            )
            Row(
                Modifier.then(dateAction).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(weekLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (!readOnly) Icon(AppIcons.Edit, contentDescription = null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium,
    errorMessage: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val interactions = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val fieldColors = OutlinedTextFieldDefaults.colors()
    val isError = errorMessage != null
    val labelOffset = with(LocalDensity.current) { (MaterialTheme.typography.bodySmall.lineHeight / 2).toDp() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .semantics(mergeDescendants = true) { if (errorMessage != null) error(errorMessage) }
            .padding(top = labelOffset)
            .defaultMinSize(minHeight = 46.dp),
        enabled = enabled,
        textStyle = textStyle.copy(color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)),
        keyboardOptions = keyboardOptions,
        singleLine = singleLine,
        cursorBrush = SolidColor(if (isError) colors.error else colors.primary),
        interactionSource = interactions
    ) { innerTextField ->
        OutlinedTextFieldDefaults.DecorationBox(
            value = value,
            innerTextField = innerTextField,
            enabled = enabled,
            singleLine = singleLine,
            visualTransformation = VisualTransformation.None,
            interactionSource = interactions,
            isError = isError,
            label = { Text(label) },
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            supportingText = if (errorMessage != null) ({ Text(errorMessage) }) else null,
            colors = fieldColors,
            contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 10.dp, bottom = 9.dp),
            container = {
                OutlinedTextFieldDefaults.Container(enabled, isError, interactions, colors = fieldColors, shape = shape)
            }
        )
    }
}

@Composable
private fun MeetingDetailsFields(
    bible: String,
    onBible: (String) -> Unit,
    openingSong: String,
    onOpeningSong: (String) -> Unit,
    closingSong: String,
    onClosingSong: (String) -> Unit,
    readOnly: Boolean,
    closingPrayer: String = "",
    onClosingPrayer: ((String) -> Unit)? = null
) {
    fun songError(value: String) =
        if (value.isNotBlank() && (value.toIntOrNull() ?: 0) <= 0) "Enter a positive song number" else null
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    val shape = MaterialTheme.shapes.large
    SchedulerSection {
        Text(
            "Meeting details",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium
        )
        CompactOutlinedField(
            bible, onBible, "Bible reading", modifier = Modifier.fillMaxWidth(),
            enabled = !readOnly, singleLine = false, shape = shape, textStyle = style
        )
        AdaptivePair(
            { field -> CompactOutlinedField(
                openingSong, onOpeningSong, "Opening song", modifier = field, enabled = !readOnly,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                errorMessage = songError(openingSong), shape = shape, textStyle = style
            ) },
            { field -> CompactOutlinedField(
                closingSong, onClosingSong, "Closing song", modifier = field, enabled = !readOnly,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                errorMessage = songError(closingSong), shape = shape, textStyle = style
            ) }
        )
        if (onClosingPrayer != null) {
            CompactOutlinedField(
                closingPrayer, onClosingPrayer, "Closing prayer (optional · defaults to Chairman)",
                modifier = Modifier.fillMaxWidth(), enabled = !readOnly,
                singleLine = true, shape = shape, textStyle = style
            )
        }
    }
}

@Composable
private fun WorkbookProgramCard(
    workbookStatus: String,
    workbookBusy: Boolean,
    workbookCaptureLog: List<String>,
    fetchError: Boolean,
    canImport: Boolean,
    onImport: () -> Unit,
    primaryActionLabel: String? = null,
    extraActions: @Composable () -> Unit = {}
) {
    M3Card {
        Column {
            Text("Weekly program", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() })
            Text("From JW.ORG", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (workbookBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            workbookStatus,
            modifier = Modifier.clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = if (workbookBusy) "Capturing workbook" else workbookStatus
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (fetchError) MaterialTheme.colorScheme.error else Muted
        )
        if (canImport) {
            FilledTonalButton(
                onClick = onImport,
                enabled = !workbookBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        workbookBusy -> "Capturing workbook…"
                        fetchError -> "Retry capture"
                        else -> primaryActionLabel ?: "Refresh weekly program"
                    }
                )
            }
        }
        extraActions()
        Surface(
            color = if (IsDarkPalette) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (workbookBusy) "CAPTURE LOG · RUNNING" else "CAPTURE LOG", color = Forest, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                }
                if (workbookCaptureLog.isEmpty()) Text(
                    "Ready to capture the selected meeting week.",
                    color = Muted, style = MaterialTheme.typography.bodySmall
                )
                workbookCaptureLog.takeLast(6).forEach { line ->
                    Text(
                        "› $line",
                        color = if (line.startsWith("ERROR")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = Int.MAX_VALUE
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailsScreen(
    modifier: Modifier,
    weekLabel: String,
    hasProgram: Boolean,
    workbookStatus: String,
    workbookBusy: Boolean,
    workbookCaptureLog: List<String>,
    canContinue: Boolean,
    participantsLoadFailed: Boolean,
    rosterEmpty: Boolean,
    onRetryParticipants: () -> Unit,
    canContinueToAssignments: Boolean,
    readOnly: Boolean,
    isCurrentWeek: Boolean,
    onThisWeek: () -> Unit,
    onPickDate: () -> Unit,
    onImport: () -> Unit,
    onNext: () -> Unit,
    studioSteps: List<Pair<Screen, String>> = emptyList(),
    onNavigateStep: ((Screen) -> Unit)? = null
) {
    val workbookActions: (@Composable ColumnScope.() -> Unit)? = if (canContinueToAssignments) {
        {
            WorkbookContinueButton(
                onNext = onNext,
                canContinue = canContinue,
                label = when {
                    workbookBusy -> "Loading weekly program…"
                    !hasProgram -> "Load the weekly program to continue"
                    rosterEmpty -> "Participants needed"
                    !canContinue -> "Loading participants…"
                    else -> "Continue to assignments"
                }
            )
        }
    } else null
    WorkflowPage(modifier, actions = workbookActions) {
        if (studioSteps.size > 1 && onNavigateStep != null) {
            ScheduleStudioStepper(Screen.DETAILS, studioSteps, onNavigateStep)
        } else {
            WorkflowHeading("Workbook", 1, showProgress = canContinueToAssignments)
        }
        WorkbookWeekCard(weekLabel, readOnly, if (isCurrentWeek) null else onThisWeek, onPickDate)
        val fetchError = !workbookBusy && (workbookCaptureLog.lastOrNull()?.startsWith("ERROR") == true || workbookStatus.contains("hindi", ignoreCase = true) || workbookStatus.contains("wala", ignoreCase = true) || workbookStatus.contains("permission", ignoreCase = true))
        WorkbookProgramCard(
            workbookStatus = workbookStatus.removePrefix("✓ "),
            workbookBusy = workbookBusy,
            workbookCaptureLog = workbookCaptureLog,
            fetchError = fetchError,
            canImport = !readOnly,
            onImport = onImport,
            primaryActionLabel = if (hasProgram) null else "Capture workbook"
        )
        if (canContinueToAssignments && (participantsLoadFailed || rosterEmpty)) {
            M3Card {
                Text(when {
                    !participantsLoadFailed -> "Add participants before assigning meeting parts."
                    rosterEmpty -> "Couldn’t load participants. Retry to get the roster."
                    else -> "Couldn’t refresh participants. You can continue with your saved roster."
                },
                    style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRetryParticipants) { Text("Retry participant sync") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssignmentsScreen(
    modifier: Modifier,
    parts: List<Assignment>,
    participants: List<Participant>,
    rotation: Map<Int, ParticipantRotation>,
    rotationBusy: Boolean,
    rotationError: String?,
    chairman: String,
    openingPrayer: String,
    adviser: String,
    audienceGroup: String,
    isAdmin: Boolean,
    readOnly: Boolean,
    canContinueExport: Boolean,
    cloudSaveBusy: Boolean,
    cloudSaveFeedback: Pair<String, Boolean>?,
    onRole: (String, String) -> Unit,
    onAssign: (Int, String, String) -> Unit,
    onSaveCloud: () -> Unit,
    onContinueExport: () -> Unit,
    saveToDevice: Boolean = false,
    meetingLabel: String? = null,
    closingPrayer: String = "",
    studioSteps: List<Pair<Screen, String>> = emptyList(),
    onNavigateStep: ((Screen) -> Unit)? = null,
    onSmartFill: (() -> Unit)? = null,
    livePreviewPane: (@Composable () -> Unit)? = null,
    meetingDetails: @Composable () -> Unit
) {
    val eligible = participants.filter { it.enabled }
    val firstMissingSlot = missingAssignmentTargets(parts, chairman, openingPrayer, adviser).firstOrNull()
    var saveValidationRequested by rememberSaveable(meetingLabel) { mutableStateOf(false) }
    var missingOnly by rememberSaveable(meetingLabel) { mutableStateOf(false) }
    var hallFilter by rememberSaveable(meetingLabel) { mutableStateOf("both") }
    val completion = remember(parts.toList(), chairman, openingPrayer) {
        computeAssignmentCompletion(parts, chairman, openingPrayer)
    }
    val hasDualParts = remember(parts.toList()) { parts.any { isDualHallPart(it) } }
    val jumpScope = rememberCoroutineScope()
    val jumpTargets = remember(parts.size) {
        buildMap {
            listOf("chairman", "opening_prayer", "adviser").forEach { put(it, BringIntoViewRequester()) }
            parts.indices.forEach { index ->
                listOf("main", "assistant", "secondary", "secondaryAssistant").forEach { slot ->
                    put("$index:$slot", BringIntoViewRequester())
                }
            }
        }
    }
    val jumpToFirstMissing: () -> Unit = {
        firstMissingSlot?.let { slot ->
            jumpScope.launch { jumpTargets[slot.key]?.bringIntoView() }
        }
    }
    val selectedNames = buildSet {
        listOf(chairman, openingPrayer, adviser).forEach { name ->
            name.trim().takeIf { it.isNotEmpty() }?.let { add(it.lowercase(Locale.ROOT)) }
        }
        parts.forEach { part ->
            listOf(part.person, part.assistant, part.secondaryAssignee, part.secondaryAssistant).forEach { name ->
                name.trim().takeIf { it.isNotEmpty() }?.let { add(it.lowercase(Locale.ROOT)) }
            }
        }
    }
    val assignmentActions: (@Composable ColumnScope.() -> Unit)? = if ((isAdmin && !readOnly) || canContinueExport) {
        {
            if (isAdmin && !readOnly) {
                OutlinedButton(
                    onClick = {
                        saveValidationRequested = true
                        onSaveCloud()
                    },
                    enabled = !cloudSaveBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = WorkflowActionPadding
                ) {
                    if (cloudSaveBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Forest)
                    else Icon(if (saveToDevice) AppIcons.Check else AppIcons.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (saveToDevice) "Save to Device" else if (cloudSaveBusy) "Saving to Cloud…" else "Save to Cloud",
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (firstMissingSlot != null) Text(
                    "Some assignment slots are still empty — you can save now and finish later.",
                    color = Muted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall
                )
                cloudSaveFeedback?.let { (message, success) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(
                            if (success) AppIcons.CheckCircle else AppIcons.ErrorOutline,
                            contentDescription = null,
                            tint = if (success) Forest else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            message,
                            modifier = Modifier.weight(1f).heightIn(max = 60.dp)
                                .verticalScroll(rememberScrollState())
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            color = if (success) Forest else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            if (canContinueExport) Button(
                onClick = onContinueExport,
                modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight),
                shape = MaterialTheme.shapes.medium,
                contentPadding = WorkflowActionPadding,
                colors = ButtonDefaults.buttonColors(containerColor = Forest)
            ) {
                Text("Continue to Export", textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            }
        }
    } else null
    val useSplitPane = isExpandedScreen() && livePreviewPane != null
    val editorBody: @Composable (Modifier) -> Unit = { editorModifier ->
        WorkflowPage(editorModifier, actions = assignmentActions) {
        if (studioSteps.size > 1 && onNavigateStep != null) {
            ScheduleStudioStepper(Screen.ASSIGNMENTS, studioSteps, onNavigateStep, badgeText = "${completion.filled}/${completion.total}")
        } else {
            WorkflowHeading("Assignments", 2)
        }
        meetingLabel?.let { MeetingScheduleContext(it, showCalendarIcon = false) }
        SmartFillControlBar(
            completion = completion,
            missingOnly = missingOnly,
            hallFilter = hallFilter,
            hasDualParts = hasDualParts,
            canEdit = !readOnly && onSmartFill != null,
            onSmartFill = { onSmartFill?.invoke() },
            onToggleMissingOnly = { missingOnly = !missingOnly },
            onHallFilterChange = { hallFilter = it }
        )
        meetingDetails()
        if (rotationBusy || rotationError != null) {
            Text(
                if (rotationBusy) "Loading participant rotation for this week…" else "Could not load participant rotation: $rotationError",
                color = if (rotationError != null) MaterialTheme.colorScheme.error else Muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Card(shape = MaterialTheme.shapes.medium, colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant), border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=10.dp), verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text("Meeting roles", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text("Closing prayer · ${closingPrayer.ifBlank { chairman.ifBlank { "Chairman" } }}", color = Muted, style = MaterialTheme.typography.bodySmall)
                AdaptivePair(
                    { field -> SlotPicker("Chairman",chairman,eligible.filter { it.isAppointedBrother() },field,rotation,enabled=!readOnly,excludedNames=selectedNames, jumpRequester = jumpTargets["chairman"]){onRole("chairman",it)} },
                    { field -> SlotPicker("Opening prayer",openingPrayer,eligible.filter { it.isBrother() && !it.unbaptized },field,rotation,enabled=!readOnly,excludedNames=selectedNames, jumpRequester = jumpTargets["opening_prayer"]){onRole("opening_prayer",it)} }
                )
                AdaptivePair(
                    { field -> SlotPicker("Adviser",adviser,eligible.filter { it.isAppointedBrother() },field,rotation,enabled=!readOnly,excludedNames=selectedNames, jumpRequester = jumpTargets["adviser"]){onRole("adviser",it)} },
                    { field -> SlotPicker("Audience group",audienceGroup,(1..9).map { Participant("Group $it") },field,rotation,enabled=!readOnly){onRole("audience_group",it)} }
                )
            }
        }
        var sectionStart = 0
        while (sectionStart < parts.size) {
            val section = parts[sectionStart].section
            val first = sectionStart
            while (sectionStart < parts.size && parts[sectionStart].section == section) sectionStart++
            val indices = (first until sectionStart).filter { idx ->
                if (!missingOnly) true
                else {
                    val p = parts[idx]
                    val dual = isDualHallPart(p)
                    when {
                        dual && hallFilter == "second" -> p.secondaryAssignee.isBlank() || (p.hasSecondaryAssistant && p.secondaryAssistant.isBlank())
                        dual && hallFilter == "main" -> p.person.isBlank() || (p.hasAssistant && p.assistant.isBlank())
                        dual -> p.person.isBlank() || p.secondaryAssignee.isBlank() || (p.hasAssistant && p.assistant.isBlank()) || (p.hasSecondaryAssistant && p.secondaryAssistant.isBlank())
                        else -> p.person.isBlank() || (p.hasAssistant && p.assistant.isBlank())
                    }
                }
            }
            if (indices.isEmpty()) continue
            val sectionColor = when (section) {
                "treasures" -> Color(0xFF2A6B77)
                "ministry" -> Color(0xFF9B6D17)
                "living" -> Color(0xFF942926)
                else -> MaterialTheme.colorScheme.primary
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().background(sectionColor).padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                        Text(
                            when (section) {
                                "treasures" -> "Kayamanan Mula sa Salita ng Diyos"
                                "ministry" -> "Maging Mahusay sa Ministeryo"
                                "living" -> "Pamumuhay Bilang Kristiyano"
                                else -> "Mga Bahagi ng Pulong"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        indices.forEachIndexed { pos, index ->
                            if (pos > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AssignmentPicker(index, parts[index], participants, rotation, readOnly, selectedNames,
                                useLocalClock = saveToDevice, jumpTargets = jumpTargets, hallFilter = hallFilter) { slot, name -> onAssign(index, slot, name) }
                        }
                    }
                }
            }
        }
        if (missingOnly && completion.missing == 0) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("All slots are filled", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("Ready to continue to Preview & Export.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f))
                }
            }
        }
    }
    }
    if (useSplitPane && livePreviewPane != null) {
        Row(modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            editorBody(Modifier.weight(1.06f).fillMaxHeight())
            Surface(
                modifier = Modifier.weight(0.94f).fillMaxHeight().padding(vertical = 12.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    livePreviewPane()
                }
            }
        }
    } else {
        editorBody(modifier)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssignmentPicker(index: Int, part: Assignment, participants: List<Participant>, rotation: Map<Int, ParticipantRotation>, readOnly:Boolean, excludedNames: Set<String> = emptySet(), useLocalClock: Boolean = false, jumpTargets: Map<String, BringIntoViewRequester> = emptyMap(), hallFilter: String = "both", onAssign: (String,String) -> Unit) {
    val displayTitle = assignmentPartTitle(part.title)
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val darkBadges = IsDarkPalette
            val badgeColors = when (part.section) {
                "ministry" -> if (darkBadges) Color(0xFF5C4300) to Color(0xFFFFD782) else Color(0xFFFFD782) to Color(0xFF513A00)
                "living" -> if (darkBadges) Color(0xFF63342F) to Color(0xFFFFB8AE) else Color(0xFFFFB8AE) to Color(0xFF652F2A)
                else -> if (darkBadges) Color(0xFF164C50) to Color(0xFF9DE2E0) else Color(0xFFB7E7E4) to Color(0xFF12494B)
            }
            Box(Modifier.size(30.dp).background(badgeColors.first, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Text("${part.id.takeIf { it>0 } ?: index+1}", color = badgeColors.second, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) { Text(displayTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium); Text(listOf(if (useLocalClock) formatLocalMeetingTime(part.time) else part.time, part.duration, part.detail).filter{it.isNotBlank()}.joinToString(" · "), color = Muted, style = MaterialTheme.typography.bodySmall) }
        }
        val title = displayTitle.lowercase(Locale.ROOT)
        val bibleReading = title.contains("pagbabasa ng bibliya")
        val bibleStudy = title.contains("pag-aaral ng kongregasyon sa bibliya")
        val what = title.contains("ano ang sasabihin mo")
        val qualified=!what && (part.section=="living" || (part.section=="treasures" && !bibleReading))
        val eligible = participants.filter { it.enabled }
        val brothers = eligible.filter { it.isBrother() && !it.unbaptized }
        val elders = brothers.filter { it.isAppointedBrother() }
        // Bible Reading is a student part. The Congregation Bible Study reader uses a separate rule.
        val bibleReaders = eligible.filter { it.isBrother() }
        if (part.isChairmanTalk()) {
            SlotPicker(
                "Main Hall", part.person, eligible, rotation = rotation, enabled = !readOnly,
                excludedNames = excludedNames, jumpRequester = jumpTargets["$index:main"]
            ) { onAssign("main", it) }
        } else if(bibleStudy) {
            AdaptivePair(
                { field -> SlotPicker("Conductor", part.person, elders, field, rotation, enabled = !readOnly, excludedNames = excludedNames, jumpRequester = jumpTargets["$index:main"]) { onAssign("main", it) } },
                { field -> SlotPicker("Reader", part.assistant, brothers, field, rotation, enabled = !readOnly, excludedNames = excludedNames, jumpRequester = jumpTargets["$index:assistant"]) { onAssign("assistant", it) } }
            )
        } else if((part.section=="ministry"&&!what)||bibleReading) {
            val speakers = if (bibleReading) bibleReaders else eligible
            val unavailable = if (bibleReading) participants else emptyList()
            val showMain = hallFilter != "second"
            val showSecond = hallFilter != "main"
            val mainBlock: @Composable (Modifier) -> Unit = { field ->
                Column(field, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SlotPicker("Main Hall", part.person, speakers, rotation = rotation, enabled = !readOnly,
                        excludedNames = excludedNames, unavailableChoices = unavailable, jumpRequester = jumpTargets["$index:main"]) { onAssign("main", it) }
                    if (part.hasAssistant) {
                        SlotPicker("Assistant", part.assistant, eligible, rotation = rotation, enabled = !readOnly,
                            excludedNames = excludedNames, jumpRequester = jumpTargets["$index:assistant"]) { onAssign("assistant", it) }
                    }
                }
            }
            val secondBlock: @Composable (Modifier) -> Unit = { field ->
                Column(field, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SlotPicker("Second Hall", part.secondaryAssignee, speakers, rotation = rotation, enabled = !readOnly,
                        excludedNames = excludedNames, unavailableChoices = unavailable, jumpRequester = jumpTargets["$index:secondary"]) { onAssign("secondary", it) }
                    if (part.hasSecondaryAssistant) {
                        SlotPicker("Assistant", part.secondaryAssistant, eligible, rotation = rotation, enabled = !readOnly,
                            excludedNames = excludedNames, jumpRequester = jumpTargets["$index:secondaryAssistant"]) { onAssign("secondaryAssistant", it) }
                    }
                }
            }
            when {
                showMain && showSecond -> AdaptivePair(first = mainBlock, second = secondBlock)
                showMain -> mainBlock(Modifier.fillMaxWidth())
                else -> secondBlock(Modifier.fillMaxWidth())
            }
        } else {
            SlotPicker(if(what) "Brother" else if(qualified) "Qualified brother" else "Participant",part.person,if(what) eligible.filter { it.isBrother() } else if(qualified) elders else eligible,rotation=rotation,enabled=!readOnly,excludedNames=excludedNames, jumpRequester = jumpTargets["$index:main"]){onAssign("main",it)}
            if(part.hasAssistant&&!what) SlotPicker("Assistant",part.assistant,eligible,rotation=rotation,enabled=!readOnly,excludedNames=excludedNames, jumpRequester = jumpTargets["$index:assistant"]){onAssign("assistant",it)}
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SlotPicker(
    label: String,
    value: String,
    choices: List<Participant>,
    modifier: Modifier = Modifier,
    rotation: Map<Int, ParticipantRotation> = emptyMap(),
    enabled: Boolean = true,
    excludedNames: Set<String> = emptySet(),
    unavailableChoices: List<Participant> = emptyList(),
    jumpRequester: BringIntoViewRequester? = null,
    onPick: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Participant?>(null) }
    val orderedChoices = remember(choices, rotation) {
        choices.sortedWith(
            compareBy<Participant> { if (it.isAppointedBrother()) 7 else rotationPriorityRank(rotation[it.id]) }
                .thenBy { rotation[it.id]?.totalThisMonth ?: 0 }
                .thenBy { it.name.trim().lowercase(Locale.ROOT) }
        )
    }
    val currentName = value.trim().lowercase(Locale.ROOT)
    val filteredChoices = remember(orderedChoices, excludedNames, currentName, searchQuery) {
        val normalizedQuery = searchQuery.trim()
        orderedChoices.filter {
            val key = it.name.trim().lowercase(Locale.ROOT)
            (key !in excludedNames || key == currentName) && it.name.contains(normalizedQuery, ignoreCase = true)
        }
    }
    val query = searchQuery.trim()
    val unavailableMatches = if (query.isNotEmpty()) unavailableChoices.mapNotNull { participant ->
        val nameKey = participant.name.trim().lowercase(Locale.ROOT)
        if (!participant.name.contains(query, ignoreCase = true)) return@mapNotNull null
        val reason = when {
            !participant.enabled -> "Inactive participant"
            participant.gender.isBlank() || participant.gender.equals("unspecified", true) ->
                "Set Brother / Sister status in Participants"
            !participant.isBrother() -> "This part requires a brother"
            nameKey != currentName && nameKey in excludedNames -> "Already assigned this meeting"
            else -> return@mapNotNull null
        }
        participant.name to reason
    } else emptyList()
    val targetModifier = if (jumpRequester == null) Modifier else Modifier.bringIntoViewRequester(jumpRequester)
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(modifier.then(targetModifier).padding(top = 3.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(
            onClick = { if (enabled) { searchQuery = ""; expanded = true } },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp).heightIn(min = 40.dp * fontScale),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = if (value.isBlank() && enabled) ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
            ) else ButtonDefaults.outlinedButtonColors()
        ) {
            Text(
                value.ifBlank { "Tap to assign" },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
                color = if (value.isBlank()) Muted else Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (expanded) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { expanded = false; searchQuery = "" },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 18.dp).padding(bottom = 20.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SMART PICKER · ROTATION ORDER", style = MaterialTheme.typography.labelSmall, color = Forest, fontWeight = FontWeight.Bold)
                        Text("Select $label", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { expanded = false; searchQuery = "" }) {
                        Icon(AppIcons.Close, contentDescription = "Close participant picker", tint = Muted)
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    placeholder = { Text(if (choices.isNotEmpty() && choices.all { it.isAppointedBrother() }) "Search qualified brother" else "Search by name") },
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = Forest) },
                    trailingIcon = if (searchQuery.isNotBlank()) ({
                        IconButton(onClick = { searchQuery = "" }) { Icon(AppIcons.Close, contentDescription = "Clear search") }
                    }) else null,
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = enabled) { onPick(""); expanded = false; searchQuery = "" }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(AppIcons.Close, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                    Text("Unassigned", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (value.isBlank()) Icon(AppIcons.Check, contentDescription = "Currently unassigned", tint = Forest, modifier = Modifier.size(18.dp))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (unavailableMatches.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        unavailableMatches.forEach { (name, reason) ->
                            Text("$name · $reason", color = Muted, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
                if (filteredChoices.isEmpty() && unavailableMatches.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text(if (query.isBlank()) "No participants available." else "No matching participants.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(filteredChoices, key = { _, participant -> if (participant.id > 0) "id:${participant.id}" else "name:${participant.name.lowercase(Locale.ROOT)}" }) { _, participant ->
                            val rawStat = rotation[participant.id]
                            val stat = rawStat?.takeUnless { participant.isAppointedBrother() || it.exempt }
                            val selected = participant.name.equals(value, ignoreCase = true)
                            val badgeText = when {
                                participant.isAppointedBrother() || rawStat?.exempt == true -> "Exempt"
                                rawStat == null -> null
                                rawStat.neverAssigned -> "Priority"
                                rawStat.totalThisMonth > 0 -> "${rawStat.totalThisMonth} this mo"
                                !rawStat.eligible -> "After ${rotationShortDate(rawStat.nextEligibleDate.orEmpty())}"
                                else -> "Available"
                            }
                            val badgeColors = when {
                                badgeText == "Priority" || badgeText == "Available" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                badgeText?.endsWith("this mo") == true -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh to Muted
                            }
                            val metaLine = buildList {
                                add(appointmentLabel(participant.appointment))
                                if (participant.isRegularPioneer) add("Pioneer")
                                rawStat?.lastAssignmentDate?.takeIf { it.isNotBlank() }?.let { add("Last ${rotationShortDate(it)}") }
                            }.joinToString(" · ")
                            Surface(
                                onClick = {
                                    if (enabled) {
                                        expanded = false
                                        searchQuery = ""
                                        if (stat != null && (stat.totalThisMonth > 0 || !stat.eligible)) pending = participant
                                        else onPick(participant.name)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        Modifier.size(36.dp).clip(CircleShape).background(
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                                        ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            memberInitials(participant.name),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else Forest
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(participant.name, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else Ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (metaLine.isNotBlank()) {
                                            Text(metaLine, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    badgeText?.let { text ->
                                        Surface(shape = CircleShape, color = badgeColors.first) {
                                            Text(text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = badgeColors.second)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pending?.let { participant ->
        val stat = rotation[participant.id]
        SchedulerAlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Check assignment") },
            text = {
                val message = when {
                    stat == null -> "Continue assigning ${participant.name}?"
                    stat.totalThisMonth > 0 -> "${participant.name} already has a part this month. Do you want to assign them again?"
                    else -> "${participant.name} is still within the rotation interval${stat.nextEligibleDate?.let { ". Suggested next turn: ${rotationShortDate(it)}" } ?: ""}. Continue anyway?"
                }
                Text(message)
            },
            confirmButton = {
                TextButton(onClick = { onPick(participant.name); pending = null }) { Text("Assign anyway") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null; expanded = true; searchQuery = "" }) { Text("Choose another") }
            }
        )
    }
}

private fun rotationShortDate(value: String): String = runCatching {
    LocalDate.parse(value).format(DateTimeFormatter.ofPattern("MMM d", Locale("en", "PH")))
}.getOrDefault(value)

@Composable
private fun PreviewScreen(modifier: Modifier, weekStart:String, bible:String, openingSong:String, closingSong:String, parts:List<Assignment>, chairman:String, openingPrayer:String, adviser:String, audienceGroup:String, previewWebView:MutableState<WebView?>, allowExport:Boolean, exportBusyType:String?, onExportText:()->Unit, onPng:()->Unit, onAssignmentSlipImages:()->Unit, useLocalClock: Boolean = false, meetingLabel: String? = null, closingPrayer: String = "", studioSteps: List<Pair<Screen, String>> = emptyList(), onNavigateStep: ((Screen) -> Unit)? = null, onShareSelectedSlips: ((List<AssignmentSlip>) -> Unit)? = null) {
    val context = LocalContext.current
    val html=remember(weekStart,bible,openingSong,closingSong,parts.toList(),chairman,openingPrayer,adviser,audienceGroup,useLocalClock,closingPrayer) {
        buildOfficialScheduleHtml(context, weekStart,bible,openingSong,closingSong,parts,chairman,openingPrayer,adviser,audienceGroup,exportMode=true,useLocalClock=useLocalClock,closingPrayer=closingPrayer)
    }
    val chatText = remember(weekStart, bible, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, useLocalClock, closingPrayer) {
        buildOfficialScheduleText(weekStart, bible, openingSong, closingSong, parts.toList(), chairman, openingPrayer, adviser, audienceGroup, useLocalClock = useLocalClock, closingPrayer = closingPrayer)
    }
    val previewSlips = remember(weekStart, parts.toList(), chairman, openingPrayer, adviser, closingPrayer) {
        val date = runCatching { LocalDate.parse(weekStart).plusDays(3) }.getOrNull()
        if (date != null) buildAssignmentSlips(date, parts.toList(), chairman, openingPrayer, adviser, closingPrayer) else emptyList()
    }
    var selectedSlipIndices by remember(previewSlips) { mutableStateOf(previewSlips.indices.toSet()) }
    var selectedTab by rememberSaveable(weekStart) { mutableStateOf("sheet") }
    var readerOpen by rememberSaveable(weekStart) { mutableStateOf(false) }
    var renderAttempt by remember(html) { mutableIntStateOf(0) }
    var previewReady by remember(html, renderAttempt) { mutableStateOf(false) }
    var previewFailed by remember(html, renderAttempt) { mutableStateOf(false) }
    LaunchedEffect(html, renderAttempt) {
        delay(10_000)
        if (!previewReady) previewFailed = true
    }
    val pageAspect = SCHEDULE_EXPORT_WIDTH_PX.toFloat() / SCHEDULE_EXPORT_HEIGHT_PX
    val sharePngAction: (@Composable ColumnScope.() -> Unit)? = if (allowExport) {
        {
            Button(
                onClick = when (selectedTab) {
                    "slips" -> {
                        {
                            val chosen = previewSlips.filterIndexed { index, _ -> index in selectedSlipIndices }
                            if (onShareSelectedSlips != null) onShareSelectedSlips(chosen)
                            else onAssignmentSlipImages()
                        }
                    }
                    "text" -> onExportText
                    else -> onPng
                },
                enabled = exportBusyType == null && when (selectedTab) {
                    "slips" -> selectedSlipIndices.isNotEmpty()
                    "text" -> true
                    else -> previewReady && !previewFailed
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight),
                shape = MaterialTheme.shapes.medium,
                contentPadding = WorkflowActionPadding
            ) {
                Icon(
                    when (selectedTab) {
                        "slips" -> AppIcons.Assignment
                        "text" -> AppIcons.Description
                        else -> AppIcons.Share
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when (selectedTab) {
                        "slips" -> when {
                            selectedSlipIndices.isEmpty() -> "Select slips to share"
                            selectedSlipIndices.size == previewSlips.size -> "Share all ${previewSlips.size} slips"
                            else -> "Share ${selectedSlipIndices.size} selected slip(s)"
                        }
                        "text" -> "Share chat text"
                        else -> "Share PNG"
                    },
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    } else null
    WorkflowPage(modifier, actions = sharePngAction, pinActionsMinHeight = 300.dp) {
        if (studioSteps.size > 1 && onNavigateStep != null) {
            ScheduleStudioStepper(Screen.PREVIEW, studioSteps, onNavigateStep)
        } else {
            WorkflowHeading("Preview & Export", 3)
        }
        meetingLabel?.let { MeetingScheduleContext(it) }
        PreviewFormatTabs(selected = selectedTab, slipCount = previewSlips.size, onSelect = { selectedTab = it })
        if (selectedTab == "sheet" && (exportBusyType != null || (!previewReady && !previewFailed))) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ForestContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = Forest)
                    Text(
                        when (exportBusyType) {
                            "png" -> "Preparing the schedule image…"
                            "text" -> "Preparing the schedule text…"
                            "slips_image" -> "Preparing assignment slip images…"
                            else -> "Loading the schedule preview…"
                        },
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        when (selectedTab) {
            "slips" -> InlineSlipsPreview(
                slips = previewSlips,
                selectedIndices = selectedSlipIndices,
                onToggleSlip = if (onShareSelectedSlips != null) ({ idx ->
                    selectedSlipIndices = if (idx in selectedSlipIndices) selectedSlipIndices - idx else selectedSlipIndices + idx
                }) else null,
                onSelectAll = if (onShareSelectedSlips != null) ({ selectedSlipIndices = previewSlips.indices.toSet() }) else null,
                onClearAll = if (onShareSelectedSlips != null) ({ selectedSlipIndices = emptySet() }) else null
            )
            "text" -> InlineChatTextPreview(
                text = chatText,
                onCopy = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Meeting Schedule", chatText))
                    android.widget.Toast.makeText(context, "Schedule text copied!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onShare = if (allowExport) onExportText else null
            )
            else -> {
                SchedulerSection {
                    FilledTonalButton(
                        onClick = { readerOpen = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)
                    ) {
                        Icon(AppIcons.AutoStories, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Read schedule")
                    }
                    if (allowExport) {
                        val hasAssignmentSlips = previewSlips.isNotEmpty()
                        AdaptivePair(
                            { field ->
                                OutlinedButton(onClick = onExportText, enabled = exportBusyType == null,
                                    modifier = field.heightIn(min = SchedulerActionHeight)) {
                                    Icon(AppIcons.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Export text", textAlign = TextAlign.Center)
                                }
                            },
                            { field ->
                                OutlinedButton(onClick = onAssignmentSlipImages, enabled = exportBusyType == null && hasAssignmentSlips,
                                    modifier = field.heightIn(min = SchedulerActionHeight)) {
                                    Icon(AppIcons.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share assignment slips", textAlign = TextAlign.Center)
                                }
                            }
                        )
                    }
                }
                if (previewFailed) {
                    M3Card {
                        Text("Preview couldn’t load", style = MaterialTheme.typography.titleMedium)
                        Text("Try rendering this schedule again.", color = Muted)
                        TextButton(onClick = { renderAttempt++ }) { Text("Retry preview") }
                    }
                } else {
                    key(renderAttempt) {
                        Surface(
                            color = Color.White, contentColor = Color(0xFF171717),
                            shape = MaterialTheme.shapes.small, shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth().aspectRatio(pageAspect)
                        ) {
                            OfficialScheduleWebPreview(
                                html, previewWebView, Modifier.fillMaxSize(),
                                onPreviewFailed = { previewFailed = true }
                            ) { if (!previewFailed) previewReady = true }
                        }
                    }
                }
            }
        }
    }
    if (readerOpen) {
        val readerHtml = remember(html) {
            buildOfficialScheduleHtml(
                context, weekStart, bible, openingSong, closingSong, parts, chairman,
                openingPrayer, adviser, audienceGroup, useLocalClock = useLocalClock, readerMode = true
            )
        }
        ScheduleReaderDialog(readerHtml) { readerOpen = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleReaderDialog(html: String, onDismiss: () -> Unit) {
    val readerWebView = remember { mutableStateOf<WebView?>(null) }
    var failed by remember(html) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                TopAppBar(
                    title = { Text("Meeting schedule") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(AppIcons.ArrowBack, contentDescription = "Back to Preview & Export")
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )
                if (failed) {
                    Text("Couldn’t load the schedule.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                } else {
                    OfficialScheduleWebPreview(
                        html, readerWebView, Modifier.weight(1f).fillMaxWidth(),
                        onPreviewFailed = { failed = true }, fitPage = false
                    ) {}
                }
            }
        }
    }
}

@Composable
private fun SavedSchedulePreviewDialog(title: String, html: String?, onDismiss: () -> Unit) {
    val pageAspect = SCHEDULE_EXPORT_WIDTH_PX.toFloat() / SCHEDULE_EXPORT_HEIGHT_PX
    val previewView = remember { mutableStateOf<WebView?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val configuration = LocalConfiguration.current
        val pageWidth = minOf(
            (configuration.screenWidthDp.dp - 56.dp).coerceAtLeast(1.dp),
            configuration.screenHeightDp.dp * 0.72f * pageAspect,
            580.dp
        )
        Surface(
            modifier = Modifier.width(pageWidth + 24.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onDismiss) {
                        Icon(AppIcons.Close, contentDescription = "Close preview")
                    }
                }
                Surface(
                    color = Color.White,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.width(pageWidth).aspectRatio(pageAspect)
                ) {
                    if (html == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Forest)
                        }
                    } else {
                        OfficialScheduleWebPreview(html, previewView, Modifier.fillMaxSize()) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficialScheduleWebPreview(
    html: String,
    previewWebView: MutableState<WebView?>,
    modifier: Modifier = Modifier,
    onPreviewFailed: () -> Unit = {},
    fitPage: Boolean = true,
    onPageRendered: () -> Unit
) {
    val pageRendered by rememberUpdatedState(onPageRendered)
    val previewFailed by rememberUpdatedState(onPreviewFailed)
    val readerTextZoom = (LocalDensity.current.fontScale * 100).toInt().coerceAtLeast(1)
    var measuredWidthPx by remember { mutableIntStateOf(0) }
    AndroidView(
        factory = { context -> WebView(context).apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            setBackgroundColor(android.graphics.Color.WHITE)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.loadsImagesAutomatically = true
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            tag = ""
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean = true
                override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest, error: android.webkit.WebResourceError) {
                    if (request.isForMainFrame) previewFailed()
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    if (!fitPage) {
                        pageRendered()
                        return
                    }
                    fitScheduleWebView(
                        view = view,
                        targetWidthPx = view.width,
                        targetHeightPx = view.height,
                        density = view.resources.displayMetrics.density.coerceAtLeast(1f),
                        onReady = {
                            isVerticalScrollBarEnabled = false
                            overScrollMode = View.OVER_SCROLL_NEVER
                            pageRendered()
                        },
                        onFailure = { previewFailed() }
                    )
                }
            }
            previewWebView.value = this
        } },
        modifier = modifier.fillMaxWidth().onSizeChanged { size ->
            if (size.width > 0 && size.width != measuredWidthPx) measuredWidthPx = size.width
        },
        update = { view ->
            previewWebView.value = view
            if (!fitPage && view.settings.textZoom != readerTextZoom) view.settings.textZoom = readerTextZoom
            val contentKey = "$html#$measuredWidthPx"
            if (measuredWidthPx > 0 && view.tag != contentKey) {
                view.tag = contentKey
                view.scrollTo(0, 0)
                view.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null)
            }
        },
        onRelease = { view ->
            if (previewWebView.value === view) previewWebView.value = null
            view.stopLoading()
            view.destroy()
        }
    )
}

internal fun buildAssignmentSlips(
    date: LocalDate,
    parts: List<Assignment>,
    chairman: String,
    openingPrayer: String,
    adviser: String,
    closingPrayer: String = ""
): List<AssignmentSlip> {
    val dateText = date.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH))
    return buildList {
        if (chairman.isNotBlank()) add(AssignmentSlip(chairman, "", dateText, "Chairman", "Main Hall"))
        if (openingPrayer.isNotBlank()) add(AssignmentSlip(openingPrayer, "", dateText, "Panalangin sa Simula", "Main Hall"))
        if (closingPrayer.isNotBlank() && !closingPrayer.equals(chairman, ignoreCase = true)) add(AssignmentSlip(closingPrayer, "", dateText, "Panalangin sa Pagtatapos", "Main Hall"))
        if (adviser.isNotBlank()) add(AssignmentSlip(adviser, "", dateText, "Second Hall Adviser", "Second Hall"))
        parts.forEachIndexed { index, part ->
            val number = part.id.takeIf { it > 0 } ?: index + 1
            val partTitle = when (part.id) {
                1 -> "Kayamanan Mula sa Salita ng Diyos"
                2 -> "Espirituwal na Hiyas"
                8 -> "Pag-aaral ng Kongregasyon sa Bibliya"
                else -> part.title.replaceFirst(Regex("^\\s*\\d+\\.\\s*"), "").trim()
            }
            val duration = part.duration.trim()
            val label = buildString {
                append(number).append(". ").append(partTitle)
                if (duration.isNotBlank() && !partTitle.contains(duration, ignoreCase = true)) {
                    append(" (").append(duration).append(")")
                }
            }
            if (part.person.isNotBlank()) add(AssignmentSlip(part.person, part.assistant, dateText, label, "Main Hall"))
            if (part.secondaryAssignee.isNotBlank()) add(AssignmentSlip(part.secondaryAssignee, part.secondaryAssistant, dateText, label, "Second Hall"))
        }
    }
}

private suspend fun assignmentSlipsShareIntent(
    context: Context, slips: List<AssignmentSlip>, weekStart: String, weekLabel: String
): Intent {
    val files = withContext(Dispatchers.IO) { createAssignmentSlipsImages(context, slips, weekStart) }
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
    val multiple = uris.size > 1
    return Intent(if (multiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
        type = "image/png"
        if (multiple) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        else putExtra(Intent.EXTRA_STREAM, uris.first())
        putExtra(Intent.EXTRA_SUBJECT, "Meeting assignment slips · $weekLabel")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newUri(context.contentResolver, "Assignment slips images", uris.first()).apply {
            uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
        }
    }
}

private suspend fun scheduleTextShareIntent(context: Context, text: String, weekStart: String, weekLabel: String): Intent {
    val file = withContext(Dispatchers.IO) {
        File(File(context.cacheDir, "exports").apply { mkdirs() }, "meeting-schedule-$weekStart.txt")
            .apply { writeText(text, Charsets.UTF_8) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Meeting schedule · $weekLabel")
        putExtra(Intent.EXTRA_TEXT, "Iskedyul ng Pulong ng Gitnang Sanlinggo · $weekLabel")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newUri(context.contentResolver, "Meeting schedule text", uri)
    }
}

internal fun buildOfficialScheduleText(
    weekStart: String, bible: String, openingSong: String, closingSong: String, parts: List<Assignment>,
    chairman: String, openingPrayer: String, adviser: String, audienceGroup: String,
    useLocalClock: Boolean = false, closingPrayer: String = ""
): String {
    val start = runCatching { LocalDate.parse(weekStart) }.getOrDefault(LocalDate.now())
    val end = start.plusDays(6)
    val months = listOf("Enero", "Pebrero", "Marso", "Abril", "Mayo", "Hunyo", "Hulyo", "Agosto", "Setyembre", "Oktubre", "Nobyembre", "Disyembre")
    val weekText = if (start.month == end.month) "${months[start.monthValue - 1]} ${start.dayOfMonth}–${end.dayOfMonth}" else "${months[start.monthValue - 1]} ${start.dayOfMonth}–${months[end.monthValue - 1]} ${end.dayOfMonth}"
    fun minutes(time: String): Int {
        val fields = time.split(":")
        return if (fields.size == 2) (fields[0].toIntOrNull() ?: 0) * 60 + (fields[1].toIntOrNull() ?: 0) else 0
    }
    fun clock(value: Int): String {
        if (useLocalClock) return localMeetingTimeFromMinutes(value)
        val hour = (value / 60) % 12
        return "${if (hour == 0) 12 else hour}:${(value % 60).toString().padStart(2, '0')}"
    }
    fun durationMinutes(value: String) = Regex("(\\d+)").find(value)?.value?.toIntOrNull() ?: 0
    fun isBibleReading(part: Assignment) = part.title.contains("pagbabasa ng bibliya", true)
    fun isBibleStudy(part: Assignment) = part.title.contains("pag-aaral ng kongregasyon sa bibliya", true)
    fun isWhat(part: Assignment) = part.title.contains("ano ang sasabihin mo", true)
    fun isDual(part: Assignment) = (part.section == "ministry" && !isWhat(part)) || isBibleReading(part)
    fun sectionTitle(section: String) = when (section) {
        "ministry" -> "MAGING MAHUSAY SA MINISTERYO"
        "living" -> "PAMUMUHAY BILANG KRISTIYANO"
        else -> "KAYAMANAN MULA SA SALITA NG DIYOS"
    }
    val firstMinute = parts.firstOrNull()?.time?.let(::minutes) ?: 366
    val last = parts.lastOrNull()
    val lastEnd = last?.let { minutes(it.time) + durationMinutes(it.duration) } ?: 457
    val grouped = parts.withIndex().groupBy { it.value.section.ifBlank { "treasures" } }
    val order = listOf("treasures", "ministry", "living")
    return buildString {
        appendLine("ISKEDYUL NG PULONG NG GITNANG SANLINGGO")
        appendLine("$weekText | ${bible.uppercase()}")
        appendLine()
        appendLine("${clock(firstMinute - 6)}  •  Awit $openingSong at Panalangin")
        appendLine("       Panalangin : ${openingPrayer.ifBlank { "—" }}")
        appendLine("${clock(firstMinute - 1)}  •  Pambungad na Mga Komento (1 min.)")
        appendLine("       Chairman : ${chairman.ifBlank { "—" }}")
        appendLine("       Second Hall Adviser : ${adviser.ifBlank { "—" }} / ${audienceGroup.ifBlank { "Group —" }}")
        appendLine()
        order.forEach { section ->
            val rows = grouped[section].orEmpty()
            if (rows.isNotEmpty()) {
                appendLine(sectionTitle(section))
                rows.forEach { (index, part) ->
                    val number = part.id.takeIf { it > 0 } ?: index + 1
                    val title = part.title.replaceFirst(Regex("^\\s*\\d+\\.\\s*"), "").trim()
                    val heading = buildString {
                        append((if (useLocalClock) formatLocalMeetingTime(part.time) else part.time).ifBlank { "—" }).append("  •  ").append(number).append(". ").append(title)
                        if (part.duration.isNotBlank()) append(" (").append(part.duration).append(")")
                    }
                    appendLine(heading)
                    if (part.detail.isNotBlank()) appendLine("       ${part.detail}")
                    when {
                        part.isChairmanTalk() -> appendLine("       Main Hall : ${part.person.ifBlank { "—" }}")
                        isBibleStudy(part) -> {
                            appendLine("       Conductor : ${part.person.ifBlank { "—" }}")
                            appendLine("       Reader : ${part.assistant.ifBlank { "—" }}")
                        }
                        isDual(part) -> {
                            appendLine("       Main Hall : ${part.person.ifBlank { "—" }}")
                            if (part.assistant.isNotBlank()) appendLine("       Assistant : ${part.assistant}")
                            appendLine("       Second Hall : ${part.secondaryAssignee.ifBlank { "—" }}")
                            if (part.secondaryAssistant.isNotBlank()) appendLine("       Assistant : ${part.secondaryAssistant}")
                        }
                        else -> {
                            val qualified = !isWhat(part) && (part.section == "living" || (part.section == "treasures" && !isBibleReading(part)))
                            appendLine("       ${if (isWhat(part)) "Brother" else if (qualified) "Qualified brother" else "Participant"} : ${part.person.ifBlank { "—" }}")
                            if (part.assistant.isNotBlank()) appendLine("       Assistant : ${part.assistant}")
                        }
                    }
                    appendLine()
                }
            }
        }
        appendLine("${clock(lastEnd)}  •  Pangwakas na Komento (3 min.)")
        appendLine("${clock(lastEnd + 3)}  •  Awit $closingSong at Panalangin")
        appendLine("       Panalangin : ${closingPrayer.ifBlank { chairman }.ifBlank { "—" }}")
    }
}

private const val SCHEDULE_EXPORT_WIDTH_PX = 2480
private const val SCHEDULE_EXPORT_HEIGHT_PX = 3508
private const val SCHEDULE_EXPORT_DPI = 300
private const val SCHEDULE_EXPORT_CSS_WIDTH = 397
private const val SCHEDULE_EXPORT_CSS_HEIGHT = 562

private fun buildOfficialScheduleHtml(context: Context, weekStart:String,bible:String,openingSong:String,closingSong:String,parts:List<Assignment>,chairman:String,openingPrayer:String,adviser:String,audienceGroup:String,exportMode:Boolean=false,useLocalClock:Boolean=false,readerMode:Boolean=false,closingPrayer:String=""):String {
    val start=runCatching{LocalDate.parse(weekStart)}.getOrDefault(LocalDate.now())
    val end=start.plusDays(6)
    val months=listOf("Enero","Pebrero","Marso","Abril","Mayo","Hunyo","Hulyo","Agosto","Setyembre","Oktubre","Nobyembre","Disyembre")
    val weekText=if(start.month==end.month) "${months[start.monthValue-1]} ${start.dayOfMonth}-${end.dayOfMonth}" else "${months[start.monthValue-1]} ${start.dayOfMonth}–${months[end.monthValue-1]} ${end.dayOfMonth}"
    fun minutes(time:String):Int { val p=time.split(":");return if(p.size==2) (p[0].toIntOrNull()?:0)*60+(p[1].toIntOrNull()?:0) else 0 }
    fun clock(value:Int):String {
        if (useLocalClock) return localMeetingTimeFromMinutes(value)
        val hour = (value / 60) % 12
        return "${if(hour==0)12 else hour}:${(value%60).toString().padStart(2,'0')}"
    }
    fun isBibleReading(p:Assignment)=p.title.contains("pagbabasa ng bibliya",true)
    fun isBibleStudy(p:Assignment)=p.title.contains("pag-aaral ng kongregasyon sa bibliya",true)
    fun isWhat(p:Assignment)=p.title.contains("ano ang sasabihin mo",true)
    fun dual(p:Assignment)=((p.section=="ministry")&&!isWhat(p))||isBibleReading(p)
    fun sectionMeta(section:String)=when(section){"ministry"->Triple("MAGING MAHUSAY SA MINISTERYO","#9b6d17","ministry");"living"->Triple("PAMUMUHAY BILANG KRISTIYANO","#942926","living");else->Triple("KAYAMANAN MULA SA SALITA NG DIYOS","#2a6b77","treasures")}
    fun durationMinutes(text:String)=Regex("(\\d+)").find(text)?.value?.toIntOrNull()?:0
    val firstMinute=parts.firstOrNull()?.time?.let(::minutes)?:366
    val last=parts.lastOrNull()
    val lastEnd=(last?.let{minutes(it.time)+durationMinutes(it.duration)}?:457)
    val closeSongTime=lastEnd+3
    val grouped=parts.withIndex().groupBy { it.value.section.ifBlank { "treasures" } }
    val sectionOrder=listOf("treasures","ministry","living")
    val html=buildString {
        val viewport = if (exportMode) "width=$SCHEDULE_EXPORT_CSS_WIDTH,initial-scale=1,maximum-scale=1,user-scalable=no" else "width=device-width,initial-scale=1"
        append("<!doctype html><html><head><meta name=\"viewport\" content=\"").append(viewport).append("\"><style>")
        append(scheduleFontCss(context))
        append("*{box-sizing:border-box}html,body{margin:0;background:#fff;color:#171717;font-family:'Google Sans',sans-serif}body{padding:18px 20px 14px;font-size:6.4px;line-height:1.25")
        if (exportMode) append(";width:${SCHEDULE_EXPORT_CSS_WIDTH}px;min-height:${SCHEDULE_EXPORT_CSS_HEIGHT}px;overflow:visible;zoom:1")
        append("}.title{font-size:9.5px;font-weight:700;padding-bottom:5px;border-bottom:1px solid #252525}.sub{margin:7px 0 14px;color:#397782;font-size:7.2px}.toprow{display:grid;grid-template-columns:30px minmax(0,1fr) minmax(95px,.9fr);gap:5px;align-items:start;margin:0 0 5px}.time{white-space:nowrap}.bullet,.part-dot{display:inline-block;width:3.5px;height:3.5px;border-radius:50%;background:currentColor;margin-right:3px;vertical-align:middle;transform:translateY(-0.5px);flex:0 0 auto}.role strong{margin-right:3px}.advisor{margin:7px 0 16px}.section{display:flex;align-items:center;gap:6px;margin:16px 0 8px;font-size:7.8px;font-weight:600}.badge{width:17px;height:17px;border-radius:4px;overflow:hidden;flex:0 0 17px}.badge img{display:block;width:100%;height:100%}.program{display:grid;grid-template-columns:30px minmax(80px,1.55fr) minmax(62px,1fr) minmax(62px,1fr);gap:5px;align-items:start;margin:0 0 8px}.part{overflow-wrap:anywhere}.part-number{font-size:7px;font-weight:400;line-height:1;margin-right:3px}.hall{font-size:5.6px;color:#555;text-align:left;margin-bottom:2px}.name{font-size:6.4px;font-weight:700;overflow-wrap:anywhere}.assistant{font-size:5.8px;font-weight:400;color:#777;margin-top:2px;overflow-wrap:anywhere}.single{grid-column:3/5}.footer{border-top:1px solid #ddd;margin-top:14px;padding-top:8px}.footnote{text-align:right;color:#999;font-size:5px;margin-top:20px}@media print{body{padding:18px 20px 14px}}")
        if (readerMode) append(
            "body{max-width:48rem;margin:auto;padding:20px 16px;font-size:16px;line-height:1.45}" +
                ".title{font-size:24px}.sub{font-size:16px}.section{font-size:16px;margin-top:24px}" +
                ".bullet,.part-dot{width:7px;height:7px;margin-right:6px;transform:translateY(-1px)}" +
                ".toprow,.program{grid-template-columns:minmax(4.5rem,auto) minmax(0,1fr);gap:4px 10px;margin-bottom:12px}" +
                ".toprow>div:last-child,.program>div:nth-child(n+3){grid-column:2/3;overflow-wrap:anywhere}" +
                ".program{border-bottom:1px solid #ddd;padding-bottom:10px}.part-number{font-size:14px}" +
                ".hall,.assistant{font-size:14px;color:#555}.name{font-size:16px}.badge{display:none}"
        )
        append("</style></head><body>")
        append("<div class=\"title\">Iskedyul ng Pulong ng Gitnang Sanlinggo</div><div class=\"sub\">").append(weekText.htmlSafe()).append(" | <b>").append(bible.uppercase().htmlSafe()).append("</b></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(firstMinute-6)).append("</div><div><span class=\"bullet\"></span>Awit ").append(openingSong.htmlSafe()).append(" at Panalangin</div><div class=\"role\"><strong>Panalangin :</strong> ").append(openingPrayer.ifBlank{"—"}.htmlSafe()).append("</div></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(firstMinute-1)).append("</div><div><span class=\"bullet\"></span>Pambungad na Mga Komento (1 min.)</div><div class=\"role\"><strong>Chairman :</strong> ").append(chairman.ifBlank{"—"}.htmlSafe()).append("</div></div>")
        append("<div class=\"toprow advisor\"><div></div><div></div><div class=\"role\"><strong>Second Hall Adviser :</strong> ").append(adviser.ifBlank{"—"}.htmlSafe()).append(" / ").append(audienceGroup.ifBlank{"Group —"}.htmlSafe()).append("</div></div>")
        var ministryHeadingsShown=false
        sectionOrder.forEach { key ->
            val rows=grouped[key].orEmpty(); if(rows.isEmpty()) return@forEach
            val meta=sectionMeta(key)
            append("<div class=\"section\" style=\"color:").append(meta.second).append("\"><span class=\"badge\"><img src=\"section-icons/").append(meta.third).append(".svg\" alt=\"\"></span>").append(meta.first).append("</div>")
            rows.forEach { (index, p) ->
                val bulletColor=meta.second
                val partNumber = p.id.takeIf { it > 0 } ?: (index + 1)
                append("<div class=\"program\"><div class=\"time\">").append((if (useLocalClock) formatLocalMeetingTime(p.time) else p.time).ifBlank { "—" }.htmlSafe()).append("</div><div class=\"part\"><span class=\"part-dot\" style=\"background:").append(bulletColor).append("\"></span><span class=\"part-number\">").append(partNumber).append(".</span>").append(p.title.replaceFirst(Regex("^\\s*\\d+\\.\\s*"),"").htmlSafe())
                if(p.duration.isNotBlank()) append(" (").append(p.duration.htmlSafe()).append(")")
                if(p.detail.isNotBlank()) append(" ").append(p.detail.htmlSafe())
                append("</div>")
                when {
                    p.isChairmanTalk() -> append("<div class=\"single\"><div class=\"hall\">Main Hall</div><div class=\"name\">")
                        .append(p.person.ifBlank { "—" }.htmlSafe()).append("</div></div>")
                    isBibleStudy(p) -> { append("<div><div class=\"hall\">Conductor</div><div class=\"name\">").append(p.person.ifBlank{"—"}.htmlSafe()).append("</div></div><div><div class=\"hall\">Reader</div><div class=\"name\">").append(p.assistant.ifBlank{"—"}.htmlSafe()).append("</div></div>") }
                    dual(p) -> {
                        val showHallHeadings=readerMode || p.section!="ministry" || !ministryHeadingsShown
                        append("<div>");if(showHallHeadings)append("<div class=\"hall\">Main Hall</div>");append("<div class=\"name\">").append(p.person.ifBlank{"—"}.htmlSafe()).append("</div>")
                        if(p.assistant.isNotBlank())append("<div class=\"assistant\">").append(p.assistant.htmlSafe()).append("</div>")
                        append("</div><div>");if(showHallHeadings)append("<div class=\"hall\">Second Hall</div>");append("<div class=\"name\">").append(p.secondaryAssignee.ifBlank{"—"}.htmlSafe()).append("</div>")
                        if(p.secondaryAssistant.isNotBlank())append("<div class=\"assistant\">").append(p.secondaryAssistant.htmlSafe()).append("</div>")
                        append("</div>");if(p.section=="ministry")ministryHeadingsShown=true
                    }
                    else -> { append("<div class=\"single\"><div class=\"name\">").append(p.person.ifBlank{"—"}.htmlSafe()).append("</div>");if(p.assistant.isNotBlank())append("<div class=\"assistant\">").append(p.assistant.htmlSafe()).append("</div>");append("</div>") }
                }
                append("</div>")
            }
        }
        append("<div class=\"footer\"><div class=\"toprow\"><div class=\"time\">").append(clock(lastEnd)).append("</div><div><span class=\"bullet\"></span>Pangwakas na Komento (3 min.)</div><div></div></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(closeSongTime)).append("</div><div><span class=\"bullet\"></span>Awit ").append(closingSong.htmlSafe()).append(" at Panalangin</div><div class=\"role\"><strong>Panalangin :</strong> ").append(closingPrayer.ifBlank{chairman}.ifBlank{"—"}.htmlSafe()).append("</div></div></div>")
        append("</body></html>")
    }
    return html
}

@Composable
private fun ParticipantsScreen(
    modifier: Modifier, participants: List<Participant>, onAdd: suspend (String) -> Unit,
    onEdit: suspend (Participant, Participant) -> Unit,
    isAdmin: Boolean, canEdit: Boolean, loading: Boolean, loadError: String?, onRefresh: () -> Unit,
    onSetActive: (Participant, Boolean) -> Unit, onDelete: (Participant) -> Unit,
    showRefresh: Boolean = true,
    onImportParticipants: (() -> Unit)? = null,
    participantImportBusy: Boolean = false,
    rotation: Map<Int, ParticipantRotation> = emptyMap()
) {
    var query by rememberSaveable { mutableStateOf("") }
    var genderFilter by rememberSaveable { mutableStateOf("all") }
    var appointmentFilter by rememberSaveable { mutableStateOf("all") }
    var serviceFilter by rememberSaveable { mutableStateOf("all") }
    var baptismFilter by rememberSaveable { mutableStateOf("all") }
    var statusFilter by rememberSaveable { mutableStateOf("active") }
    var priorityOnly by rememberSaveable { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("name") }
    var showFilters by remember { mutableStateOf(false) }
    val addScope = rememberCoroutineScope()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Participant?>(null) }
    var deleteTarget by remember { mutableStateOf<Participant?>(null) }
    var editName by remember { mutableStateOf("") }
    var editGender by remember { mutableStateOf("brother") }
    var editAppointment by remember { mutableStateOf("publisher") }
    var editRegularPioneer by remember { mutableStateOf(false) }
    var editUnbaptized by remember { mutableStateOf(false) }
    var visibleCount by rememberSaveable { mutableIntStateOf(50) }
    LaunchedEffect(query, genderFilter, appointmentFilter, serviceFilter, baptismFilter, statusFilter, priorityOnly, sortBy) { visibleCount = 50 }
    val participantsSnapshot by remember(participants) { derivedStateOf { participants.toList() } }
    val fairnessSummary = remember(participantsSnapshot, rotation) {
        if (rotation.isNotEmpty()) computeRotationFairness(participantsSnapshot, rotation) else null
    }
    val filtered = remember(participantsSnapshot, query, genderFilter, appointmentFilter, serviceFilter, baptismFilter, statusFilter, priorityOnly, sortBy, rotation) {
        participantsSnapshot.withIndex().filter { (_, p) ->
            val matchesPriority = !priorityOnly || (!p.isAppointedBrother() && rotation[p.id]?.exempt != true && (rotation[p.id]?.totalThisMonth ?: 0) == 0)
            p.name.contains(query.trim(), ignoreCase = true) && (statusFilter == "all" || (statusFilter == "active" && p.enabled) || (statusFilter == "inactive" && !p.enabled)) &&
                (genderFilter == "all" || p.gender == genderFilter) && (appointmentFilter == "all" || p.appointment == appointmentFilter) &&
                (serviceFilter == "all" || p.isRegularPioneer == (serviceFilter == "regular_pioneer")) && (baptismFilter == "all" || (baptismFilter == "unbaptized" && p.unbaptized) || (baptismFilter == "baptized" && !p.unbaptized)) &&
                matchesPriority
        }.sortedWith(when (sortBy) {
            "gender" -> compareBy<IndexedValue<Participant>> { it.value.gender }.thenBy { it.value.name.lowercase() }
            "appointment" -> compareBy<IndexedValue<Participant>> { it.value.appointment }.thenBy { it.value.name.lowercase() }
            "service" -> compareByDescending<IndexedValue<Participant>> { it.value.isRegularPioneer }.thenBy { it.value.name.lowercase() }
            "unbaptized" -> compareByDescending<IndexedValue<Participant>> { it.value.unbaptized }.thenBy { it.value.name.lowercase() }
            "name_desc" -> compareByDescending<IndexedValue<Participant>> { it.value.name.lowercase() }
            else -> compareBy { it.value.name.lowercase() }
        })
    }
    val activeCount = participantsSnapshot.count { it.enabled }
    val filterSummary = buildList {
        if (genderFilter != "all") add(genderLabel(genderFilter))
        if (appointmentFilter != "all") add(appointmentLabel(appointmentFilter))
        if (serviceFilter != "all") add(if (serviceFilter == "regular_pioneer") "Regular Pioneer" else "Not a Regular Pioneer")
        if (baptismFilter != "all") add(baptismFilter.replaceFirstChar { it.uppercase() })
        if (priorityOnly) add("Priority")
    }
    fun clearParticipantFilters() {
        statusFilter = "active"
        genderFilter = "all"
        appointmentFilter = "all"
        serviceFilter = "all"
        baptismFilter = "all"
        priorityOnly = false
    }
    fun beginEdit(person: Participant) {
        editing = person
        editName = person.name
        editGender = person.gender
        editAppointment = person.appointment
        editUnbaptized = person.unbaptized
        editRegularPioneer = person.isRegularPioneer && !editUnbaptized
    }
    PageFrame(modifier) { page ->
        Column(page.fillMaxHeight().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PageHeading("Participants", inlineTrailing = showRefresh) {
                if (onImportParticipants != null) TextButton(onClick = onImportParticipants, enabled = !participantImportBusy) { Text("Import") }
                if (showRefresh) IconButton(onClick = onRefresh, enabled = !loading) {
                    Icon(AppIcons.Refresh, contentDescription = "Refresh participants")
                }
                if (canEdit) IconButton(onClick = { showAdd = true }, enabled = !loading) {
                    Icon(AppIcons.PersonAdd, contentDescription = "Add participant")
                }
            }
            if (loading && participants.isNotEmpty()) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(15.dp),strokeWidth=2.dp,color=Forest)
                Text("Updating participant list · showing saved data",color=Muted,style = MaterialTheme.typography.bodySmall)
            }
            if (loadError != null) Surface(color=MaterialTheme.colorScheme.errorContainer,shape = MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.ErrorOutline,contentDescription="Participant refresh failed",tint=MaterialTheme.colorScheme.onErrorContainer,modifier=Modifier.size(19.dp))
                    Text((if (participants.isEmpty()) "Could not load participants. " else "Showing saved participants. ") + loadError,color=MaterialTheme.colorScheme.onErrorContainer,style = MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f))
                    TextButton(onClick=onRefresh,contentPadding=PaddingValues(horizontal=6.dp)){Text("Retry",color=MaterialTheme.colorScheme.onErrorContainer,style = MaterialTheme.typography.bodySmall)}
                }
            }
            CompactOutlinedField(
                value = query,
                onValueChange = { query = it },
                label = "Search by name",
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = Forest, modifier = Modifier.size(20.dp)) },
                trailingIcon = if (query.isNotEmpty()) ({
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(40.dp)) {
                        Icon(AppIcons.Close, contentDescription = "Clear participant search", modifier = Modifier.size(20.dp))
                    }
                }) else null,
                modifier = Modifier.fillMaxWidth()
            )
            val columns = if (isExpandedScreen()) 2 else 1
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "roster-controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fairnessSummary?.let { RotationFairnessCard(it) }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "active" to "Active ($activeCount)",
                                "inactive" to "Inactive (${participantsSnapshot.size - activeCount})",
                                "all" to "All (${participantsSnapshot.size})"
                            ).forEach { (status, label) ->
                                FilterChip(
                                    selected = statusFilter == status,
                                    onClick = { statusFilter = status },
                                    label = { Text(label) }
                                )
                            }
                            if (rotation.isNotEmpty()) {
                                FilterChip(
                                    selected = priorityOnly,
                                    onClick = { priorityOnly = !priorityOnly },
                                    label = { Text("Priority") }
                                )
                            }
                            FilterChip(
                                selected = genderFilter == "brother",
                                onClick = { genderFilter = if (genderFilter == "brother") "all" else "brother" },
                                label = { Text("Brothers") }
                            )
                            FilterChip(
                                selected = genderFilter == "sister",
                                onClick = { genderFilter = if (genderFilter == "sister") "all" else "sister" },
                                label = { Text("Sisters") }
                            )
                            FilterChip(
                                selected = appointmentFilter == "elder",
                                onClick = { appointmentFilter = if (appointmentFilter == "elder") "all" else "elder" },
                                label = { Text("Elders") }
                            )
                            FilterChip(
                                selected = appointmentFilter == "ministerial",
                                onClick = { appointmentFilter = if (appointmentFilter == "ministerial") "all" else "ministerial" },
                                label = { Text("MS") }
                            )
                            FilterChip(
                                selected = serviceFilter == "regular_pioneer",
                                onClick = { serviceFilter = if (serviceFilter == "regular_pioneer") "all" else "regular_pioneer" },
                                label = { Text("Pioneers") }
                            )
                            FilterChip(
                                selected = baptismFilter == "unbaptized",
                                onClick = { baptismFilter = if (baptismFilter == "unbaptized") "all" else "unbaptized" },
                                label = { Text("Unbaptized") }
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (filterSummary.isEmpty()) "${filtered.size} matches"
                                else "${filtered.size} matches · ${filterSummary.joinToString(" · ")}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted
                            )
                            if (filterSummary.isNotEmpty()) {
                                TextButton(onClick = ::clearParticipantFilters) { Text("Clear") }
                            }
                        }
                    }
                }
                val rows = filtered.take(visibleCount).chunked(columns)
                itemsIndexed(rows, key = { _, pair ->
                    val first = pair.first()
                    if (first.value.id > 0) "row:${first.value.id}" else "row-idx:${first.index}"
                }) { _, pair ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { entry ->
                            val p = entry.value
                            val editAction = if (canEdit) Modifier.clickable(
                                role = Role.Button, onClickLabel = "Edit ${p.name}", onClick = { beginEdit(p) }
                            ) else Modifier
                            Row(
                                Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    Modifier.weight(1f).then(editAction).heightIn(min = 56.dp).padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(38.dp).background(ForestContainer,CircleShape),contentAlignment=Alignment.Center){Text(p.name.split(" ").take(2).mapNotNull{it.firstOrNull()}.joinToString("").uppercase(),color=Forest,fontWeight=FontWeight.Bold,style = MaterialTheme.typography.bodySmall)}
                                    Column(Modifier.weight(1f).padding(start=10.dp)) {
                                        Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildList {
                                                if (p.unbaptized) add("Unbaptized")
                                                else {
                                                    appointmentLabel(p.appointment).takeIf { it.isNotBlank() }?.let { add(it) }
                                                    if (p.isRegularPioneer) add("Regular Pioneer")
                                                }
                                                add(genderLabel(p.gender))
                                            }.joinToString(" · "),
                                            color = Muted, style = MaterialTheme.typography.bodySmall
                                        )
                                        if (!p.enabled) Text("Inactive", color = Muted, style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (canEdit) Icon(
                                        AppIcons.Edit, contentDescription = null, tint = Forest,
                                        modifier = Modifier.padding(horizontal = 8.dp).size(20.dp)
                                    )
                                }
                                if (isAdmin && p.id > 0) {
                                    var menu by remember(p.id){mutableStateOf(false)}
                                    Box {
                                        IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = "Participant actions") }
                                        DropdownMenu(expanded=menu,onDismissRequest={menu=false},modifier=Modifier.background(AppSurface)) {
                                            DropdownMenuItem(text={Text(if(p.enabled) "Set inactive" else "Set active")},onClick={menu=false;onSetActive(p,!p.enabled)})
                                            DropdownMenuItem(text={Text("Delete permanently",color=MaterialTheme.colorScheme.error)},onClick={menu=false;deleteTarget=p})
                                        }
                                    }
                                }
                            }
                        }
                        if (columns == 2 && pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (loading && participants.isEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(vertical=20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=Forest)
                        Text("Loading participants…",color=Muted,style = MaterialTheme.typography.bodySmall)
                    }
                } else if(filtered.isEmpty()) item { Text(if (participants.isNotEmpty() || statusFilter != "active" || query.isNotBlank() || genderFilter!="all" || appointmentFilter!="all" || serviceFilter!="all" || baptismFilter!="all") "No participants match the current search or filters." else if (!showRefresh) "No participants yet. Add or import participants to get started." else if (canEdit) "No participants yet. Refresh the list or add a participant." else "No participants are available yet. Refresh the list to try again.",color=Muted,style = MaterialTheme.typography.bodySmall,modifier=Modifier.padding(vertical=12.dp)) }
                if (filtered.size > visibleCount) item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                        FilledTonalButton(onClick = { visibleCount += 50 }, shape = MaterialTheme.shapes.medium) {
                            Icon(AppIcons.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Show more · $visibleCount of ${filtered.size} shown")
                        }
                    }
                }
            }
        }
    }
    if (showAdd && canEdit) {
        fun closeAdd() {
            showAdd = false
            newName = ""
            addError = null
        }
        SchedulerAlertDialog(
            onDismissRequest = { if (!adding) closeAdd() },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Add participant") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it; addError = null },
                        label = { Text("Full name") },
                        singleLine = true,
                        enabled = !adding,
                        isError = addError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    addError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && !adding && !loading,
                    onClick = {
                        adding = true
                        addError = null
                        val name = newName.trim()
                        addScope.launch {
                            try {
                                onAdd(name)
                                closeAdd()
                            } catch (error: Exception) {
                                if (error is kotlinx.coroutines.CancellationException) throw error
                                addError = error.message ?: "Could not add the participant. Try again."
                            } finally {
                                adding = false
                            }
                        }
                    }
                ) { Text(if (adding) "Adding…" else "Add") }
            },
            dismissButton = { TextButton(onClick = ::closeAdd, enabled = !adding) { Text("Cancel") } }
        )
    }
    var savingEdit by remember(editing) { mutableStateOf(false) }
    var editError by remember(editing) { mutableStateOf<String?>(null) }
    val editedParticipant = editing
    if (editedParticipant != null && canEdit) SchedulerAlertDialog(
        onDismissRequest = { if (!savingEdit) editing = null },
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text("Edit participant", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    editName, { editName = it; editError = null }, enabled = !savingEdit, label = { Text("Name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = editError != null
                )
                ParticipantChoice("Gender", editGender, listOf(
                    "unspecified" to "Unspecified", "brother" to "Brother", "sister" to "Sister"
                ), enabled = !savingEdit) {
                    editGender = it
                    if (it != "brother" && editAppointment in listOf("ministerial", "elder")) editAppointment = "publisher"
                }
                ParticipantChoice(
                    "Appointment", editAppointment,
                    listOf("" to "", "publisher" to "Publisher") + if (editGender == "brother") listOf("ministerial" to "Ministerial servant", "elder" to "Elder") else emptyList(),
                    enabled = !savingEdit && !editUnbaptized
                ) { editAppointment = it }
                Column(Modifier.fillMaxWidth()) {
                    ParticipantStatusSwitch("Regular Pioneer", editRegularPioneer, enabled = !savingEdit && !editUnbaptized) {
                        editRegularPioneer = it
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ParticipantStatusSwitch("Unbaptized", editUnbaptized, enabled = !savingEdit) {
                        editUnbaptized = it
                        if (it) {
                            editAppointment = "publisher"
                            editRegularPioneer = false
                        }
                    }
                }
                editError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !savingEdit && editName.isNotBlank(), onClick = {
                savingEdit = true
                editError = null
                val changed = editedParticipant.copy(name = editName.trim(), gender = editGender,
                    appointment = editAppointment, service = if (editRegularPioneer) "regular_pioneer" else "none",
                    unbaptized = editUnbaptized)
                addScope.launch {
                    try {
                        onEdit(editedParticipant, changed)
                        editing = null
                    } catch (error: Exception) {
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        editError = error.message ?: "Could not save participant."
                    } finally {
                        savingEdit = false
                    }
                }
            }) { Text(if (savingEdit) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !savingEdit, onClick = { editing = null }) { Text("Cancel") } }
    )
    if(showFilters) SchedulerAlertDialog(
        onDismissRequest={showFilters=false},shape = MaterialTheme.shapes.extraLarge,title={Text("Filter and sort",fontWeight=FontWeight.Bold)},
        text={Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ParticipantChoice("Status",statusFilter,listOf("active" to "Active","inactive" to "Inactive","all" to "All")){statusFilter=it}
            ParticipantChoice("Baptism",baptismFilter,listOf("all" to "All","baptized" to "Baptized","unbaptized" to "Unbaptized")){baptismFilter=it}
            ParticipantChoice("Brother / Sister",genderFilter,listOf("all" to "All","brother" to "Brother","sister" to "Sister")){genderFilter=it}
            ParticipantChoice("Appointment",appointmentFilter,listOf("all" to "All","elder" to "Elder","ministerial" to "Ministerial servant","publisher" to "Publisher")){appointmentFilter=it}
            ParticipantChoice("Regular Pioneer",serviceFilter,listOf("all" to "All","regular_pioneer" to "Yes","none" to "No")){serviceFilter=it}
            ParticipantChoice("Sort by",sortBy,listOf("name" to "Name A–Z","name_desc" to "Name Z–A","gender" to "Brother / Sister","appointment" to "Appointment","service" to "Regular Pioneers first","unbaptized" to "Baptism status")){sortBy=it}
        }},
        confirmButton={TextButton(onClick={showFilters=false}){Text("Done",color=Forest)}},
        dismissButton={TextButton(onClick={statusFilter="active";baptismFilter="all";genderFilter="all";appointmentFilter="all";serviceFilter="all";sortBy="name"}){Text("Reset",color=Forest)}}
    )
    if(deleteTarget!=null) SchedulerAlertDialog(onDismissRequest={deleteTarget=null},shape = MaterialTheme.shapes.extraLarge,title={Text("Delete participant?")},text={Text("Permanent delete removes ${deleteTarget?.name} and their assignment history. This cannot be undone.")},confirmButton={TextButton(onClick={deleteTarget?.let(onDelete);deleteTarget=null}){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deleteTarget=null}){Text("Cancel",color=Forest)}})
}

private fun appointmentLabel(value: String) = when(value.lowercase()) { "" -> ""; "elder" -> "Elder"; "ministerial" -> "Ministerial"; "publisher" -> "Publisher"; else -> "Publisher" }
private fun genderLabel(value: String) = when(value.lowercase()) { "sister" -> "Sister"; "brother" -> "Brother"; else -> "Unspecified" }

@Composable
private fun ParticipantStatusSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ParticipantChoice(label: String, value: String, options: List<Pair<String,String>>, enabled: Boolean = true, onSelect: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, color=Muted, style = MaterialTheme.typography.bodySmall)
        Box {
            OutlinedButton(onClick={expanded=true}, enabled=enabled, modifier=Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, contentPadding=PaddingValues(horizontal=13.dp, vertical=9.dp)) {
                Text(options.firstOrNull { it.first==value }?.second?.ifBlank { "Not set" } ?: options.first().second.ifBlank { "Not set" }, color=Ink, modifier=Modifier.weight(1f))
            }
            DropdownMenu(expanded=expanded, onDismissRequest={expanded=false}, modifier=Modifier.background(AppSurface)) {
                options.forEach { (key,title) -> DropdownMenuItem(text={Text(title.ifBlank { "Not set" })}, enabled=enabled, onClick={onSelect(key);expanded=false}) }
            }
        }
    }
}

@Composable
private fun <T> HistoryScreen(
    modifier: Modifier,
    schedules: List<WorkspaceScheduleEntry<T>>,
    loading: Boolean,
    error: String?,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    isAdmin: Boolean,
    canEdit: Boolean,
    onView: (T) -> Unit,
    onEdit: (T) -> Unit,
    onDelete: (T) -> Unit,
    onRefresh: (() -> Unit)?,
    local: Boolean = false
) {
    var deleteTarget by remember { mutableStateOf<WorkspaceScheduleEntry<T>?>(null) }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    val dateLabel = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH) }
    val fullDateLabel = remember { DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH) }
    val sortedSchedules = schedules.sortedWith(
        compareByDescending<WorkspaceScheduleEntry<T>> { it.historyMeetingDate() ?: LocalDate.MIN }
            .thenByDescending { it.updatedAt }
    )
    val search = historyQuery.trim()
    val filteredSchedules = sortedSchedules.filter { schedule ->
        val date = schedule.historyMeetingDate()
        search.isEmpty() || schedule.weekLabel.contains(search, ignoreCase = true) ||
            schedule.reading.contains(search, ignoreCase = true) ||
            schedule.updatedAt.contains(search, ignoreCase = true) ||
            date?.toString()?.contains(search) == true ||
            date?.format(dateLabel)?.contains(search, ignoreCase = true) == true ||
            date?.format(fullDateLabel)?.contains(search, ignoreCase = true) == true ||
            schedule.assignedNames.any { it.contains(search, ignoreCase = true) }
    }
    PageFrame(modifier) { page ->
        val listState = rememberLazyListState()
        LazyColumn(
            modifier = page.fillMaxHeight(), state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "history-controls") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageHeading("History", inlineTrailing = true) {
                        if (onRefresh != null) IconButton(onClick = onRefresh, enabled = !loading) {
                            Icon(AppIcons.Refresh, contentDescription = "Refresh schedule history")
                        }
                    }
                    if (loading && schedules.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(15.dp),strokeWidth=2.dp,color=Forest)
                        Text("Refreshing · showing saved schedules",color=Muted,style = MaterialTheme.typography.bodySmall)
                    }
                    if (error != null) Surface(color=MaterialTheme.colorScheme.errorContainer,shape = MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Icon(AppIcons.ErrorOutline,contentDescription="History refresh failed",tint=MaterialTheme.colorScheme.onErrorContainer,modifier=Modifier.size(19.dp))
                            Text((if(schedules.isEmpty()) "Could not load history. " else "Showing saved history. ")+error,color=MaterialTheme.colorScheme.onErrorContainer,style = MaterialTheme.typography.bodySmall,modifier=Modifier.weight(1f))
                            if (onRefresh != null) TextButton(onClick=onRefresh,contentPadding=PaddingValues(horizontal=6.dp)){Text("Retry",color=MaterialTheme.colorScheme.onErrorContainer,style = MaterialTheme.typography.bodySmall)}
                        }
                    }
                    SchedulerSection {
                        if (schedules.isEmpty()) {
                            if (loading) Row(Modifier.fillMaxWidth().padding(vertical=18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=Forest)
                                Text("Loading saved schedules…",color=Muted,style = MaterialTheme.typography.bodySmall)
                            } else if (error == null) Column(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Icon(AppIcons.CalendarMonth,contentDescription=null,tint=Forest,modifier=Modifier.size(28.dp))
                                Text("No saved schedules yet",fontWeight=FontWeight.SemiBold,style = MaterialTheme.typography.bodyMedium)
                                Text(if (local) "Schedules saved on this device will appear here." else "Schedules saved to the cloud will appear here.",color=Muted,style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            CompactOutlinedField(
                                value = historyQuery,
                                onValueChange = { historyQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = "Search by date, reading, or name",
                                leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = Forest, modifier = Modifier.size(20.dp)) },
                                trailingIcon = if (historyQuery.isNotBlank()) ({
                                    IconButton(onClick = { historyQuery = "" }, modifier = Modifier.size(40.dp)) {
                                        Icon(AppIcons.Close, contentDescription = "Clear history search", modifier = Modifier.size(20.dp))
                                    }
                                }) else null
                            )
                            if (filteredSchedules.isEmpty()) {
                                Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(AppIcons.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(25.dp))
                                    Text(
                                        if (hasMore) "No matches in the schedules loaded so far." else "No schedules match your search.",
                                        color = Muted, style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(onClick = { historyQuery = "" }) { Text("Clear search", color = Forest) }
                                }
                            }
                        }
                    }
                }
            }
            items(filteredSchedules, key = { "schedule:${it.key}" }) { remote ->
                M3Card {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).clickable(
                                role = Role.Button, onClickLabel = "Preview schedule",
                                onClick = { onView(remote.source) }
                            ).heightIn(min = 56.dp).padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val meetingDate = remote.historyMeetingDate()
                                Text(meetingDate?.format(dateLabel) ?: remote.weekLabel, style = MaterialTheme.typography.titleMedium)
                                if (meetingDate != null && remote.weekLabel.isNotBlank()) {
                                    Text(remote.weekLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                if (remote.reading.isNotBlank()) {
                                    Text(remote.reading, color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Icon(AppIcons.Preview, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                        }
                        if (isAdmin) {
                            var menu by remember(remote.key) { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                                    Icon(AppIcons.MoreVert, contentDescription = "Schedule actions", tint = Forest)
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(AppSurface)) {
                                    if (canEdit) DropdownMenuItem(
                                        text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(AppIcons.Edit, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp)); Text("Edit") } },
                                        onClick = { menu = false; onEdit(remote.source) }
                                    )
                                    if (isAdmin) DropdownMenuItem(
                                        text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp)); Text("Delete", color = MaterialTheme.colorScheme.error) } },
                                        onClick = { menu = false; deleteTarget = remote }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "history-pagination") {
                if (hasMore) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                        FilledTonalButton(onClick = onLoadMore, enabled = !loadingMore, shape = MaterialTheme.shapes.medium) {
                            if (loadingMore) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Forest)
                            else Icon(AppIcons.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(if (loadingMore) "Loading…" else if (historyQuery.isNotBlank()) "Load more to continue search" else "Load more schedules")
                        }
                    }
                }
            }
        }
    }
    deleteTarget?.let { item ->
        SchedulerAlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = AppSurface,
            shape = RoundedCornerShape(26.dp),
            title = { Text("Delete saved schedule?") },
            text = { Text(if (local) "${item.weekLabel} will be removed from local schedule history." else "${item.weekLabel} will be removed from schedule history. Assignment history will be archived safely.", color = Muted) },
            confirmButton = { TextButton(onClick = { onDelete(item.source); deleteTarget = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = Forest) } }
        )
    }
}

private fun scheduleStartDate(label:String, updatedAt:String=""): LocalDate? = runCatching {
    val clean=label.substringBefore('|').trim().replace(Regex("(?i)^week of\\s+"),"")
    Regex("^\\d{4}-\\d{2}-\\d{2}$").takeIf { it.matches(clean) }?.let { return LocalDate.parse(clean) }
    val match=Regex("^([\\p{L}]+)\\s+(\\d{1,2})\\s*[–—-]\\s*(?:([\\p{L}]+)\\s+)?(\\d{1,2})(?:,?\\s*(\\d{4}))?").find(clean)
    if(match==null) {
        updatedAt.take(10).takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }?.let { LocalDate.parse(it) } ?: return null
    } else {
        fun monthValue(raw:String):Int {
            val normalized=raw.lowercase(Locale.ROOT).take(3)
            return when(normalized){"jan","ene"->1;"feb","peb"->2;"mar"->3;"apr","abr"->4;"may"->5;"jun","hun"->6;"jul","hul"->7;"aug","ago"->8;"sep","set"->9;"oct","okt"->10;"nov","nob"->11;"dec","dic","dis"->12;else->throw IllegalArgumentException("Unknown month: $raw")}
        }
        val startMonth=monthValue(match.groupValues[1]); val endMonth=monthValue(match.groupValues[3].ifBlank { match.groupValues[1] })
        val year=match.groupValues[5].toIntOrNull() ?: updatedAt.take(4).toIntOrNull() ?: LocalDate.now().year
        LocalDate.of(if(startMonth>endMonth) year-1 else year,startMonth,match.groupValues[2].toInt())
    }
}.getOrNull()

private fun WorkspaceScheduleEntry<*>.historyMeetingDate(): LocalDate? =
    meetingDate ?: weekStart?.plusDays(if (source is RemoteSchedule) 3 else 0)

private fun remoteScheduleStartDate(schedule: RemoteSchedule): LocalDate? =
    runCatching { LocalDate.parse(schedule.weekStart) }.getOrNull()
        ?: scheduleStartDate(schedule.weekLabel, schedule.updatedAt)

private suspend fun findSharedScheduleForWeek(api: SchedulerApi, week: LocalDate): RemoteSchedule? {
    var offset = 0
    while (true) {
        val page = api.schedulePage(offset, limit = 100)
        page.schedules.firstOrNull { remoteScheduleStartDate(it) == week }?.let { return it }
        if (!page.hasMore || page.nextOffset <= offset) return null
        offset = page.nextOffset
    }
}

private data class NotificationFeedback(val sent: Boolean, val message: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearancePreferences(
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    paletteStyle: AppPaletteStyle,
    onPaletteStyleChange: (AppPaletteStyle) -> Unit,
    fontScale: Float,
    onFontScaleChange: (Float) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val step = 0.05f
    val scaleRange = 0.85f..1.35f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Theme", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppThemeMode.entries.forEach { option ->
                FilterChip(
                    selected = themeMode == option,
                    onClick = { onThemeModeChange(option) },
                    label = { Text(if (option == AppThemeMode.SYSTEM) "Follow system" else option.label, style = MaterialTheme.typography.bodySmall) }
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
        Text("Color palette", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppPaletteStyle.entries.forEach { option ->
                FilterChip(
                    selected = paletteStyle == option,
                    onClick = { onPaletteStyleChange(option) },
                    label = { Text(option.label, style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Box(Modifier.size(13.dp).background(option.swatch, CircleShape)) }
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
        Text(
            "App text size · ${kotlin.math.round(fontScale * 100).toInt()}%",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onFontScaleChange((fontScale - step).coerceIn(scaleRange)) },
                enabled = fontScale > scaleRange.start,
                modifier = Modifier.semantics { contentDescription = "Decrease app text size" }
            ) { Text("A−") }
            Slider(
                value = fontScale,
                onValueChange = onFontScaleChange,
                valueRange = scaleRange,
                steps = 9,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onFontScaleChange((fontScale + step).coerceIn(scaleRange)) },
                enabled = fontScale < scaleRange.endInclusive,
                modifier = Modifier.semantics { contentDescription = "Increase app text size" }
            ) { Text("A+") }
        }
        TextButton(onClick = { onFontScaleChange(1f) }, enabled = fontScale != 1f, modifier = Modifier.align(Alignment.End)) {
            Text("Reset text size")
        }
    }
}

private fun accountRoleLabel(role: String): String =
    if (role.equals("admin", ignoreCase = true)) "Administrator" else role.replaceFirstChar { it.uppercase() }

private fun accountStatusLabel(status: String): String =
    status.replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountsScreen(
    modifier: Modifier, onSwitchWorkspace: () -> Unit, accounts: List<RemoteAccount>, linkParticipants: List<AccountLinkParticipant>, loading: Boolean, error: String?,
    testNotificationBusy: Boolean, testNotificationFeedback: NotificationFeedback?, onTestNotification: () -> Unit, currentUsername: String,
    isAdmin: Boolean, fontScale: Float, onFontScaleChange: (Float) -> Unit,
    themeMode: AppThemeMode, onThemeModeChange: (AppThemeMode) -> Unit, paletteStyle: AppPaletteStyle, onPaletteStyleChange: (AppPaletteStyle) -> Unit, appLock: AppLockController,
    onRefresh: () -> Unit, onUploadPhoto: (RemoteAccount) -> Unit,
    onLinkParticipant: (RemoteAccount, Int?) -> Unit,
    onAction: suspend (RemoteAccount, String, String, String) -> Unit,
    onUpdateToolAccess: (RemoteAccount, Map<String, String>) -> Unit
) {
    var selectedAccount by remember { mutableStateOf<RemoteAccount?>(null) }
    var actionTarget by remember { mutableStateOf<RemoteAccount?>(null) }
    val actionScope = rememberCoroutineScope()
    var actionBusy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var selectedAction by remember { mutableStateOf("") }
    var temporaryPassword by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("viewer") }
    var accountQuery by rememberSaveable { mutableStateOf("") }
    var accountStatus by rememberSaveable { mutableStateOf("all") }
    val filtered = remember(accounts, accountQuery, accountStatus) {
        val query = accountQuery.trim()
        accounts.filter { account ->
            (accountStatus == "all" || account.status.equals(accountStatus, ignoreCase = true)) &&
                (account.displayName.contains(query, ignoreCase = true) ||
                    ("@${account.username}").contains(query, ignoreCase = true))
        }.sortedWith(
            compareBy<RemoteAccount> { if (it.status == "requested") 0 else 1 }
                .thenBy { it.displayName.ifBlank { it.username }.lowercase(Locale.ROOT) }
        )
    }
    fun beginAction(account: RemoteAccount, action: String) {
        selectedAccount = null
        actionTarget = account
        selectedAction = action
        actionError = null
        temporaryPassword = ""
        selectedRole = account.role.ifBlank { "viewer" }
    }
    WorkspaceSettingsScreen(
        modifier = modifier,
        workspaceLabel = "Shared Workspace",
        appLock = appLock,
        showAccounts = isAdmin
    ) { category ->
        when (category) {
            SettingsCategory.Workspace ->
                SettingsDetailRow("Switch workspace", "Shared Workspace", AppIcons.SwitchWorkspace, onSwitchWorkspace)
            SettingsCategory.Notifications -> NotificationPreferences(
                testNotificationBusy, testNotificationFeedback, onTestNotification
            )
            SettingsCategory.Accounts -> SchedulerSection {
                when {
                    loading && accounts.isEmpty() -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    error != null -> Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    accounts.isEmpty() -> Text("No accounts available.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                if (accounts.isEmpty() && !loading) {
                    TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.End)) {
                        Text("Refresh accounts")
                    }
                }
                if (accounts.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CompactOutlinedField(
                            value = accountQuery,
                            onValueChange = { accountQuery = it },
                            label = "Search accounts",
                            modifier = Modifier.weight(1f),
                            leadingIcon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            trailingIcon = if (accountQuery.isNotEmpty()) ({
                                IconButton(onClick = { accountQuery = "" }, modifier = Modifier.size(40.dp)) {
                                    Icon(AppIcons.Close, contentDescription = "Clear account search", modifier = Modifier.size(20.dp))
                                }
                            }) else null
                        )
                        IconButton(onClick = onRefresh, enabled = !loading) {
                            Icon(AppIcons.Refresh, contentDescription = "Refresh accounts")
                        }
                    }
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("all" to "All", "requested" to "Requests", "active" to "Active", "disabled" to "Disabled")
                            .forEach { (status, label) ->
                                FilterChip(selected = accountStatus == status, onClick = { accountStatus = status }, label = { Text(label) })
                            }
                    }
                    if (filtered.isEmpty()) {
                        Text("No accounts match your search or filter.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                            items(filtered, key = { it.id }) { account ->
                                ListItem(
                                    headlineContent = { Text(account.displayName.ifBlank { account.username }) },
                                    supportingContent = {
                                        Text("@${account.username} · ${accountRoleLabel(account.role)} · ${accountStatusLabel(account.status)}")
                                    },
                                    leadingContent = { AccountPhotoAvatar(account, 40.dp) },
                                    trailingContent = { Icon(AppIcons.ChevronRight, contentDescription = null) },
                                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Open account details") {
                                        selectedAccount = account
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                )
                            }
                        }
                    }
                }
            }
            SettingsCategory.Appearance -> AppearancePreferences(
                themeMode, onThemeModeChange, paletteStyle, onPaletteStyleChange, fontScale, onFontScaleChange
            )
            SettingsCategory.Security -> BiometricLockPreference(appLock)
            SettingsCategory.Backup, SettingsCategory.About -> Unit
        }
    }
    selectedAccount?.let { selected ->
        val account = accounts.firstOrNull { it.id == selected.id } ?: selected
        AccountDetailsDialog(
            account = account,
            currentUsername = currentUsername,
            participants = linkParticipants,
            loading = loading,
            onDismiss = { selectedAccount = null },
            onLinkParticipant = { onLinkParticipant(account, it) },
            onUploadPhoto = { onUploadPhoto(account) },
            onSaveToolAccess = { onUpdateToolAccess(account, it) },
            onAction = { beginAction(account, it) }
        )
    }
    if (actionTarget != null) {
        val needsPassword = selectedAction == "approve" || selectedAction == "reset"
        val needsRole = selectedAction == "approve" || selectedAction == "change_role"
        val confirmOnly = selectedAction == "decline" || selectedAction == "disable" || selectedAction == "enable" || selectedAction == "delete"
        SchedulerAlertDialog(
            onDismissRequest = { if (!actionBusy) actionTarget = null }, shape = MaterialTheme.shapes.extraLarge,
            title = { Text(when (selectedAction) { "approve" -> "Approve account"; "reset" -> "Reset password"; "change_role" -> "Change access role"; "decline" -> "Decline request?"; "disable" -> "Disable account?"; "delete" -> "Delete account permanently?"; else -> "Enable account?" }, fontWeight = FontWeight.Bold) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text((actionTarget?.displayName ?: "") + " · @" + (actionTarget?.username ?: ""), color = Muted, style = MaterialTheme.typography.bodySmall)
                if (needsRole) ParticipantChoice("Role", selectedRole, listOf("viewer" to "Viewer", "scheduler" to "Scheduler"), enabled = !actionBusy) { selectedRole = it }
                if (needsPassword) OutlinedTextField(temporaryPassword, { temporaryPassword = it; actionError = null }, enabled = !actionBusy, isError = actionError != null, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), label = { Text("Temporary password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (confirmOnly) Text(when (selectedAction) { "decline" -> "This access request will be removed."; "disable" -> "This account will lose access and be signed out."; "delete" -> "This removes the login permanently and revokes its sessions. Saved schedule and audit records are retained."; else -> "This account will regain website access." }, color = Muted, style = MaterialTheme.typography.bodySmall)
                actionError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            } },
            confirmButton = { TextButton(enabled = !actionBusy && (!needsPassword || temporaryPassword.length >= 10), onClick = {
                val target = actionTarget ?: return@TextButton
                actionBusy = true
                actionError = null
                actionScope.launch {
                    try {
                        onAction(target, selectedAction, if (needsRole) selectedRole else "", temporaryPassword)
                        temporaryPassword = ""
                        actionTarget = null
                    } catch (error: Exception) {
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        actionError = error.message ?: "Could not update the account. Try again."
                    } finally { actionBusy = false }
                }
            }) { Text(if (actionBusy) "Saving…" else when (selectedAction) { "approve" -> "Approve"; "reset" -> "Set password"; "decline" -> "Decline"; "disable" -> "Disable"; "enable" -> "Enable"; "delete" -> "Delete"; else -> "Save role" }, color = if (selectedAction == "delete" || selectedAction == "decline") MaterialTheme.colorScheme.error else if (selectedAction == "disable") Color(0xFFFFA726) else Forest) } },
            dismissButton = { TextButton(enabled = !actionBusy, onClick = { actionTarget = null }) { Text("Cancel", color = Forest) } }
        )
    }
}

@Composable
private fun AccountDetailsDialog(
    account: RemoteAccount,
    currentUsername: String,
    participants: List<AccountLinkParticipant>,
    loading: Boolean,
    onDismiss: () -> Unit,
    onLinkParticipant: (Int?) -> Unit,
    onUploadPhoto: () -> Unit,
    onSaveToolAccess: (Map<String, String>) -> Unit,
    onAction: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isCurrentAccount = account.username.equals(currentUsername, true)
    val isProtected = isCurrentAccount || account.role == "admin"
    val title = account.displayName.ifBlank { account.username }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = maxHeight * 0.9f),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.surfaceContainerHigh
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccountPhotoAvatar(account, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                            Text("@${account.username}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(AppIcons.Close, contentDescription = "Close account details")
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccountInfoLine("Role", accountRoleLabel(account.role))
                        AccountInfoLine("Status", accountStatusLabel(account.status), if (account.status == "requested") colors.error else colors.primary)
                        if (!isCurrentAccount) {
                            AccountInfoLine(
                                "Last login",
                                account.lastLoginAt.takeIf { it.isNotBlank() }?.let(::formatAccountLastLogin) ?: "Never"
                            )
                        }
                        if (account.status == "active" && !isProtected) {
                            HorizontalDivider(color = colors.outlineVariant)
                            AccountParticipantLink(account, participants, loading, onLinkParticipant)
                        }
                        if (account.status == "requested") {
                            Text("Message for administrator", style = MaterialTheme.typography.titleSmall)
                            Text(
                                account.requestNote.ifBlank { "No message was included with this request." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onUploadPhoto, enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)
                        ) {
                            Icon(AppIcons.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (account.photoDataUrl.isBlank()) "Upload account photo" else "Change account photo", textAlign = TextAlign.Center)
                        }
                        if (!isProtected && account.status != "requested") {
                            HorizontalDivider(color = colors.outlineVariant)
                            AccountToolAccess(account, loading, onSaveToolAccess)
                        }
                        if (!isProtected) {
                            HorizontalDivider(color = colors.outlineVariant)
                            Text("Account actions", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                            when (account.status) {
                                "requested" -> AdaptivePair(
                                    { field -> AccountActionButton("Approve", AppIcons.CheckCircle, colors.primary, field, !loading) { onAction("approve") } },
                                    { field -> AccountActionButton("Decline", AppIcons.Close, colors.error, field, !loading) { onAction("decline") } }
                                )
                                "active" -> {
                                    AdaptivePair(
                                        { field -> AccountActionButton("Change role", AppIcons.ManageAccounts, colors.primary, field, !loading) { onAction("change_role") } },
                                        { field -> AccountActionButton("Reset password", AppIcons.Lock, colors.primary, field, !loading) { onAction("reset") } }
                                    )
                                    AdaptivePair(
                                        { field -> AccountActionButton("Disable", AppIcons.Warning, colors.error, field, !loading) { onAction("disable") } },
                                        { field -> AccountActionButton("Delete", AppIcons.Delete, colors.error, field, !loading) { onAction("delete") } }
                                    )
                                }
                                "disabled" -> AdaptivePair(
                                    { field -> AccountActionButton("Enable", AppIcons.CheckCircle, colors.primary, field, !loading) { onAction("enable") } },
                                    { field -> AccountActionButton("Delete", AppIcons.Delete, colors.error, field, !loading) { onAction("delete") } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountParticipantLink(
    account: RemoteAccount,
    participants: List<AccountLinkParticipant>,
    loading: Boolean,
    onSave: (Int?) -> Unit
) {
    var participantId by remember(account.id, account.memberId) { mutableStateOf(account.memberId) }
    var expanded by remember(account.id) { mutableStateOf(false) }
    val participantName = participants.firstOrNull { it.id == participantId }?.name
        ?: account.memberName.takeIf { participantId != null && participantId == account.memberId && it.isNotBlank() }
        ?: if (participantId == null) "No participant linked" else "Choose participant"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Linked participant", style = MaterialTheme.typography.titleSmall)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val buttonWidth = maxWidth
            OutlinedButton(
                onClick = { expanded = true }, enabled = !loading,
                modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)
            ) {
                Text(participantName, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                Icon(AppIcons.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded, onDismissRequest = { expanded = false },
                modifier = Modifier.width(buttonWidth).heightIn(max = 320.dp)
            ) {
                DropdownMenuItem(
                    text = { Text("No participant linked") },
                    onClick = { participantId = null; expanded = false }
                )
                participants.forEach { participant ->
                    DropdownMenuItem(
                        text = { Text(participant.name) },
                        onClick = { participantId = participant.id; expanded = false }
                    )
                }
            }
        }
        Button(
            onClick = { onSave(participantId) },
            enabled = !loading && participantId != account.memberId,
            modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)
        ) { Text("Save participant link", textAlign = TextAlign.Center) }
    }
}

@Composable
private fun AccountToolAccess(
    account: RemoteAccount,
    loading: Boolean,
    onSave: (Map<String, String>) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val readOnly = account.role.equals("viewer", ignoreCase = true)
    val modes = if (readOnly) listOf("hidden", "view") else listOf("hidden", "view", "edit")
    val screens = listOf(
        Screen.HOME to "Home Page", Screen.DETAILS to "Workbook", Screen.ASSIGNMENTS to "Assignments",
        Screen.PREVIEW to "Preview & Export", Screen.PARTICIPANTS to "Participants", Screen.HISTORY to "Schedule History"
    )
    var accessDraft by remember(account.id, account.toolAccess) { mutableStateOf(account.toolAccess) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tool access", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            if (readOnly) "Viewers can only view enabled pages." else "Choose what this account can do on each page.",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
        )
        screens.forEachIndexed { index, (screen, label) ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
            val key = sharedToolKey(screen)
            val storedMode = sharedToolMode(screen, account.role, account.toolAccess)
            val currentMode = sharedToolMode(screen, account.role, accessDraft)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.destination(screen, false), contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.titleSmall)
            }
            AccountAccessModeSelector(
                modes, currentMode, enabled = !loading,
                onSelect = { mode ->
                    accessDraft = if (mode == storedMode && key !in account.toolAccess) {
                        accessDraft - key
                    } else {
                        accessDraft + (key to mode)
                    }
                }
            )
        }
        Button(
            onClick = { onSave(accessDraft) },
            enabled = !loading && accessDraft != account.toolAccess,
            modifier = Modifier.fillMaxWidth().heightIn(min = SchedulerActionHeight)
        ) { Text("Save access settings", textAlign = TextAlign.Center) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountAccessModeSelector(modes: List<String>, selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 68.dp * modes.size * fontScale) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = mode == selected,
                        onClick = { onSelect(mode) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index, modes.size)
                    ) { Text(mode.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium) }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                modes.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = mode == selected, enabled = enabled, role = Role.RadioButton,
                            onClick = { onSelect(mode) }
                        ).heightIn(min = SchedulerActionHeight).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == selected, onClick = null, enabled = enabled)
                        Text(mode.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPreferences(busy: Boolean, feedback: NotificationFeedback?, onTest: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { androidx.core.app.NotificationManagerCompat.from(context) }
    var enabled by remember(manager) { mutableStateOf(manager.areNotificationsEnabled()) }
    val lifecycle = (context as? MainActivity)?.lifecycle
    DisposableEffect(lifecycle, manager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = manager.areNotificationsEnabled()
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsDetailRow(
            title = "Android notification settings",
            subtitle = if (enabled) "Enabled on this device" else "Disabled on this device",
            icon = AppIcons.Notifications
        ) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            }
            runCatching { context.startActivity(intent) }
                .onFailure { Toast.makeText(context, "Could not open Android settings.", Toast.LENGTH_SHORT).show() }
        }
        OutlinedButton(onClick = onTest, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (busy) "Sending…" else "Send test notification")
        }
        feedback?.let {
            val colors = MaterialTheme.colorScheme
            Text(
                it.message,
                color = if (it.sent) colors.onSurfaceVariant else colors.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private enum class SettingsCategory(val title: String, val icon: ImageVector) {
    Workspace("Workspace", AppIcons.Apartment),
    Appearance("Appearance", AppIcons.Palette),
    Security("Security", AppIcons.Lock),
    Notifications("Notifications", AppIcons.Notifications),
    Backup("Backup", AppIcons.CloudUpload),
    Accounts("Accounts & Access", AppIcons.Groups),
    About("About", AppIcons.Info)
}

@Composable
private fun WorkspaceSettingsScreen(
    modifier: Modifier,
    workspaceLabel: String,
    appLock: AppLockController,
    localWorkspace: Boolean = false,
    showAccounts: Boolean = false,
    content: @Composable ColumnScope.(SettingsCategory) -> Unit
) {
    var selected by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    PageColumn(modifier) {
        Box(Modifier.padding(bottom = 16.dp)) {
            PageHeading(
                if (localWorkspace) "Settings" else "Settings & Accounts",
                titleStyle = MaterialTheme.typography.titleMedium
            )
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsCategory.entries.forEach { item ->
                val visible = when (item) {
                    SettingsCategory.Notifications -> !localWorkspace
                    SettingsCategory.Backup -> localWorkspace
                    SettingsCategory.Accounts -> showAccounts
                    else -> true
                }
                if (visible) {
                    val subtitle = when (item) {
                        SettingsCategory.Workspace -> workspaceLabel
                        SettingsCategory.Appearance -> "Theme, palette and text size"
                        SettingsCategory.Security -> if (appLock.state.enabled) "App lock on" else "App lock off"
                        SettingsCategory.Notifications -> "Assignment alerts and device settings"
                        SettingsCategory.Backup -> "Back up or restore this device"
                        SettingsCategory.Accounts -> "Manage roles and permissions"
                        SettingsCategory.About -> "Version ${BuildConfig.VERSION_NAME}"
                    }
                    SettingsCategorySection(
                        category = item,
                        subtitle = subtitle,
                        expanded = selected == item,
                        onClick = { selected = if (selected == item) null else item }
                    ) {
                        if (item == SettingsCategory.About) AboutPreferences(localWorkspace)
                        else content(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategorySection(
    category: SettingsCategory,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column {
            ListItem(
                headlineContent = { Text(category.title) },
                supportingContent = { Text(subtitle) },
                leadingContent = { Icon(category.icon, contentDescription = null) },
                trailingContent = { Icon(if (expanded) AppIcons.ExpandMore else AppIcons.ChevronRight, contentDescription = null) },
                modifier = Modifier.clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onClick),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
            if (expanded) Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsDetailRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) ({ Text(subtitle) }) else null,
        leadingContent = if (icon != null) ({ Icon(icon, contentDescription = null) }) else null,
        trailingContent = { Icon(AppIcons.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
private fun AboutPreferences(localWorkspace: Boolean) {
    val context = LocalContext.current
    var changelogOpen by rememberSaveable { mutableStateOf(false) }
    var developerOpen by rememberSaveable { mutableStateOf(false) }
    var licenseInfoOpen by rememberSaveable { mutableStateOf(false) }
    var privacyOpen by rememberSaveable { mutableStateOf(false) }
    val separator = MaterialTheme.colorScheme.outlineVariant
    SettingsDetailRow("Developer", "Charle Dave") { developerOpen = true }
    HorizontalDivider(color = separator)
    SettingsDetailRow("Changelog") { changelogOpen = true }
    HorizontalDivider(color = separator)
    SettingsDetailRow("GitHub repository", "charledave2/meeting-scheduler") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/charledave2/meeting-scheduler"))) }
            .onFailure { Toast.makeText(context, context.getString(R.string.ui_no_app_is_available_to_open_this_link), Toast.LENGTH_SHORT).show() }
    }
    HorizontalDivider(color = separator)
    SettingsDetailRow("License") { licenseInfoOpen = true }
    HorizontalDivider(color = separator)
    SettingsDetailRow("Privacy") { privacyOpen = true }
    if (changelogOpen) InstalledBuildChangelogDialog(onDismiss = { changelogOpen = false })
    if (developerOpen) DeveloperInfoDialog(onDismiss = { developerOpen = false })
    if (licenseInfoOpen) SchedulerAlertDialog(
        onDismissRequest = { licenseInfoOpen = false },
        title = { Text("License information") },
        text = { Text(context.getString(R.string.ui_an_app_level_open_source_license_has_not_been_specified_in_this_repository)) },
        confirmButton = { TextButton(onClick = { licenseInfoOpen = false }) { Text("Okay") } }
    )
    if (privacyOpen) SchedulerAlertDialog(
        onDismissRequest = { privacyOpen = false },
        title = { Text("Privacy") },
        text = {
            Text(
                if (localWorkspace) "Participants and schedules for this workspace are stored on this device. Workbook capture and app updates use the internet."
                else "The app uses its connected cloud service to sync account, profile, participant and meeting schedule data with authorized users. Theme and font preferences are stored on this device. If notifications are enabled, Firebase Cloud Messaging is used to deliver assignment alerts. The app contains no ads or analytics SDK."
            )
        },
        confirmButton = { TextButton(onClick = { privacyOpen = false }) { Text("Close") } }
    )
}

@Composable
private fun DeveloperInfoDialog(onDismiss: () -> Unit) {
    SchedulerAlertDialog(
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
    SchedulerAlertDialog(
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

@Composable
private fun AccountPhotoAvatar(account: RemoteAccount, size: androidx.compose.ui.unit.Dp) {
    val bitmap = rememberAvatarBitmap(account.photoDataUrl)
    if (bitmap != null) {
        Image(bitmap, contentDescription = account.displayName + " profile photo", contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(Modifier.size(size).background(ForestContainer, CircleShape), contentAlignment = Alignment.Center) {
            Text(account.displayName.split(" ").take(2).mapNotNull { it.firstOrNull() }.joinToString("").ifBlank { "?" }.uppercase(), color = Forest, fontWeight = FontWeight.Bold, fontSize = (size.value * .30f).sp)
        }
    }
}

@Composable
private fun AccountInfoLine(label: String, value: String, tint: Color = Muted) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(value, color = tint, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatAccountLastLogin(value: String): String {
    val instant = runCatching { Instant.parse(value) }.getOrNull() ?: return "Unknown"
    val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
    return formatter.format(instant)
}

@Composable
private fun AccountActionButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = SchedulerActionHeight),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

private fun String.htmlSafe(): String = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

private fun renderSchedulePng(context: Context, exportHtml: String, onSuccess: (Intent) -> Unit, onFailure: (String) -> Unit) {
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val outputWidth = SCHEDULE_EXPORT_WIDTH_PX
    val outputHeight = SCHEDULE_EXPORT_HEIGHT_PX
    var hostContext: Context = context
    while (hostContext !is android.app.Activity && hostContext is android.content.ContextWrapper) {
        val base = hostContext.baseContext
        if (base === hostContext) break
        hostContext = base
    }
    val activityRoot = (hostContext as? android.app.Activity)?.findViewById<android.view.ViewGroup>(android.R.id.content)
    if (activityRoot == null) {
        onFailure(context.getString(R.string.ui_could_not_prepare_the_png_renderer_reopen_preview_export_and_try_again))
        return
    }
    val renderer = WebView(context)
    renderer.visibility = View.INVISIBLE
    activityRoot.addView(renderer, android.widget.FrameLayout.LayoutParams(outputWidth, outputHeight))
    var captureStarted = false
    fun removeRenderer(view: WebView) {
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        runCatching { view.stopLoading(); view.destroy() }
    }
    fun captureRenderedSchedule(view: WebView) {
        if (captureStarted) return
        captureStarted = true
        try {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(outputWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(outputHeight, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, outputWidth, outputHeight)
            val bitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
            bitmap.density = SCHEDULE_EXPORT_DPI
            view.visibility = View.VISIBLE
            view.draw(Canvas(bitmap))
            view.visibility = View.INVISIBLE
            removeRenderer(view)
            val file = File(File(context.cacheDir, "exports").apply { mkdirs() }, "meeting-schedule.png")
            Thread {
                val saved = runCatching {
                    FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        clipData = android.content.ClipData.newUri(context.contentResolver, "Meeting schedule PNG", uri)
                    }
                    intent
                }
                bitmap.recycle()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    saved.onSuccess { intent -> onSuccess(intent) }
                        .onFailure { onFailure("Could not create the export image: ${it.message ?: "try again"}") }
                }
            }.start()
        } catch (error: Exception) {
            removeRenderer(view)
            onFailure("Could not create the export image: ${error.message ?: "try again"}")
        }
    }
    renderer.apply {
        setBackgroundColor(android.graphics.Color.WHITE)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.blockNetworkLoads = true
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean = true
            override fun onPageFinished(view: WebView, url: String?) {
                fitScheduleWebView(
                    view = view,
                    targetWidthPx = outputWidth,
                    targetHeightPx = outputHeight,
                    density = density,
                    onReady = { captureRenderedSchedule(view) },
                    onFailure = {
                        if (!captureStarted) {
                            captureStarted = true
                            removeRenderer(view)
                            onFailure(context.getString(R.string.ui_could_not_measure_the_full_schedule_for_png_try_again))
                        }
                    }
                )
            }
        }
        measure(
            View.MeasureSpec.makeMeasureSpec(outputWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(outputHeight, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, outputWidth, outputHeight)
        loadDataWithBaseURL("file:///android_asset/", exportHtml, "text/html", "UTF-8", null)
        postDelayed({
            if (!captureStarted) {
                captureStarted = true
                removeRenderer(this)
                onFailure("PNG creation did not finish. Check the preview and try again.")
            }
        }, 12_000L)
    }
}


private fun SavedSchedule.toLocalJson() = JSONObject()
    .put("week", week).put("saved", saved).put("weekStart", weekStart)
    .put("reading", reading).put("openingSong", openingSong).put("closingSong", closingSong)
    .put("chairman", chairman).put("openingPrayer", openingPrayer).put("closingPrayer", closingPrayer)
    .put("adviser", adviser).put("audienceGroup", audienceGroup)
    .put("meetingDate", meetingDate?.toString()).put("meetingStart", meetingStart?.toString())
    .put("assignments", JSONArray().apply { assignments.forEach { put(it.toJson()) } })

private fun JSONArray.localObjects() = (0 until length()).map { getJSONObject(it) }

private fun JSONObject.toLocalSchedule(): SavedSchedule {
    val date = LocalDate.parse(getString("weekStart"))
    require(date.dayOfWeek == java.time.DayOfWeek.MONDAY)
    val meeting = optString("meetingDate").takeIf { it.isNotBlank() }?.let(LocalDate::parse)
    require(meeting == null || (meeting >= date && meeting <= date.plusDays(6)))
    return SavedSchedule(
        getString("week"), getString("reading"), getString("saved"), date.toString(),
        getString("openingSong"), getString("closingSong"),
        getJSONArray("assignments").localObjects().map { it.toAssignment() },
        getString("chairman"), getString("openingPrayer"), getString("adviser"), getString("audienceGroup"),
        meeting, optString("meetingStart").takeIf { it.isNotBlank() }?.let(java.time.LocalTime::parse),
        optString("closingPrayer", "")
    )
}

private fun Participant.toLocalJson() = JSONObject()
    .put("id", id).put("name", name).put("appointment", appointment).put("service", service)
    .put("gender", gender).put("enabled", enabled).put("unbaptized", unbaptized)

private fun JSONObject.toLocalParticipant() = Participant(
    getString("name"), getString("appointment"), getString("service"), getString("gender"),
    getBoolean("enabled"), getInt("id"), getBoolean("unbaptized")
).also { require(it.id > 0 && it.name.isNotBlank()) }

internal data class DeviceWorkspace(
    val name: String,
    val meetingDay: java.time.DayOfWeek,
    val participants: List<Participant> = emptyList(),
    val drafts: List<SavedSchedule> = emptyList(),
    val history: List<SavedSchedule> = emptyList(),
    val downloads: List<SavedSchedule> = emptyList(),
    val selectedWeek: String = "",
    val meetingStart: java.time.LocalTime = defaultLocalMeetingStart
) {
    fun metadataJson() = JSONObject()
        .put("format", "jw-meeting-manager-local").put("version", 1)
        .put("name", name).put("meetingDay", meetingDay.name).put("selectedWeek", selectedWeek)
        .put("meetingStart", meetingStart.toString())

    fun toJson() = metadataJson()
        .put("participants", JSONArray().apply { participants.forEach { put(it.toLocalJson()) } })
        .put("drafts", JSONArray().apply { drafts.forEach { put(it.toLocalJson()) } })
        .put("history", JSONArray().apply { history.forEach { put(it.toLocalJson()) } })
        .put("downloads", JSONArray().apply { downloads.forEach { put(it.toLocalJson()) } })

    companion object {
        fun read(raw: String): DeviceWorkspace {
            val json = JSONObject(raw)
            require(json.getString("format") == "jw-meeting-manager-local" && json.getInt("version") == 1)
            val name = json.getString("name").trim()
            require(name.isNotBlank() && name.length <= 80)
            val selectedWeek = json.getString("selectedWeek")
            require(selectedWeek.isEmpty() || LocalDate.parse(selectedWeek).dayOfWeek == java.time.DayOfWeek.MONDAY)
            val day = java.time.DayOfWeek.valueOf(json.getString("meetingDay"))
            val start = json.optString("meetingStart").takeIf { it.isNotBlank() }?.let(java.time.LocalTime::parse)
                ?: defaultLocalMeetingStart
            val people = json.getJSONArray("participants").localObjects().map { it.toLocalParticipant() }
            require(people.map { it.id }.distinct().size == people.size)
            fun schedules(key: String) = json.getJSONArray(key).localObjects()
                .map { it.toLocalSchedule() }.also { entries ->
                    require(entries.map { it.weekStart }.distinct().size == entries.size)
                }
            return DeviceWorkspace(
                name, day, people,
                schedules("drafts"), schedules("history").map { it.withLocalMeetingDefaults(day, start) },
                schedules("downloads"), selectedWeek, start
            )
        }
    }
}


private const val localBackupLimitBytes = 16 * 1024 * 1024

// Keep the portable backup format separate from the records kept on this device.
private class DeviceWorkspaceStore(private val preferences: android.content.SharedPreferences) {
    fun load(): DeviceWorkspace? {
        val raw = preferences.getString("workspace", null) ?: return null
        val profile = JSONObject(raw)
        if (profile.optInt("storageVersion") != 2) return DeviceWorkspace.read(raw)

        val stored = preferences.all
        for (collection in listOf("participants", "drafts", "history", "downloads")) {
            val prefix = "$collection:"
            val rows = stored.entries.filter { it.key.startsWith(prefix) }.sortedBy { it.key }
            profile.put(collection, JSONArray().apply {
                rows.forEach { put(JSONObject(it.value as String)) }
            })
        }
        return DeviceWorkspace.read(profile.toString())
    }

    fun save(previous: DeviceWorkspace?, next: DeviceWorkspace) {
        val currentProfile = preferences.getString("workspace", null)
        val hasRecords = currentProfile?.let {
            runCatching { JSONObject(it).optInt("storageVersion") == 2 }.getOrDefault(false)
        } ?: false
        val original = if (hasRecords) previous else null
        val editor = preferences.edit()
        if (original == null) {
            for (key in preferences.all.keys) if (':' in key) editor.remove(key)
        }
        if (original == null || original.name != next.name || original.meetingDay != next.meetingDay ||
            original.meetingStart != next.meetingStart || original.selectedWeek != next.selectedWeek) {
            editor.putString("workspace", next.metadataJson().put("storageVersion", 2).toString())
        }

        fun <T> writeRecords(
            collection: String, before: List<T>?, after: List<T>, keyOf: (T) -> String, json: (T) -> JSONObject
        ) {
            if (before === after) return
            val old = before.orEmpty().associateBy(keyOf)
            val current = after.associateBy(keyOf)
            old.keys.filterNot(current::containsKey).forEach { editor.remove("$collection:$it") }
            current.forEach { (key, value) ->
                if (old[key] != value) editor.putString("$collection:$key", json(value).toString())
            }
        }

        writeRecords("participants", original?.participants, next.participants, { it.id.toString() }, Participant::toLocalJson)
        writeRecords("drafts", original?.drafts, next.drafts, { it.weekStart }, SavedSchedule::toLocalJson)
        writeRecords("history", original?.history, next.history, { it.weekStart }, SavedSchedule::toLocalJson)
        writeRecords("downloads", original?.downloads, next.downloads, { it.weekStart }, SavedSchedule::toLocalJson)
        editor.apply()
    }
}

private val participantCsvColumns = listOf("Name", "Gender", "Appointment", "Service Status", "Baptism Status", "Status")
private const val participantCsvLimit = 2 * 1024 * 1024
private const val participantCsvRowLimit = 3000

private data class ParticipantCsvRow(val line: Int, val fields: List<String>)
private data class ParticipantImportPreview(val entries: List<Participant>, val issues: List<String>, val duplicates: List<String>)

private fun participantImportNameKey(name: String): String =
    name.trim().replace(Regex("""\s+"""), " ").lowercase(Locale.ROOT)

private fun readParticipantCsv(input: java.io.InputStream): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val size = input.read(buffer)
        if (size < 0) break
        require(output.size() + size <= participantCsvLimit) { "Use a CSV file under 2 MB." }
        output.write(buffer, 0, size)
    }
    return try {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(output.toByteArray())).toString().removePrefix("\uFEFF")
    } catch (_: java.nio.charset.CharacterCodingException) {
        throw IllegalArgumentException("Save the template as CSV UTF-8 and try again.")
    }
}

private fun parseParticipantCsvRows(text: String): List<ParticipantCsvRow> {
    val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val delimiter = if (';' in firstLine && ',' !in firstLine) ';' else ','
    val rows = mutableListOf<ParticipantCsvRow>()
    val fields = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var afterQuote = false
    var line = 1
    var rowLine = 1
    var index = 0

    fun endField() {
        fields.add(field.toString().trim())
        field.setLength(0)
        afterQuote = false
    }
    fun endRow() {
        endField()
        if (fields.any { it.isNotBlank() }) {
            require(rows.size <= participantCsvRowLimit) { "Import up to $participantCsvRowLimit participants per file." }
            rows.add(ParticipantCsvRow(rowLine, fields.toList()))
        }
        fields.clear()
    }

    while (index < text.length) {
        val char = text[index++]
        val newline = char == '\r' || char == '\n'
        if (char == '\r' && text.getOrNull(index) == '\n') index++
        when {
            quoted && char == '"' && text.getOrNull(index) == '"' -> {
                field.append('"')
                index++
            }
            quoted && char == '"' -> {
                quoted = false
                afterQuote = true
            }
            quoted -> field.append(if (newline) '\n' else char)
            char == delimiter -> endField()
            newline -> endRow()
            afterQuote && (char == ' ' || char == '\t') -> Unit
            afterQuote -> throw IllegalArgumentException("Line $line: unexpected text after a closing quote.")
            char == '"' && field.isEmpty() -> quoted = true
            char == '"' -> throw IllegalArgumentException("Line $line: put quotes around the whole CSV field.")
            else -> field.append(char)
        }
        if (newline) {
            line++
            if (!quoted) rowLine = line
        }
    }
    require(!quoted) { "Line $rowLine: missing closing quote." }
    endRow()
    return rows
}

private fun parseParticipantImport(text: String, existing: List<Participant>): ParticipantImportPreview {
    val rows = parseParticipantCsvRows(text)
    require(rows.isNotEmpty()) { "The CSV is empty. Download the participant template to get started." }
    val expected = participantCsvColumns.map { it.lowercase(Locale.ROOT) }
    // Older templates had a UTF-8 BOM. Some editors save its misdecoded bytes as header text.
    val legacyBom = Regex("""^(?:\uFEFF|\u00EF\u00BB\u00BF|\u00C3\u00AF\u00C2\u00BB\u00C2\u00BF)+""")
    val columns = rows.first().fields
        .map { it.replaceFirst(legacyBom, "").trim().lowercase(Locale.ROOT) }
        .dropLastWhile { it.isEmpty() }
    require(columns.distinct().size == columns.size && columns.all { it in expected } &&
        expected.take(2).all { it in columns }) {
        "The CSV must have Name and Gender headers. Use the template’s column names for optional details."
    }
    val positions = expected.map(columns::indexOf)
    val names = existing.mapTo(mutableSetOf()) { participantImportNameKey(it.name) }
    val result = mutableListOf<Participant>()
    val issues = mutableListOf<String>()
    val duplicates = mutableListOf<String>()

    for ((line, fields) in rows.drop(1)) {
        if (fields.drop(columns.size).any { it.isNotBlank() }) {
            issues += "Line $line: found values with no matching header."
            continue
        }
        fun field(index: Int) = fields.getOrNull(positions[index]).orEmpty()
        val name = field(0)
        fun value(index: Int) = field(index).lowercase(Locale.ROOT).replace('_', ' ')
        val gender = value(1)
        val rawAppointment = value(2)
        val rawService = value(3)
        val baptism = value(4)
        val status = value(5)
        val unbaptized = baptism == "unbaptized"
        val appointment = when (rawAppointment) {
            "", "publisher" -> "publisher"
            "ministerial", "ministerial servant" -> "ministerial"
            "elder" -> "elder"
            else -> null
        }
        val service = when (rawService) {
            "", "none", "publisher" -> "none"
            "regular pioneer" -> "regular_pioneer"
            else -> null
        }
        val issue = when {
            name.isBlank() || name.length > 120 || name.any { it.isISOControl() } -> "Enter a name of 1–120 characters."
            gender !in setOf("brother", "sister") -> "Gender must be Brother or Sister."
            appointment == null -> "Use Publisher, Ministerial servant, or Elder for Appointment."
            service == null -> "Use Publisher or Regular pioneer for Service Status."
            baptism !in setOf("", "baptized", "unbaptized") -> "Use Baptized or Unbaptized for Baptism Status."
            status !in setOf("", "active", "inactive") -> "Use Active or Inactive for Status."
            (unbaptized || gender == "sister") && appointment != "publisher" -> "Elder and Ministerial servant require a baptized brother."
            unbaptized && service == "regular_pioneer" -> "An unbaptized participant can’t be marked as a regular pioneer."
            else -> null
        }
        if (issue != null) {
            issues += "Line $line: $issue"
        } else if (!names.add(participantImportNameKey(name))) {
            duplicates += "Line $line · $name"
        } else {
            result += Participant(
                name = name, gender = gender, enabled = status != "inactive", unbaptized = unbaptized,
                appointment = if (unbaptized) "" else requireNotNull(appointment),
                service = if (unbaptized) "" else requireNotNull(service)
            )
        }
    }
    return ParticipantImportPreview(result, issues, duplicates)
}

internal fun List<SavedSchedule>.withLocalSchedule(value: SavedSchedule) =
    filterNot { it.weekStart == value.weekStart } + value

private val defaultLocalMeetingStart = java.time.LocalTime.of(18, 0)

private fun SavedSchedule.withLocalMeetingDefaults(day: java.time.DayOfWeek, start: java.time.LocalTime) =
    copy(meetingDate = meetingDate ?: LocalDate.parse(weekStart).plusDays((day.value - 1).toLong()),
        meetingStart = meetingStart ?: start)

private fun SavedSchedule.retimeLocalProgram(start: java.time.LocalTime): SavedSchedule {
    val minutes = java.time.Duration.between(meetingStart ?: defaultLocalMeetingStart, start).toMinutes()
    if (minutes == 0L) return copy(meetingStart = start)
    return copy(
        meetingStart = start,
        assignments = assignments.map { part ->
            val time = runCatching { java.time.LocalTime.parse(part.time) }.getOrNull()
            if (time == null) part else part.copy(time = time.plusMinutes(minutes).toString())
        }
    )
}

private fun SavedSchedule.localMeetingLabel(): String {
    val date = meetingDate?.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)) ?: week
    val time = meetingStart?.format(localMeetingClock)
    return listOfNotNull(date, time).joinToString(" · ")
}

@Composable
private fun MeetingScheduleContext(text: String, showCalendarIcon: Boolean = true) {
    Surface(shape = MaterialTheme.shapes.medium, color = ForestContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showCalendarIcon) {
                Icon(AppIcons.CalendarMonth, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

private fun localWeek(date: LocalDate) = date.minusDays((date.dayOfWeek.value - 1).toLong())

private fun nextLocalMeetingWeek(today: LocalDate, day: java.time.DayOfWeek): LocalDate {
    val week = localWeek(today)
    return if (week.plusDays((day.value - 1).toLong()).isBefore(today)) week.plusWeeks(1) else week
}

private fun blankLocalSchedule(week: LocalDate) = SavedSchedule(
    week = week.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)),
    reading = "", saved = "", weekStart = week.toString(), openingSong = "", closingSong = ""
)

@Composable
private fun DeviceWorkspaceApp(
    onOpenShared: () -> Unit,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    paletteStyle: AppPaletteStyle,
    onPaletteStyleChange: (AppPaletteStyle) -> Unit,
    fontScale: Float,
    onFontScaleChange: (Float) -> Unit,
    appLock: AppLockController
) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("meeting_scheduler_device_only", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val deviceStore = remember(preferences) { DeviceWorkspaceStore(preferences) }
    var workspace by remember(deviceStore) { mutableStateOf(runCatching { deviceStore.load() }.getOrNull()) }
    var pageName by rememberSaveable { mutableStateOf(Screen.HOME.name) }
    var backPages by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val screenState = rememberSaveableStateHolder()
    val page = Screen.valueOf(pageName)
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var workspacePickerOpen by remember { mutableStateOf(false) }
    var captureWeek by remember { mutableStateOf<String?>(null) }
    var captureBusy by remember { mutableStateOf(false) }
    var captureRequest by remember { mutableIntStateOf(0) }
    var captureRefreshRequested by remember { mutableStateOf(false) }
    var captureLog by remember { mutableStateOf(emptyList<String>()) }
    var captureResult by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var fileBusy by remember { mutableStateOf(false) }
    var localSaveFeedback by remember { mutableStateOf<String?>(null) }
    var localExportType by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<DeviceWorkspace?>(null) }
    var pendingCreate by remember { mutableStateOf<DeviceWorkspace?>(null) }
    var participantImportOpen by rememberSaveable { mutableStateOf(false) }
    var participantImportMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var participantImport by remember { mutableStateOf<ParticipantImportPreview?>(null) }
    var previewWeek by rememberSaveable { mutableStateOf<String?>(null) }
    var historyPreview by remember { mutableStateOf<SavedSchedule?>(null) }
    val previewWebView = remember { mutableStateOf<WebView?>(null) }
    val available = remember { Screen.entries.toSet() }

    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun update(value: DeviceWorkspace) {
        deviceStore.save(workspace, value)
        workspace = value
    }
    val localSelectedWeek = workspace?.let { it.selectedWeek.ifBlank { localWeek(LocalDate.now()).toString() } }
    LaunchedEffect(page, localSelectedWeek, captureRequest, fileBusy) {
        if (page != Screen.DETAILS || fileBusy) return@LaunchedEffect
        val week = localSelectedWeek ?: return@LaunchedEffect
        val data = workspace ?: return@LaunchedEffect
        val refresh = captureRefreshRequested
        captureRefreshRequested = false
        val date = LocalDate.parse(week)
        fun DeviceWorkspace.draftForWeek() =
            drafts.firstOrNull { it.weekStart == week } ?: history.firstOrNull { it.weekStart == week }

        if (!refresh) {
            val draft = data.draftForWeek()
            if (draft?.hasLocalWorkbookContent() == true) {
                if (data.drafts.none { it.weekStart == week }) update(data.copy(drafts = data.drafts.withLocalSchedule(draft)))
                return@LaunchedEffect
            }
            val cached = data.downloads.firstOrNull { it.weekStart == week }
            if (cached != null) {
                val timing = (draft ?: blankLocalSchedule(date)).withLocalMeetingDefaults(data.meetingDay, data.meetingStart)
                update(data.copy(drafts = data.drafts.withLocalSchedule(cached.applyLocalWorkbookTo(timing).draft)))
                return@LaunchedEffect
            }
        }
        captureWeek = week
        captureBusy = true
        captureLog = emptyList()
        captureResult = null
        try {
            val result = SchedulerApi(context).capturePublicWorkbook(week) { line ->
                withContext(Dispatchers.Main.immediate) { captureLog = (captureLog + line).takeLast(10) }
            }
            val template = blankLocalSchedule(date).copy(
                reading = result.meta.optString("reading"),
                openingSong = result.meta.optString("openingSong"),
                closingSong = result.meta.optString("closingSong"),
                assignments = result.parts.map { it.toAssignment() },
                meetingStart = defaultLocalMeetingStart
            )
            val latest = workspace ?: return@LaunchedEffect
            if (pageName != Screen.DETAILS.name ||
                latest.selectedWeek.ifBlank { localWeek(LocalDate.now()).toString() } != week
            ) return@LaunchedEffect
            val existing = latest.draftForWeek()
            val applyNow = existing?.hasLocalWorkbookContent() != true
            val timing = (existing ?: blankLocalSchedule(date)).withLocalMeetingDefaults(latest.meetingDay, latest.meetingStart)
            update(latest.copy(
                drafts = if (applyNow) latest.drafts.withLocalSchedule(template.applyLocalWorkbookTo(timing).draft) else latest.drafts,
                downloads = latest.downloads.withLocalSchedule(template)
            ))
            captureResult = (if (applyNow) "Workbook captured and applied to the draft. Available offline."
                else "Workbook captured and saved offline. Apply it when you’re ready.") to true
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            val detail = error.message ?: context.getString(R.string.ui_check_your_connection_and_try_again)
            captureLog = (captureLog + detail).takeLast(10)
            captureResult = "Couldn’t capture this workbook. $detail" to false
        } finally {
            captureBusy = false
        }
    }
    fun navigate(next: Screen, rememberSource: Boolean = false) {
        if (next == page && next != Screen.HOME) return
        backPages = when {
            !rememberSource -> arrayListOf()
            else -> workflowHistoryOnNavigate(page, next, backPages)
        }
        previewWeek = null
        localSaveFeedback = null
        pageName = next.name
    }


    val downloadParticipantTemplate = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && !fileBusy) scope.launch {
            fileBusy = true
            try {
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Couldn’t open the template file.")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(participantCsvColumns.joinToString(","))
                        writer.write("\r\n")
                    }
                }
                participantImportMessage = "Participant template saved." to false
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                participantImportMessage = "Couldn’t save the participant template." to true
            } finally {
                fileBusy = false
            }
        }
    }
    val chooseParticipantCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val existing = workspace?.participants
        if (uri != null && existing != null && !fileBusy) scope.launch {
            fileBusy = true
            try {
                participantImport = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Couldn’t open the CSV file.")
                    parseParticipantImport(stream.use(::readParticipantCsv), existing)
                }
                participantImportOpen = false
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                val detail = if (error is IllegalArgumentException) error.message ?: "Invalid CSV file." else "Couldn’t read the participant CSV file."
                participantImportMessage = detail to true
            } finally {
                fileBusy = false
            }
        }
    }

    if (participantImportOpen) {
        var showColumnGuide by rememberSaveable { mutableStateOf(false) }
        SchedulerAlertDialog(
        onDismissRequest = { if (!fileBusy) participantImportOpen = false },
        title = { Text("Import participants") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Download the template, fill it in, then choose the completed CSV to review it.")
                TextButton(onClick = { showColumnGuide = !showColumnGuide }) {
                    Text(if (showColumnGuide) "Hide column guide" else "Show column guide")
                }
                if (showColumnGuide) Text("Name and Gender are required. Save the completed file as CSV UTF-8.")
                if (showColumnGuide) Text("Gender: Brother or Sister\nAppointment: Publisher, Ministerial servant, or Elder\nService Status: Publisher or Regular pioneer\nBaptism Status: Baptized or Unbaptized\nStatus: Active or Inactive",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
                if (showColumnGuide) Text("Blank optional fields default to Publisher, Baptized, and Active. Existing names are skipped.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = { downloadParticipantTemplate.launch("participants-template.csv") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !fileBusy
                ) { Text("Download template") }
                participantImportMessage?.let { (detail, error) ->
                    Text(detail, color = if (error) MaterialTheme.colorScheme.error else Muted,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (fileBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !fileBusy, onClick = {
                participantImportMessage = null
                chooseParticipantCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
            }) { Text("Choose CSV file") }
        },
        dismissButton = { TextButton(enabled = !fileBusy, onClick = { participantImportOpen = false }) { Text("Cancel") } }
    )
    }

    participantImport?.let { preview ->
        var review by remember(preview) { mutableStateOf(if (preview.entries.isNotEmpty()) "Ready" else if (preview.issues.isNotEmpty()) "Errors" else "Skipped") }
        SchedulerAlertDialog(
            onDismissRequest = { participantImport = null },
            title = { Text("Review participant import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Ready" to preview.entries.size, "Skipped" to preview.duplicates.size, "Errors" to preview.issues.size)
                            .forEach { (label, count) ->
                                FilterChip(selected = review == label, onClick = { review = label }, label = { Text("$label ($count)") })
                            }
                    }
                    key(review) {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (review) {
                                "Ready" -> {
                                    if (preview.entries.isEmpty()) item { Text("No participants ready to import.", color = Muted) }
                                    itemsIndexed(preview.entries) { _, person ->
                                        Column {
                                            Text(person.name, style = MaterialTheme.typography.titleSmall)
                                            val details = buildList {
                                                add(genderLabel(person.gender))
                                                if (person.unbaptized) add("Unbaptized")
                                                else {
                                                    add(appointmentLabel(person.appointment))
                                                    if (person.isRegularPioneer) add("Regular Pioneer")
                                                }
                                                if (!person.enabled) add("Inactive")
                                            }
                                            Text(details.joinToString(" · "), color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                "Skipped" -> {
                                    if (preview.duplicates.isEmpty()) item { Text("No duplicate names.", color = Muted) }
                                    itemsIndexed(preview.duplicates) { _, duplicate -> Text(duplicate, style = MaterialTheme.typography.bodySmall) }
                                }
                                else -> {
                                    if (preview.issues.isEmpty()) item { Text("No invalid rows.", color = Muted) }
                                    itemsIndexed(preview.issues) { _, issue -> Text(issue, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                    if (preview.issues.isNotEmpty() || preview.duplicates.isNotEmpty()) {
                        Text("Only rows marked Ready will be added.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (preview.entries.isNotEmpty()) {
                        val latest = workspace
                        if (latest != null) {
                            val names = latest.participants.mapTo(mutableSetOf()) { participantImportNameKey(it.name) }
                            val newEntries = preview.entries.filter { names.add(participantImportNameKey(it.name)) }
                            val lastId = latest.participants.maxOfOrNull { it.id } ?: 0
                            if (newEntries.size > Int.MAX_VALUE - lastId) {
                                message("Couldn’t assign participant IDs. No participants were imported.")
                            } else if (newEntries.isEmpty()) {
                                message("No new participants to import.")
                            } else {
                                update(latest.copy(participants = latest.participants + newEntries.mapIndexed { index, person ->
                                    person.copy(id = lastId + index + 1)
                                }))
                                message("Imported ${newEntries.size} participants on this device.")
                            }
                        }
                    }
                    participantImport = null
                }) { Text(if (preview.entries.isEmpty()) "Done" else "Import ${preview.entries.size}") }
            },
            dismissButton = {
                if (preview.entries.isNotEmpty()) TextButton(onClick = { participantImport = null }) { Text("Cancel") }
            }
        )
    }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val snapshot = workspace
        if (uri != null && snapshot != null) scope.launch {
            fileBusy = true
            try {
                withContext(Dispatchers.IO) {
                    val bytes = snapshot.toJson().toString().toByteArray(Charsets.UTF_8)
                    require(bytes.size <= localBackupLimitBytes) { "This workspace is too large for a restorable backup (16 MB limit)." }
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn’t open backup file.")
                    output.use { it.write(bytes) }
                }
                message("Workspace backup saved.")
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                message(if (error is IllegalArgumentException) error.message ?: "Couldn’t save the backup." else "Couldn’t save the backup.")
            } finally { fileBusy = false }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !captureBusy) scope.launch {
            fileBusy = true
            try {
                val restored = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: error("Couldn’t open backup file.")
                    val bytes = input.use { stream ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= localBackupLimitBytes) { "The backup exceeds the 16 MB restore limit." }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    DeviceWorkspace.read(bytes.toString(Charsets.UTF_8))
                }
                if (workspace == null && !preferences.contains("workspace")) {
                    update(restored)
                    navigate(Screen.HOME)
                    message("Local Workspace restored on this device.")
                } else pendingRestore = restored
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                message(if (error is IllegalArgumentException) error.message ?: "Couldn’t read this workspace backup." else "Couldn’t read this workspace backup.")
            } finally { fileBusy = false }
        }
    }
    pendingRestore?.let { restored ->
        SchedulerAlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Replace Local Workspace?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Backup: ${restored.name}")
                    workspace?.let { Text("On this device: ${it.name}") }
                    Text("${restored.participants.size} participants · ${restored.drafts.size} drafts · ${restored.history.size} saved schedules")
                    Text("Restoring replaces the congregation settings, participants, drafts, schedule history, and downloaded workbooks in Local Workspace.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    update(restored)
                    pendingRestore = null
                    navigate(Screen.HOME)
                    message("Local Workspace restored on this device.")
                }) { Text("Replace and restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }
    pendingCreate?.let { replacement ->
        SchedulerAlertDialog(
            onDismissRequest = { pendingCreate = null },
            title = { Text("Start a new workspace?") },
            text = { Text("The workspace saved on this device couldn’t be opened. Creating a new one replaces that copy. Choose Restore backup on the setup screen to recover from a backup.") },
            confirmButton = {
                TextButton(onClick = {
                    update(replacement)
                    pendingCreate = null
                    navigate(Screen.HOME)
                }) { Text("Create new workspace") }
            },
            dismissButton = { TextButton(onClick = { pendingCreate = null }) { Text("Cancel") } }
        )
    }
    val data = workspace
    if (workspacePickerOpen && data != null) WorkspacePickerDialog(
        localActive = true,
        localName = data.name,
        onDismiss = { workspacePickerOpen = false },
        canSwitch = !fileBusy && !captureBusy && localExportType == null,
        onSwitch = { workspacePickerOpen = false; onOpenShared() }
    )
    if (moreOpen && data != null) WorkspaceMoreSheet(
        available = available,
        onDismiss = { moreOpen = false },
        onSelect = { screen -> moreOpen = false; navigate(screen, rememberSource = true) }
    )
    val backDestination = sharedBackDestination(page, backPages, available)
    BackHandler(enabled = backDestination != null && data != null && !moreOpen && !workspacePickerOpen) {
        val previous = backDestination ?: return@BackHandler
        previewWeek = null
        pageName = previous.name
        val index = backPages.lastIndexOf(previous.name)
        backPages = if (index < 0) arrayListOf() else ArrayList(backPages.take(index))
    }
    Scaffold(
        containerColor = AppSurface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (data != null) PreviewBottomNavigation(
                current = page, available = available, onNavigate = { navigate(it) },
                moreOpen = moreOpen,
                onOpenMore = { moreOpen = true }
            )
        }
    ) { insets ->
        val modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
        if (data == null) {
            LocalCongregationSetup(
                modifier = modifier,
                restoring = fileBusy,
                needsRecovery = preferences.contains("workspace"),
                onRestore = { restore.launch(arrayOf("application/json", "application/octet-stream")) },
                onOpenShared = onOpenShared,
                onCreate = { name, day, start ->
                    val nextWeek = nextLocalMeetingWeek(LocalDate.now(), day)
                    val created = DeviceWorkspace(name, day, selectedWeek = nextWeek.toString(), meetingStart = start)
                    if (preferences.contains("workspace")) pendingCreate = created
                    else {
                        update(created)
                        navigate(Screen.HOME)
                    }
                }
            )
            return@Scaffold
        }
        val selected = data.selectedWeek.takeIf { it.isNotBlank() } ?: localWeek(LocalDate.now()).toString()
        val draft = (data.drafts.firstOrNull { it.weekStart == selected } ?: blankLocalSchedule(LocalDate.parse(selected)))
            .withLocalMeetingDefaults(data.meetingDay, data.meetingStart)
        fun edit(schedule: SavedSchedule) {
            localSaveFeedback = null
            val latest = workspace ?: return
            update(latest.copy(selectedWeek = schedule.weekStart, drafts = latest.drafts.withLocalSchedule(schedule)))
        }
        val previewSnapshot = data.history.firstOrNull { it.weekStart == previewWeek }
        fun viewSaved(schedule: SavedSchedule) {
            navigate(Screen.PREVIEW, rememberSource = true)
            previewWeek = schedule.weekStart
        }
        val needsProgram = when (page) {
            Screen.ASSIGNMENTS -> draft.assignments.isEmpty()
            Screen.PREVIEW -> (previewSnapshot ?: draft).assignments.isEmpty()
            else -> false
        }
        if (needsProgram) {
            PageColumn(modifier) {
                PageHeading(page.title)
                M3Card {
                    Text("No meeting parts loaded", style = MaterialTheme.typography.titleMedium)
                    Text("Capture or apply the weekly program in Workbook to continue.", color = Muted)
                    Button(onClick = {
                        previewSnapshot?.let { item -> update(data.copy(selectedWeek = item.weekStart)) }
                        navigate(Screen.DETAILS, rememberSource = true)
                    }) { Text("Open Workbook") }
                }
            }
            return@Scaffold
        }
        screenState.SaveableStateProvider(page.name) {
            when (page) {
                Screen.HOME -> LocalWorkspaceHome(
                    modifier = modifier,
                    workspace = data,
                    onOpenWeek = { week ->
                        update(data.copy(selectedWeek = week))
                        navigate(Screen.DETAILS, rememberSource = true)
                    },
                    onPreview = ::viewSaved,
                    onDeleteDraft = { draft ->
                        workspace?.takeIf { draft in it.drafts }?.let { latest ->
                            update(latest.copy(drafts = latest.drafts.filterNot { it == draft }))
                            message("Draft deleted.")
                        }
                    }
                )
                Screen.HISTORY -> HistoryScreen(
                    modifier = modifier,
                    schedules = data.history.map { it.workspaceEntry() },
                    loading = false, error = null, hasMore = false, loadingMore = false,
                    onLoadMore = {},
                    isAdmin = true, canEdit = true,
                    onView = { historyPreview = it },
                    onEdit = { item ->
                        if (data.drafts.none { it.weekStart == item.weekStart }) edit(item)
                        else update(data.copy(selectedWeek = item.weekStart))
                        navigate(Screen.DETAILS, rememberSource = true)
                    },
                    onDelete = { item ->
                        workspace?.let { latest ->
                            update(latest.copy(history = latest.history.filterNot { it.weekStart == item.weekStart }))
                        }
                    },
                    onRefresh = null,
                    local = true
                )
                Screen.DETAILS -> DeviceWorkbook(
                    modifier, draft, data.downloads,
                    captureBusy = captureBusy,
                    captureLog = if (captureWeek == selected) captureLog else emptyList(),
                    captureResult = if (captureWeek == selected) captureResult else null,
                    capturingSelectedWeek = captureBusy && captureWeek == selected,
                    onSelectWeek = { week ->
                        if (week.toString() != selected) {
                            captureRefreshRequested = false
                            update(data.copy(selectedWeek = week.toString()))
                        }
                    },
                    onEdit = ::edit,
                    onCapture = {
                        if (!captureBusy && !fileBusy) {
                            captureRefreshRequested = true
                            captureRequest++
                        }
                    },
                    onNext = { navigate(Screen.ASSIGNMENTS, rememberSource = true) }
                )
                Screen.ASSIGNMENTS -> AssignmentsScreen(
                    modifier = modifier, parts = draft.assignments, participants = data.participants,
                    rotation = emptyMap(), rotationBusy = false, rotationError = null,
                    chairman = draft.chairman, openingPrayer = draft.openingPrayer,
                    adviser = draft.adviser, audienceGroup = draft.audienceGroup, isAdmin = true,
                    readOnly = false, canContinueExport = true, cloudSaveBusy = false,
                    cloudSaveFeedback = localSaveFeedback?.let { it to true },
                    onRole = { role, value ->
                        val updated = draft.withoutLocalParticipant(value)
                        edit(when (role) {
                            "chairman" -> updated.copy(chairman = value)
                            "opening_prayer" -> updated.copy(openingPrayer = value)
                            "adviser" -> updated.copy(adviser = value)
                            else -> draft.copy(audienceGroup = value)
                        })
                    },
                    onAssign = { index, slot, name ->
                        val updated = draft.withoutLocalParticipant(name)
                        val parts = updated.assignments.toMutableList()
                        assignParticipantToOneSlot(parts, index, slot, name)
                        edit(updated.copy(assignments = parts))
                    },
                    onSaveCloud = {
                        val saved = draft.copy(saved = Instant.now().toString())
                        update(data.copy(history = data.history.withLocalSchedule(saved)))
                        localSaveFeedback = "Schedule saved to Local Workspace on this device."
                    },
                    onContinueExport = { navigate(Screen.PREVIEW, rememberSource = true) },
                    saveToDevice = true,
                    meetingLabel = draft.localMeetingLabel()
                ) {
                    MeetingDetailsFields(
                        bible = draft.reading,
                        onBible = { edit(draft.copy(reading = it)) },
                        openingSong = draft.openingSong,
                        onOpeningSong = { edit(draft.copy(openingSong = it)) },
                        closingSong = draft.closingSong,
                        onClosingSong = { edit(draft.copy(closingSong = it)) },
                        readOnly = false
                    )
                }
                Screen.PREVIEW -> {
                    val item = previewSnapshot ?: draft
                    fun shareFile(type: String, title: String, createIntent: suspend () -> Intent) {
                        if (localExportType != null) return
                        localExportType = type
                        scope.launch {
                            try {
                                context.startActivity(Intent.createChooser(createIntent(), title))
                            } catch (error: Exception) {
                                if (error is kotlinx.coroutines.CancellationException) throw error
                                message(error.message ?: "Couldn’t share this export. Try again.")
                            } finally {
                                localExportType = null
                            }
                        }
                    }
                    PreviewScreen(
                        modifier, item.weekStart, item.reading, item.openingSong, item.closingSong,
                        item.assignments, item.chairman, item.openingPrayer, item.adviser, item.audienceGroup,
                        previewWebView, true, localExportType,
                        onExportText = {
                            shareFile("text", "Share schedule text") {
                                val text = buildOfficialScheduleText(
                                    item.weekStart, item.reading, item.openingSong, item.closingSong,
                                    item.assignments, item.chairman, item.openingPrayer, item.adviser,
                                    item.audienceGroup, useLocalClock = true
                                )
                                scheduleTextShareIntent(context, text, item.weekStart, item.week)
                            }
                        },
                        onPng = {
                            if (localExportType == null) {
                                localExportType = "png"
                                renderSchedulePng(context, buildOfficialScheduleHtml(
                                    context, item.weekStart, item.reading, item.openingSong, item.closingSong,
                                    item.assignments, item.chairman, item.openingPrayer, item.adviser, item.audienceGroup,
                                    exportMode = true, useLocalClock = true
                                ), onSuccess = { intent ->
                                    localExportType = null
                                    context.startActivity(Intent.createChooser(intent, "Share schedule image"))
                                }, onFailure = { error ->
                                    localExportType = null
                                    message(error)
                                })
                            }
                        },
                        onAssignmentSlipImages = {
                            val date = item.withLocalMeetingDefaults(data.meetingDay, data.meetingStart).meetingDate ?: return@PreviewScreen
                            val slips = buildAssignmentSlips(date, item.assignments, item.chairman, item.openingPrayer, item.adviser)
                            if (slips.isEmpty()) message("Assign a participant before exporting assignment slips.")
                            else shareFile("slips_image", "Share assignment slip images") {
                                assignmentSlipsShareIntent(context, slips, item.weekStart, item.week)
                            }
                        },
                        useLocalClock = true,
                        meetingLabel = item.localMeetingLabel()
                    )
                }
                Screen.PARTICIPANTS -> {
                    fun savePeople(people: List<Participant>) { update(data.copy(participants = people)) }
                    fun setActive(person: Participant, enabled: Boolean) {
                        savePeople(data.participants.map { if (it.id == person.id) it.copy(enabled = enabled) else it })
                    }
                    ParticipantsScreen(
                        modifier = modifier, participants = data.participants,
                        onAdd = { name ->
                            check(data.participants.none { it.name.equals(name, ignoreCase = true) }) {
                                "A participant already uses that name."
                            }
                            savePeople(data.participants + Participant(
                                name = name, appointment = "publisher", service = "none", gender = "brother",
                                id = (data.participants.maxOfOrNull { it.id } ?: 0) + 1
                            ))
                        },
                        onEdit = { old, updated ->
                            if (data.participants.any { it.id != old.id && it.name.equals(updated.name, true) }) {
                                error("A participant already uses that name.")
                            } else {
                                update(data.copy(
                                    participants = data.participants.map { if (it.id == old.id) updated.copy(id = old.id) else it },
                                    drafts = data.drafts.map { it.renameLocalParticipant(old.name, updated.name) }
                                ))
                            }
                        },
                        isAdmin = true, canEdit = true, loading = false, loadError = null,
                        onRefresh = {}, onSetActive = ::setActive,
                        onDelete = { person ->
                            update(data.copy(
                                participants = data.participants.filterNot { it.id == person.id },
                                drafts = data.drafts.map { it.withoutLocalParticipant(person.name) }
                            ))
                        },
                        showRefresh = false,
                        onImportParticipants = { participantImportMessage = null; participantImportOpen = true },
                        participantImportBusy = fileBusy
                    )
                }
                Screen.ACCOUNTS -> WorkspaceSettingsScreen(
                    modifier = modifier,
                    workspaceLabel = "${data.name} · Local",
                    appLock = appLock,
                    localWorkspace = true
                ) { category ->
                    when (category) {
                        SettingsCategory.Workspace -> {
                            DeviceWorkspaceFields(data, "Save workspace settings") { name, day, start ->
                                val savedWeeks = data.history.mapTo(mutableSetOf()) { it.weekStart }
                                val today = LocalDate.now()
                                val drafts = data.drafts.map { item ->
                                    val oldDate = item.withLocalMeetingDefaults(data.meetingDay, data.meetingStart).meetingDate
                                    if (item.weekStart !in savedWeeks && oldDate != null && !oldDate.isBefore(today)) {
                                        item.retimeLocalProgram(start).copy(meetingDate = null).withLocalMeetingDefaults(day, start)
                                    } else item.withLocalMeetingDefaults(data.meetingDay, data.meetingStart)
                                }
                                update(data.copy(name = name, meetingDay = day, meetingStart = start, drafts = drafts))
                                message("Workspace settings saved.")
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsDetailRow("Switch workspace", "Local Workspace", AppIcons.SwitchWorkspace) {
                                workspacePickerOpen = true
                            }
                        }
                        SettingsCategory.Backup -> AdaptivePair(
                            { field -> OutlinedButton(
                                onClick = { backup.launch("jw-meeting-workspace.json") },
                                enabled = !fileBusy,
                                modifier = field
                            ) { Text("Back up") } },
                            { field -> OutlinedButton(
                                onClick = { restore.launch(arrayOf("application/json", "application/octet-stream")) },
                                enabled = !fileBusy && !captureBusy,
                                modifier = field
                            ) { Text("Restore") } }
                        )
                        SettingsCategory.Appearance -> AppearancePreferences(
                            themeMode, onThemeModeChange, paletteStyle, onPaletteStyleChange, fontScale, onFontScaleChange
                        )
                        SettingsCategory.Security -> BiometricLockPreference(appLock)
                        else -> Unit
                    }
                }
            }
        }
    }
    historyPreview?.let { saved ->
        val html = remember(saved) {
            buildOfficialScheduleHtml(
                context, saved.weekStart, saved.reading, saved.openingSong, saved.closingSong,
                saved.assignments, saved.chairman, saved.openingPrayer, saved.adviser,
                saved.audienceGroup, exportMode = true, useLocalClock = true
            )
        }
        SavedSchedulePreviewDialog(saved.localMeetingLabel(), html, onDismiss = { historyPreview = null })
    }
}

private fun SavedSchedule.withoutLocalParticipant(name: String): SavedSchedule = renameLocalParticipant(name, "")

private fun SavedSchedule.renameLocalParticipant(from: String, to: String): SavedSchedule {
    if (from.isBlank()) return this
    fun replace(value: String) = if (value.trim().equals(from.trim(), true)) to else value
    return copy(
        chairman = replace(chairman), openingPrayer = replace(openingPrayer), adviser = replace(adviser),
        assignments = assignments.map {
            it.copy(person = replace(it.person), assistant = replace(it.assistant),
                secondaryAssignee = replace(it.secondaryAssignee), secondaryAssistant = replace(it.secondaryAssistant))
        }
    )
}

@Composable
private fun WorkspacePickerDialog(
    localActive: Boolean,
    localName: String?,
    onDismiss: () -> Unit,
    canSwitch: Boolean,
    onSwitch: () -> Unit
) {
    SchedulerAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Workspace") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WorkspacePickerRow("Local Workspace", localName ?: "Use this device without signing in", localActive)
                WorkspacePickerRow("Shared Workspace", "Sign in to use shared congregation schedules", !localActive)
                if (!canSwitch) Text("Wait for the current operation to finish.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = onSwitch, enabled = canSwitch) {
                Text(when {
                    localActive -> "Switch to Shared"
                    localName != null -> "Switch to Local"
                    else -> "Set up Local Workspace"
                })
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun WorkspacePickerRow(title: String, description: String, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (active) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (active) AppIcons.CheckCircle else AppIcons.ScheduleTools,
                contentDescription = null, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (active) "$title · Active" else title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun LocalCongregationSetup(
    modifier: Modifier,
    restoring: Boolean,
    needsRecovery: Boolean,
    onRestore: () -> Unit,
    onOpenShared: () -> Unit,
    onCreate: (String, java.time.DayOfWeek, java.time.LocalTime) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var selectedDayName by rememberSaveable { mutableStateOf<String?>(null) }
    var meetingTime by rememberSaveable { mutableStateOf(defaultLocalMeetingStart.toString()) }
    val selectedDay = selectedDayName?.let { java.time.DayOfWeek.valueOf(it) }
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH) }
    BackHandler { if (!restoring) onOpenShared() }

    PageColumn(modifier.imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onOpenShared, enabled = !restoring) {
                Icon(AppIcons.ArrowBack, contentDescription = "Back to Shared Workspace")
            }
            Column(Modifier.weight(1f)) {
                Text("Local setup", style = MaterialTheme.typography.titleMedium)
            }
        }
        PageHeading("Set up your congregation", "Manage participants and prepare meeting schedules on this device. No account is needed.")
        if (needsRecovery) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ) {
                Text("Your saved workspace couldn’t be opened. Restore a backup or create a new workspace.",
                    modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        M3Card {
            Text("Congregation details", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 80) name = it },
                label = { Text("Congregation name") },
                singleLine = true,
                enabled = !restoring,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            LocalMeetingDayPicker(selectedDay, enabled = !restoring) { selectedDayName = it.name }
            LocalMeetingTimePicker(meetingTime, enabled = !restoring) { meetingTime = it }
            if (selectedDay != null) {
                val nextDate = nextLocalMeetingWeek(LocalDate.now(), selectedDay)
                    .plusDays((selectedDay.value - 1).toLong())
                Text("Next meeting · ${nextDate.format(dateFormat)} · ${formatLocalMeetingTime(meetingTime)}", color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                enabled = name.isNotBlank() && selectedDay != null && !restoring,
                onClick = { selectedDay?.let { onCreate(name.trim(), it, java.time.LocalTime.parse(meetingTime)) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Create Local Workspace") }
        }
        M3Card {
            Text("Restore from backup", style = MaterialTheme.typography.titleMedium)
            Text("Use a Local Workspace backup to bring your congregation data to this device.",
                color = Muted, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onRestore, enabled = !restoring, modifier = Modifier.fillMaxWidth()) {
                if (restoring) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (restoring) "Restoring backup…" else "Choose backup file")
            }
        }
    }
}

@Composable
private fun LocalMeetingDayPicker(
    selectedDay: java.time.DayOfWeek?,
    enabled: Boolean = true,
    onSelect: (java.time.DayOfWeek) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    fun displayName(day: java.time.DayOfWeek) =
        day.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)

    Text("Midweek meeting day", style = MaterialTheme.typography.labelLarge)
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled
        ) {
            Icon(AppIcons.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(selectedDay?.let(::displayName) ?: "Choose a day", modifier = Modifier.weight(1f))
            Icon(AppIcons.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
            java.time.DayOfWeek.values().forEach { option ->
                DropdownMenuItem(
                    text = { Text(displayName(option)) },
                    onClick = { open = false; onSelect(option) }
                )
            }
        }
    }
}

@Composable
private fun DeviceWorkspaceFields(data: DeviceWorkspace, action: String, onSave: (String, java.time.DayOfWeek, java.time.LocalTime) -> Unit) {
    var name by rememberSaveable(data.name) { mutableStateOf(data.name) }
    var day by rememberSaveable(data.meetingDay.name) { mutableStateOf(data.meetingDay.name) }
    var meetingTime by rememberSaveable(data.meetingStart.toString()) { mutableStateOf(data.meetingStart.toString()) }
    SchedulerSection {
        OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text("Congregation name") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        LocalMeetingDayPicker(java.time.DayOfWeek.valueOf(day)) { day = it.name }
        LocalMeetingTimePicker(meetingTime) { meetingTime = it }
        Button(
            enabled = name.trim().isNotEmpty() && (name.trim() != data.name || day != data.meetingDay.name || meetingTime != data.meetingStart.toString()),
            onClick = { onSave(name.trim(), java.time.DayOfWeek.valueOf(day), java.time.LocalTime.parse(meetingTime)) },
            modifier = Modifier.align(Alignment.End)
        ) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocalMeetingTimePicker(value: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Text("Meeting start time", style = MaterialTheme.typography.labelLarge)
    OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(formatLocalMeetingTime(value), modifier = Modifier.weight(1f))
        Icon(AppIcons.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
    }
    if (open) {
        val selected = java.time.LocalTime.parse(value)
        val picker = rememberTimePickerState(selected.hour, selected.minute, is24Hour = false)
        SchedulerAlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Meeting start time") },
            text = { TimeInput(picker) },
            confirmButton = { TextButton(onClick = {
                onSelect(java.time.LocalTime.of(picker.hour, picker.minute).toString())
                open = false
            }) { Text("Set time") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    }
}

private val localMeetingClock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun localMeetingTimeFromMinutes(value: Int): String {
    val minuteOfDay = Math.floorMod(value, 24 * 60)
    return java.time.LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(localMeetingClock)
}

private fun formatLocalMeetingTime(value: String): String = runCatching {
    java.time.LocalTime.parse(value.trim()).format(localMeetingClock)
}.getOrDefault(value)

private fun Assignment.workbookIdentity(): String =
    section.lowercase(Locale.ROOT) + ":" + title.replaceFirst(Regex("""^\s*\d+[.)]\s*"""), "")
        .trim().replace(Regex("""\s+"""), " ").lowercase(Locale.ROOT)

private fun Assignment.withoutScheduleNames() =
    copy(person = "", assistant = "", secondaryAssignee = "", secondaryAssistant = "")

internal data class WorkbookReapply(
    val draft: SavedSchedule,
    val retained: Int,
    val dropped: Int,
    val changedParts: List<String>
)

internal fun SavedSchedule.applyLocalWorkbookTo(previous: SavedSchedule, retime: Boolean = true): WorkbookReapply {
    val sameWeek = weekStart == previous.weekStart
    val original = if (sameWeek) previous else copy(
        assignments = emptyList(), chairman = "", openingPrayer = "", adviser = "", audienceGroup = ""
    )
    val captured = if (retime) retimeLocalProgram(original.meetingStart ?: defaultLocalMeetingStart) else this
    val oldParts = original.assignments.groupBy(Assignment::workbookIdentity)
    val newParts = captured.assignments.groupBy(Assignment::workbookIdentity)
    fun Assignment.assignedCount() = listOf(person, assistant, secondaryAssignee, secondaryAssistant)
        .count { it.isNotBlank() }

    val changed = mutableListOf<String>()
    val parts = captured.assignments.map { raw ->
        val key = raw.workbookIdentity()
        val old = oldParts[key]?.singleOrNull()
        val part = raw.withoutScheduleNames()
        if (old == null || old.withoutScheduleNames() != part) changed += part.title
        if (old == null || newParts[key]?.size != 1) part
        else part.copy(
            person = old.person,
            assistant = old.assistant.takeIf { part.hasAssistant }.orEmpty(),
            secondaryAssignee = old.secondaryAssignee.takeIf { part.hasSecondary }.orEmpty(),
            secondaryAssistant = old.secondaryAssistant.takeIf { part.hasSecondaryAssistant }.orEmpty()
        )
    }
    for (old in original.assignments) {
        if (old.workbookIdentity() !in newParts) changed += "Removed: " + old.title
    }
    val retained = parts.sumOf { it.assignedCount() }
    return WorkbookReapply(
        captured.copy(
            assignments = parts,
            meetingDate = original.meetingDate,
            saved = original.saved,
            chairman = original.chairman,
            openingPrayer = original.openingPrayer,
            adviser = original.adviser,
            audienceGroup = original.audienceGroup
        ),
        retained = retained,
        dropped = original.assignments.sumOf { it.assignedCount() } - retained,
        changedParts = changed.distinct()
    )
}

private fun SavedSchedule.matchesWorkbook(template: SavedSchedule): Boolean {
    val captured = template.retimeLocalProgram(meetingStart ?: defaultLocalMeetingStart)
    return reading == captured.reading && openingSong == captured.openingSong &&
        closingSong == captured.closingSong &&
        assignments.map(Assignment::withoutScheduleNames) == captured.assignments.map(Assignment::withoutScheduleNames)
}

private fun SavedSchedule.hasLocalWorkbookContent() =
    assignments.isNotEmpty() || reading.isNotBlank() || openingSong.isNotBlank() || closingSong.isNotBlank()

@Composable
private fun LocalWorkspaceHome(
    modifier: Modifier,
    workspace: DeviceWorkspace,
    onOpenWeek: (String) -> Unit,
    onPreview: (SavedSchedule) -> Unit,
    onDeleteDraft: (SavedSchedule) -> Unit
) {
    val today = LocalDate.now()
    val nextWeek = nextLocalMeetingWeek(today, workspace.meetingDay)
    val nextWeekKey = nextWeek.toString()
    val offset = (workspace.meetingDay.value - 1).toLong()
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH) }
    val savedByWeek = workspace.history.associateBy { it.weekStart }
    fun isUnsaved(draft: SavedSchedule): Boolean = draft.hasLocalWorkbookContent() &&
        savedByWeek[draft.weekStart]?.copy(saved = draft.saved) != draft
    val activeDraft = workspace.drafts.firstOrNull { it.weekStart == workspace.selectedWeek && isUnsaved(it) }
        ?: workspace.drafts.firstOrNull { it.weekStart == nextWeekKey && isUnsaved(it) }

    HomeScreen(
        modifier = modifier,
        accountName = "",
        canCreateSchedule = true,
        schedules = workspace.history.map { it.workspaceEntry() },
        loading = false,
        error = null,
        onRefresh = null,
        onOpenSchedule = onPreview,
        onCreateSchedule = { onOpenWeek(nextLocalMeetingWeek(LocalDate.now(), workspace.meetingDay).toString()) },
        congregationName = workspace.name,
        dayOffset = offset,
        localMeetingStart = workspace.meetingStart,
        emptyMessage = "Save a schedule to this device to see it here."
    ) {
        if (activeDraft != null) ContinueDraftCard(
            (activeDraft.meetingDate ?: LocalDate.parse(activeDraft.weekStart).plusDays(offset)).format(dateFormat),
            onContinue = { onOpenWeek(activeDraft.weekStart) },
            onDelete = { onDeleteDraft(activeDraft) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceWorkbook(
    modifier: Modifier,
    draft: SavedSchedule,
    downloads: List<SavedSchedule>,
    captureBusy: Boolean,
    captureLog: List<String>,
    captureResult: Pair<String, Boolean>?,
    capturingSelectedWeek: Boolean,
    onSelectWeek: (LocalDate) -> Unit,
    onEdit: (SavedSchedule) -> Unit,
    onCapture: () -> Unit,
    onNext: () -> Unit
) {
    val date = LocalDate.parse(draft.weekStart)
    val template = downloads.firstOrNull { it.weekStart == draft.weekStart }
    val applied = template?.let { draft.matchesWorkbook(it) } == true
    var pickDate by remember { mutableStateOf(false) }
    var useDownload by remember(draft.weekStart) { mutableStateOf(false) }
    val currentWeek = localWeek(LocalDate.now())
    val weekLabel = remember(date) {
        date.format(DateTimeFormatter.ofPattern("MMM d")) + " – " +
            date.plusDays(6).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
    WorkflowPage(modifier, actions = {
        if (draft.assignments.isEmpty()) Text("Load the weekly program to continue.", color = Muted, style = MaterialTheme.typography.bodySmall)
        WorkbookContinueButton(onNext = onNext, canContinue = draft.assignments.isNotEmpty())
    }) {
        WorkflowHeading("Workbook", 1)
        MeetingScheduleContext(draft.localMeetingLabel())
        WorkbookWeekCard(
            weekLabel = weekLabel,
            readOnly = false,
            onThisWeek = if (date == currentWeek) null else ({ onSelectWeek(currentWeek) }),
            onPickDate = { pickDate = true }
        )
        val status = when {
            capturingSelectedWeek -> captureLog.lastOrNull() ?: "Starting workbook capture…"
            captureResult?.second == false -> if (template != null) {
                "Refresh failed. The previous workbook is still available offline."
            } else captureResult.first
            applied -> "Workbook applied to this draft and available offline."
            template != null -> "A captured workbook is available offline. Apply it to this draft when ready."
            captureBusy -> "Capture is running for another week."
            draft.assignments.isNotEmpty() -> "This draft already has meeting parts. Capture again to check for changes."
            else -> "Capture this week’s meeting parts while online."
        }
        WorkbookProgramCard(
            workbookStatus = status,
            workbookBusy = capturingSelectedWeek,
            workbookCaptureLog = captureLog,
            fetchError = captureResult?.second == false,
            canImport = !captureBusy || capturingSelectedWeek,
            onImport = onCapture,
            primaryActionLabel = if (template == null) "Capture workbook" else null
        ) {
            if (template != null && !applied) TextButton(onClick = {
                val review = template.applyLocalWorkbookTo(draft)
                if (review.dropped > 0) useDownload = true else onEdit(review.draft)
            }) { Text("Apply captured workbook") }
        }
    }
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        SchedulerDatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                Button(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let {
                        onSelectWeek(localWeek(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                    }
                    pickDate = false
                }) { Text("Select week") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } }
        ) {
            DatePicker(state, colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
        }
    }
    if (useDownload && template != null) {
        val reapply = remember(template, draft) { template.applyLocalWorkbookTo(draft) }
        SchedulerAlertDialog(
            onDismissRequest = { useDownload = false },
            title = { Text("Review workbook changes") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The captured program will update the reading, songs, and meeting parts.")
                    Text("${reapply.retained} assigned slots kept · ${reapply.dropped} cleared")
                    if (reapply.dropped > 0) {
                        Text("Review the assignments for changed parts after applying.", color = MaterialTheme.colorScheme.error)
                    }
                    if (reapply.changedParts.isNotEmpty()) {
                        Text("Changed parts", style = MaterialTheme.typography.titleSmall)
                        reapply.changedParts.take(8).forEach { title -> Text(title, style = MaterialTheme.typography.bodySmall) }
                        if (reapply.changedParts.size > 8) Text("And ${reapply.changedParts.size - 8} more.")
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                onEdit(reapply.draft)
                useDownload = false
            }) { Text("Apply workbook") } },
            dismissButton = { TextButton(onClick = { useDownload = false }) { Text("Cancel") } }
        )
    }
}

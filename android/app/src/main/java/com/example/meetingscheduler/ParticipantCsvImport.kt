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

internal val participantCsvColumns = listOf("Name", "Gender", "Appointment", "Service Status", "Baptism Status", "Status")
private const val participantCsvLimit = 2 * 1024 * 1024
private const val participantCsvRowLimit = 3000

private data class ParticipantCsvRow(val line: Int, val fields: List<String>)
internal data class ParticipantImportPreview(val entries: List<Participant>, val issues: List<String>, val duplicates: List<String>)

internal fun participantImportNameKey(name: String): String =
    name.trim().replace(Regex("""\s+"""), " ").lowercase(Locale.ROOT)

internal fun readParticipantCsv(input: java.io.InputStream): String {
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

internal fun parseParticipantImport(text: String, existing: List<Participant>): ParticipantImportPreview {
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

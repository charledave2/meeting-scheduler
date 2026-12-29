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
            val partTitle = when (number) {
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

internal suspend fun assignmentSlipsShareIntent(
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

internal suspend fun scheduleTextShareIntent(context: Context, text: String, weekStart: String, weekLabel: String): Intent {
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
    val grouped = parts.groupBy { it.section.ifBlank { "treasures" } }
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
                rows.forEachIndexed { index, part ->
                    val number = part.id.takeIf { it > 0 } ?: index + 1
                    val title = part.title.replaceFirst(Regex("^\\s*\\d+\\.\\s*"), "").trim()
                    val heading = buildString {
                        append((if (useLocalClock) formatLocalMeetingTime(part.time) else part.time).ifBlank { "—" }).append("  •  ").append(number).append(". ").append(title)
                        if (part.duration.isNotBlank()) append(" (").append(part.duration).append(")")
                    }
                    appendLine(heading)
                    if (part.detail.isNotBlank()) appendLine("       ${part.detail}")
                    when {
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

internal const val SCHEDULE_EXPORT_WIDTH_PX = 2480
internal const val SCHEDULE_EXPORT_HEIGHT_PX = 3508
internal const val SCHEDULE_EXPORT_DPI = 300
internal const val SCHEDULE_EXPORT_CSS_WIDTH = 397
internal const val SCHEDULE_EXPORT_CSS_HEIGHT = 562

internal fun buildOfficialScheduleHtml(context: Context, weekStart:String,bible:String,openingSong:String,closingSong:String,parts:List<Assignment>,chairman:String,openingPrayer:String,adviser:String,audienceGroup:String,exportMode:Boolean=false,useLocalClock:Boolean=false,closingPrayer:String=""):String {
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
    val grouped=parts.groupBy{it.section.ifBlank{"treasures"}}
    val sectionOrder=listOf("treasures","ministry","living")
    val html=buildString {
        val viewport = if (exportMode) "width=$SCHEDULE_EXPORT_CSS_WIDTH,initial-scale=1,maximum-scale=1,user-scalable=no" else "width=device-width,initial-scale=1"
        append("<!doctype html><html><head><meta name=\"viewport\" content=\"").append(viewport).append("\"><style>")
        append(scheduleFontCss(context))
        append("*{box-sizing:border-box}html,body{margin:0;background:#fff;color:#171717;font-family:'Google Sans',sans-serif}body{padding:18px 20px 14px;font-size:6.4px;line-height:1.25")
        if (exportMode) append(";width:${SCHEDULE_EXPORT_CSS_WIDTH}px;min-height:${SCHEDULE_EXPORT_CSS_HEIGHT}px;overflow:visible;zoom:1")
        append("}.title{font-size:9.5px;font-weight:700;padding-bottom:5px;border-bottom:1px solid #252525}.sub{margin:7px 0 14px;color:#397782;font-size:7.2px}.toprow{display:grid;grid-template-columns:30px minmax(0,1fr) minmax(95px,.9fr);gap:5px;align-items:start;margin:0 0 5px}.time{white-space:nowrap}.bullet{font-size:6px;margin-right:3px}.role strong{margin-right:3px}.advisor{margin:7px 0 16px}.section{display:flex;align-items:center;gap:6px;margin:16px 0 8px;font-size:7.8px;font-weight:600}.badge{width:17px;height:17px;border-radius:4px;overflow:hidden;flex:0 0 17px}.badge img{display:block;width:100%;height:100%}.program{display:grid;grid-template-columns:30px minmax(80px,1.55fr) minmax(62px,1fr) minmax(62px,1fr);gap:5px;align-items:start;margin:0 0 8px}.part{overflow-wrap:anywhere}.part-dot{font-size:6px;line-height:1;margin-right:2px;vertical-align:middle}.part-number{font-size:7px;font-weight:400;line-height:1;margin-right:3px}.hall{font-size:5.6px;color:#555;text-align:left;margin-bottom:2px}.name{font-size:6.4px;font-weight:700;overflow-wrap:anywhere}.assistant{font-size:5.8px;font-weight:400;color:#777;margin-top:2px;overflow-wrap:anywhere}.single{grid-column:3/5}.footer{border-top:1px solid #ddd;margin-top:14px;padding-top:8px}.footnote{text-align:right;color:#999;font-size:5px;margin-top:20px}@media print{body{padding:18px 20px 14px}}")
        append("</style></head><body>")
        append("<div class=\"title\">Iskedyul ng Pulong ng Gitnang Sanlinggo</div><div class=\"sub\">").append(weekText.htmlSafe()).append(" | <b>").append(bible.uppercase().htmlSafe()).append("</b></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(firstMinute-6)).append("</div><div><span class=\"bullet\">●</span>Awit ").append(openingSong.htmlSafe()).append(" at Panalangin</div><div class=\"role\"><strong>Panalangin :</strong> ").append(openingPrayer.ifBlank{"—"}.htmlSafe()).append("</div></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(firstMinute-1)).append("</div><div><span class=\"bullet\">●</span>Pambungad na Mga Komento (1 min.)</div><div class=\"role\"><strong>Chairman :</strong> ").append(chairman.ifBlank{"—"}.htmlSafe()).append("</div></div>")
        append("<div class=\"toprow advisor\"><div></div><div></div><div class=\"role\"><strong>Second Hall Adviser :</strong> ").append(adviser.ifBlank{"—"}.htmlSafe()).append(" / ").append(audienceGroup.ifBlank{"Group —"}.htmlSafe()).append("</div></div>")
        var ministryHeadingsShown=false
        sectionOrder.forEach { key ->
            val rows=grouped[key].orEmpty(); if(rows.isEmpty()) return@forEach
            val meta=sectionMeta(key)
            append("<div class=\"section\" style=\"color:").append(meta.second).append("\"><span class=\"badge\"><img src=\"section-icons/").append(meta.third).append(".svg\" alt=\"\"></span>").append(meta.first).append("</div>")
            rows.forEach { p ->
                val bulletColor=meta.second
                val partNumber = p.id.takeIf { it > 0 } ?: (parts.indexOf(p) + 1)
                append("<div class=\"program\"><div class=\"time\">").append((if (useLocalClock) formatLocalMeetingTime(p.time) else p.time).ifBlank { "—" }.htmlSafe()).append("</div><div class=\"part\"><span class=\"part-dot\" style=\"color:").append(bulletColor).append("\">●</span><span class=\"part-number\">").append(partNumber).append(".</span>").append(p.title.replaceFirst(Regex("^\\s*\\d+\\.\\s*"),"").htmlSafe())
                if(p.duration.isNotBlank()) append(" (").append(p.duration.htmlSafe()).append(")")
                if(p.detail.isNotBlank()) append(" ").append(p.detail.htmlSafe())
                append("</div>")
                when {
                    isBibleStudy(p) -> { append("<div><div class=\"hall\">Conductor</div><div class=\"name\">").append(p.person.ifBlank{"—"}.htmlSafe()).append("</div></div><div><div class=\"hall\">Reader</div><div class=\"name\">").append(p.assistant.ifBlank{"—"}.htmlSafe()).append("</div></div>") }
                    dual(p) -> {
                        val showHallHeadings=p.section!="ministry" || !ministryHeadingsShown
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
        append("<div class=\"footer\"><div class=\"toprow\"><div class=\"time\">").append(clock(lastEnd)).append("</div><div><span class=\"bullet\">●</span>Pangwakas na Komento (3 min.)</div><div></div></div>")
        append("<div class=\"toprow\"><div class=\"time\">").append(clock(closeSongTime)).append("</div><div><span class=\"bullet\">●</span>Awit ").append(closingSong.htmlSafe()).append(" at Panalangin</div><div class=\"role\"><strong>Panalangin :</strong> ").append(closingPrayer.ifBlank{chairman}.ifBlank{"—"}.htmlSafe()).append("</div></div></div>")
        append("</body></html>")
    }
    return html
}

internal fun String.htmlSafe(): String = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

internal fun renderSchedulePng(context: Context, exportHtml: String, onSuccess: (Intent) -> Unit, onFailure: (String) -> Unit) {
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

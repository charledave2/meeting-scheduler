package com.example.meetingscheduler

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

internal data class AssignmentCompletion(
    val filled: Int,
    val total: Int
) {
    val missing: Int get() = (total - filled).coerceAtLeast(0)
    val percentage: Int get() = if (total <= 0) 0 else ((filled * 100f) / total).toInt().coerceIn(0, 100)
}

internal data class SmartFillAction(
    val isRole: Boolean,
    val roleKey: String = "",
    val partIndex: Int = -1,
    val slot: String = "",
    val name: String
)

internal data class RotationFairnessSummary(
    val priority: Int,
    val assignedThisMonth: Int,
    val exempt: Int,
    val totalActive: Int
)

internal data class MyAssignmentSummary(
    val title: String,
    val subtitle: String,
    val badge: String
)

internal fun isDualHallPart(part: Assignment): Boolean {
    if (part.isChairmanTalk()) return false
    val title = assignmentPartTitle(part.title).lowercase(Locale.ROOT)
    val bibleReading = title.contains("pagbabasa ng bibliya")
    val what = title.contains("ano ang sasabihin mo")
    return (part.section == "ministry" && !what) || bibleReading
}

internal fun rotationPriorityRank(stat: ParticipantRotation?): Int = when {
    stat == null -> 3
    stat.exempt -> 7
    stat.neverAssigned -> 0
    stat.recommended -> 1
    stat.eligible && stat.totalThisMonth == 0 -> 2
    stat.totalThisMonth == 0 -> 3
    else -> 4 + stat.totalThisMonth.coerceAtMost(3)
}

internal fun computeAssignmentCompletion(
    parts: List<Assignment>,
    chairman: String,
    openingPrayer: String
): AssignmentCompletion {
    var filled = 0
    var total = 2
    if (chairman.isNotBlank()) filled++
    if (openingPrayer.isNotBlank()) filled++

    parts.forEach { part ->
        total++
        if (part.person.isNotBlank()) filled++
        val title = assignmentPartTitle(part.title).lowercase(Locale.ROOT)
        val bibleStudy = title.contains("pag-aaral ng kongregasyon sa bibliya")
        val what = title.contains("ano ang sasabihin mo")
        val dual = isDualHallPart(part)
        if (!part.isChairmanTalk() && (bibleStudy || (part.hasAssistant && !what))) {
            total++
            if (part.assistant.isNotBlank()) filled++
        }
        if (dual) {
            total++
            if (part.secondaryAssignee.isNotBlank()) filled++
            if (part.hasSecondaryAssistant) {
                total++
                if (part.secondaryAssistant.isNotBlank()) filled++
            }
        }
    }
    return AssignmentCompletion(filled = filled, total = total)
}

internal fun computeSmartFillPlan(
    parts: List<Assignment>,
    participants: List<Participant>,
    rotation: Map<Int, ParticipantRotation>,
    chairman: String,
    openingPrayer: String,
    adviser: String,
    closingPrayer: String
): List<SmartFillAction> {
    val active = participants.filter { it.enabled }
    if (active.isEmpty()) return emptyList()

    val used = mutableSetOf<String>()
    listOf(chairman, openingPrayer, adviser, closingPrayer).forEach { name ->
        name.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { used.add(it) }
    }
    parts.forEach { p ->
        listOf(p.person, p.assistant, p.secondaryAssignee, p.secondaryAssistant).forEach { name ->
            name.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { used.add(it) }
        }
    }

    fun pickBest(candidates: List<Participant>): String? {
        if (candidates.isEmpty()) return null
        val sorted = candidates.sortedWith(
            compareBy<Participant> { if (it.name.trim().lowercase(Locale.ROOT) in used) 1 else 0 }
                .thenBy { rotationPriorityRank(rotation[it.id]) }
                .thenBy { rotation[it.id]?.totalThisMonth ?: 0 }
                .thenBy { it.name.trim().lowercase(Locale.ROOT) }
        )
        val picked = sorted.first()
        used.add(picked.name.trim().lowercase(Locale.ROOT))
        return picked.name
    }

    val brothers = active.filter { it.gender.equals("brother", true) && !it.unbaptized }
    val allBrothers = active.filter { it.gender.equals("brother", true) }
    val appointed = brothers.filter {
        it.appointment.lowercase(Locale.ROOT).replace('_', ' ').let { appt ->
            appt == "elder" || appt == "ministerial" || appt == "ministerial servant" || appt == "ministerialservant"
        }
    }

    val actions = mutableListOf<SmartFillAction>()
    if (chairman.isBlank()) {
        pickBest(appointed)?.let { actions.add(SmartFillAction(isRole = true, roleKey = "chairman", name = it)) }
    }
    if (openingPrayer.isBlank()) {
        pickBest(brothers)?.let { actions.add(SmartFillAction(isRole = true, roleKey = "opening_prayer", name = it)) }
    }

    parts.forEachIndexed { index, part ->
        val title = assignmentPartTitle(part.title).lowercase(Locale.ROOT)
        val bibleReading = title.contains("pagbabasa ng bibliya")
        val bibleStudy = title.contains("pag-aaral ng kongregasyon sa bibliya")
        val what = title.contains("ano ang sasabihin mo")
        val qualified = !what && (part.section == "living" || (part.section == "treasures" && !bibleReading))
        val dual = isDualHallPart(part)

        val mainPool = when {
            part.isChairmanTalk() -> active
            bibleStudy -> appointed
            bibleReading -> allBrothers
            what -> allBrothers
            dual -> active
            qualified -> appointed
            else -> active
        }
        if (part.person.isBlank()) {
            pickBest(mainPool)?.let { actions.add(SmartFillAction(false, partIndex = index, slot = "main", name = it)) }
        }
        if (!part.isChairmanTalk() && (bibleStudy || (part.hasAssistant && !what)) && part.assistant.isBlank()) {
            val asstPool = if (bibleStudy) brothers else active
            pickBest(asstPool)?.let { actions.add(SmartFillAction(false, partIndex = index, slot = "assistant", name = it)) }
        }
        if (dual && part.secondaryAssignee.isBlank()) {
            val secPool = if (bibleReading) allBrothers else active
            pickBest(secPool)?.let { actions.add(SmartFillAction(false, partIndex = index, slot = "secondary", name = it)) }
        }
        if (dual && part.hasSecondaryAssistant && part.secondaryAssistant.isBlank()) {
            pickBest(active)?.let { actions.add(SmartFillAction(false, partIndex = index, slot = "secondaryAssistant", name = it)) }
        }
    }
    return actions
}

internal fun computeRotationFairness(
    participants: List<Participant>,
    rotation: Map<Int, ParticipantRotation>
): RotationFairnessSummary {
    val active = participants.filter { it.enabled }
    var priority = 0
    var assignedThisMonth = 0
    var exempt = 0
    active.forEach { p ->
        val stat = rotation[p.id]
        val isAppointed = p.gender.equals("brother", true) &&
            p.appointment.lowercase(Locale.ROOT).replace('_', ' ').let {
                it == "elder" || it == "ministerial" || it == "ministerial servant" || it == "ministerialservant"
            }
        when {
            isAppointed || stat?.exempt == true -> exempt++
            (stat?.totalThisMonth ?: 0) > 0 -> assignedThisMonth++
            else -> priority++
        }
    }
    return RotationFairnessSummary(priority, assignedThisMonth, exempt, active.size)
}

internal fun countdownLabel(target: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, target)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "In $days days"
    }
}

internal fun memberInitials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "?" }

@Composable
internal fun ReadinessRing(
    percent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    strokeWidth: Dp = 6.dp,
    trackColor: Color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
    indicatorColor: Color = MaterialTheme.colorScheme.primary
) {
    val animated by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100) / 100f),
        animationSpec = tween(durationMillis = 420),
        label = "ReadinessRing"
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(color = trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
            drawArc(color = indicatorColor, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false, style = stroke)
        }
        Text(
            "$percent%",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
internal fun MyUpcomingAssignmentCard(
    summary: MyAssignmentSummary,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Assignment, contentDescription = null, tint = colors.onTertiaryContainer, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Your upcoming assignment", style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
                Text(summary.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(shape = CircleShape, color = colors.secondaryContainer) {
                Text(
                    summary.badge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
internal fun ScheduleStudioStepper(
    current: Screen,
    steps: List<Pair<Screen, String>>,
    onNavigate: (Screen) -> Unit,
    badgeText: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (steps.size > 1) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainerHigh
            ) {
                Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    steps.forEachIndexed { idx, (screen, label) ->
                        val active = screen == current
                        Surface(
                            onClick = { if (!active) onNavigate(screen) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) colors.surface else Color.Transparent,
                            contentColor = if (active) colors.primary else colors.onSurfaceVariant
                        ) {
                            Box(Modifier.padding(vertical = 8.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "${idx + 1}. $label",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(shape = CircleShape, color = colors.secondaryContainer) {
                    Text(
                        badgeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
internal fun SmartFillControlBar(
    completion: AssignmentCompletion,
    missingOnly: Boolean,
    hallFilter: String,
    hasDualParts: Boolean,
    canEdit: Boolean,
    onSmartFill: () -> Unit,
    onToggleMissingOnly: () -> Unit,
    onHallFilterChange: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${completion.filled}/${completion.total} slots filled",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (completion.missing == 0) "All meeting slots complete" else "${completion.missing} slot(s) still open",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    "${completion.percentage}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
            }
            LinearProgressIndicator(
                progress = { completion.percentage / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canEdit) {
                    Button(
                        onClick = onSmartFill,
                        enabled = completion.missing > 0,
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (completion.missing > 0) "Smart Fill (${completion.missing})" else "All Filled",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilterChip(
                    selected = missingOnly,
                    onClick = onToggleMissingOnly,
                    label = { Text(if (missingOnly) "Missing only" else "Filter missing", maxLines = 1) }
                )
            }
            if (hasDualParts) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Hall view", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("both" to "Both", "main" to "Main", "second" to "2nd Hall").forEach { (id, lbl) ->
                            val selected = hallFilter == id
                            Surface(
                                onClick = { onHallFilterChange(id) },
                                shape = CircleShape,
                                color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                                contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                            ) {
                                Text(
                                    lbl,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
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
internal fun RotationFairnessCard(summary: RotationFairnessSummary) {
    val colors = MaterialTheme.colorScheme
    val total = summary.totalActive.coerceAtLeast(1)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Rotation fairness", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("${summary.totalActive} active", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Row(
                Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (summary.priority > 0) Box(Modifier.fillMaxHeight().weight(summary.priority.toFloat() / total).background(colors.primary))
                if (summary.assignedThisMonth > 0) Box(Modifier.fillMaxHeight().weight(summary.assignedThisMonth.toFloat() / total).background(colors.tertiary))
                if (summary.exempt > 0) Box(Modifier.fillMaxHeight().weight(summary.exempt.toFloat() / total).background(colors.outline))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FairnessLegendDot(colors.primary, "${summary.priority} priority / due")
                FairnessLegendDot(colors.tertiary, "${summary.assignedThisMonth} assigned this mo")
                FairnessLegendDot(colors.outline, "${summary.exempt} appointed / exempt")
            }
        }
    }
}

@Composable
private fun FairnessLegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PreviewFormatTabs(
    selected: String,
    slipCount: Int,
    onSelect: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            "sheet" to "Full Sheet",
            "slips" to "Slips ($slipCount)",
            "text" to "Chat Text"
        ).forEach { (id, label) ->
            val active = selected == id
            Surface(
                onClick = { onSelect(id) },
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = if (active) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant
            ) {
                Box(Modifier.padding(vertical = 9.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun InlineSlipsPreview(
    slips: List<AssignmentSlip>,
    selectedIndices: Set<Int> = slips.indices.toSet(),
    onToggleSlip: ((Int) -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null,
    onClearAll: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    if (slips.isEmpty()) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Text(
                "Assign participants first to preview assignment slips.",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
        return
    }
    val selectable = onToggleSlip != null
    val allSelected = selectedIndices.size == slips.size
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectable) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colors.surfaceContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${selectedIndices.size} of ${slips.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!allSelected && onSelectAll != null) {
                            TextButton(onClick = onSelectAll, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Select all", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (selectedIndices.isNotEmpty() && onClearAll != null) {
                            TextButton(onClick = onClearAll, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Clear", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        slips.forEachIndexed { index, slip ->
            val selected = !selectable || index in selectedIndices
            val partLabel = if (slip.partNumber.firstOrNull()?.isDigit() == true) "Part ${slip.partNumber}" else slip.partNumber
            Surface(
                modifier = Modifier.fillMaxWidth().then(
                    if (selectable) Modifier.clickable { onToggleSlip?.invoke(index) } else Modifier
                ),
                shape = MaterialTheme.shapes.large,
                color = if (selected) colors.surface else colors.surfaceContainerLow,
                border = BorderStroke(
                    width = if (selectable && selected) 1.5.dp else 1.dp,
                    color = if (selectable && selected) colors.primary else colors.outlineVariant
                )
            ) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(
                        Modifier.width(5.dp).fillMaxHeight().background(
                            if (selected) colors.primary else colors.outlineVariant
                        )
                    )
                    if (selectable) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onToggleSlip?.invoke(index) },
                            modifier = Modifier.align(Alignment.CenterVertically).padding(start = 4.dp)
                        )
                    }
                    Column(
                        Modifier.weight(1f).padding(
                            start = if (selectable) 4.dp else 14.dp,
                            end = 14.dp,
                            top = 12.dp,
                            bottom = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Assignment Slip (S-89)", style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.Bold)
                            Text(slip.date, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                        Text(slip.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (slip.assistant.isNotBlank()) {
                            Text("Assistant: ${slip.assistant}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(partLabel, modifier = Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(slip.hall, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.secondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InlineChatTextPreview(
    text: String,
    onCopy: () -> Unit,
    onShare: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Ready for Viber / Messenger", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("One-tap copy o share ng text schedule", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = onCopy) { Text("Copy") }
            }
            Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainer) {
                Text(
                    text,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        }
    }
}

@Composable
internal fun rememberShimmerBrush(): Brush {
    val colors = MaterialTheme.colorScheme
    val shimmerColors = listOf(
        colors.surfaceContainerHigh,
        colors.surfaceContainerHighest,
        colors.surfaceContainerHigh
    )
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val translate by transition.animateFloat(
        initialValue = -200f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translate, translate * 0.25f),
        end = Offset(translate + 320f, translate * 0.25f + 160f)
    )
}

@Composable
private fun SkeletonBar(
    brush: Brush,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp)
) {
    Box(modifier.clip(shape).background(brush))
}

@Composable
internal fun HomeMeetingsSkeleton(count: Int = 3) {
    val brush = rememberShimmerBrush()
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        SkeletonBar(brush, Modifier.fillMaxWidth(0.55f).height(14.dp))
                        SkeletonBar(brush, Modifier.fillMaxWidth(0.35f).height(11.dp))
                    }
                    SkeletonBar(brush, Modifier.size(20.dp), shape = CircleShape)
                }
            }
        }
    }
}

@Composable
internal fun ParticipantsListSkeleton(columns: Int = 1, rows: Int = 6) {
    val brush = rememberShimmerBrush()
    val colors = MaterialTheme.colorScheme
    val colCount = columns.coerceIn(1, 2)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(colCount) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surfaceContainer
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SkeletonBar(brush, Modifier.size(38.dp), shape = CircleShape)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkeletonBar(brush, Modifier.fillMaxWidth(0.65f).height(13.dp))
                                SkeletonBar(brush, Modifier.fillMaxWidth(0.45f).height(10.dp))
                            }
                            SkeletonBar(brush, Modifier.width(24.dp).height(18.dp), shape = RoundedCornerShape(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryListSkeleton(count: Int = 4) {
    val brush = rememberShimmerBrush()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(count) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainer
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SkeletonBar(brush, Modifier.fillMaxWidth(0.55f).height(15.dp))
                        SkeletonBar(brush, Modifier.width(64.dp).height(20.dp), shape = CircleShape)
                    }
                    SkeletonBar(brush, Modifier.fillMaxWidth(0.4f).height(11.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBar(brush, Modifier.weight(1f).height(34.dp), shape = RoundedCornerShape(10.dp))
                        SkeletonBar(brush, Modifier.weight(1f).height(34.dp), shape = RoundedCornerShape(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountsListSkeleton(count: Int = 4) {
    val brush = rememberShimmerBrush()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SkeletonBar(brush, Modifier.size(40.dp), shape = CircleShape)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkeletonBar(brush, Modifier.fillMaxWidth(0.5f).height(13.dp))
                        SkeletonBar(brush, Modifier.fillMaxWidth(0.35f).height(10.dp))
                    }
                    SkeletonBar(brush, Modifier.width(56.dp).height(22.dp), shape = CircleShape)
                }
            }
        }
    }
}

@Composable
internal fun WorkbookSkeleton(count: Int = 3) {
    val brush = rememberShimmerBrush()
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBar(brush, Modifier.size(28.dp), shape = RoundedCornerShape(8.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SkeletonBar(brush, Modifier.fillMaxWidth(0.7f).height(12.dp))
                    SkeletonBar(brush, Modifier.fillMaxWidth(0.4f).height(10.dp))
                }
            }
        }
    }
}

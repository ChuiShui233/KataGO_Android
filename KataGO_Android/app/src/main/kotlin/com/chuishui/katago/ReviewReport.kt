package com.chuishui.katago

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Icon
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.ChevronRight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import kotlin.math.abs
import kotlin.math.ceil

@Composable
internal fun diagnosisLabel(d: MoveDiagnosis): String = stringResource(diagnosisLabelId(d))

internal fun diagnosisLabelId(d: MoveDiagnosis): Int = when (d.category) {
    "pass" -> R.string.pass
    "group_risk" -> R.string.hub_group_risk
    "dense_shape" -> R.string.hub_dense_shape
    "capture" -> R.string.report_capture
    "captured" -> R.string.report_captured
    "atari" -> R.string.report_atari
    "self_atari" -> R.string.report_self_atari
    "direction" -> R.string.report_direction
    "lead_change" -> R.string.report_turn
    "top_choice" -> R.string.report_match
    "point_loss" -> R.string.report_points
    "rate_loss" -> R.string.report_rate
    else -> R.string.report_other
}

@Composable
internal fun ReviewReport(record: ReviewRecord, points: Map<Int, ReviewPoint>, seek: (Int) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val report = remember(record, points, locale) {
        val meta = context.getString(R.string.review_meta, record.boardSize, record.komi?.toString() ?: "—", record.rules ?: "—") +
            (record.result?.let { " · $it" } ?: "")
        ReportSnapshot(record, points, meta, context.getString(R.string.review_progress, points.size, record.moves.size + 1),
            context.resources.getStringArray(R.array.report_severity).toList(), locale, context::getString)
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(record.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                ExportReport(report)
            }
            Text(report.meta, style = FluentTheme.typography.caption)
            Text(report.progress, color = FluentTheme.colors.text.accent.primary)
            if (report.diagnostics.isEmpty()) Text(stringResource(R.string.review_missing))
            else {
                ReportRow(listOf("") + report.sides)
                report.summary.forEach { ReportRow(it) }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(FluentTheme.colors.stroke.card.defaultSolid))
                Text(stringResource(R.string.report_phases), fontWeight = FontWeight.SemiBold)
                report.stages.forEach { ReportRow(it) }
                Text(stringResource(R.string.report_limits), style = FluentTheme.typography.caption,
                    color = FluentTheme.colors.text.text.secondary)
            }
        }
    }
    if (points.isEmpty()) return
    val positions = List(record.moves.size + 1) { points[it] }
    ReportPlot(positions.map { it?.blackRate }, false, seek)
    val leads = positions.map { it?.blackLead }
    if (leads.any { it != null }) ReportPlot(leads, true, seek)
    for ((title, moves) in report.sections) {
        if (moves.isEmpty()) continue
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(moves.size.toString(), color = FluentTheme.colors.text.text.secondary)
        }
        for (d in moves) key(title, d.step) { ReportMoveCard(report, title, d, seek) }
    }
}

@Composable
private fun ExportReport(report: ReportSnapshot) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Freeze the step coverage at the tap, even if the background queue keeps running.
    var pending by remember { mutableStateOf<ReportSnapshot?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val snapshot = pending
        if (uri == null || snapshot == null) pending = null
        else scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = snapshot.markdown().toByteArray(Charsets.UTF_8)
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                }
                Toast.makeText(context, R.string.md_saved, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.save_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
            } finally {
                pending = null
            }
        }
    }
    AccentButton(disabled = pending != null, onClick = {
        pending = report
        try {
            picker.launch(reportFileName(report.record.title))
        } catch (e: android.content.ActivityNotFoundException) {
            pending = null
            Toast.makeText(context, context.getString(R.string.save_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
        }
    }) { Text(stringResource(R.string.md_export)) }
}

@Composable
private fun ReportMoveCard(report: ReportSnapshot, title: Int, d: MoveDiagnosis, seek: (Int) -> Unit) {
    val accent = FluentTheme.colors.text.accent.primary
    val secondary = FluentTheme.colors.text.text.secondary
    val label = if (title == R.string.report_mistakes) report.levels[d.severity] else report.phases[d.phase]
    val decimal = remember(report.locale) { report.decimalFormat() }
    Card(onClick = { seek(d.step) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.background(accent.copy(alpha = .10f), RoundedCornerShape(8.dp))
                .widthIn(min = 40.dp).padding(horizontal = 6.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("#${d.step}", color = accent, fontWeight = FontWeight.SemiBold, style = FluentTheme.typography.caption)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(report.played(d.step) + " · " + label, fontWeight = FontWeight.SemiBold)
                val loss = d.pointLoss?.let { " · " + stringResource(R.string.report_points) + " " + decimal.format(it) }.orEmpty()
                Text(report.rates(d) + loss, style = FluentTheme.typography.caption)
                val best = report.best(d.step)
                Text(report.label(d) + if (best == "—") "" else " · " + stringResource(R.string.review_best, best),
                    color = secondary, style = FluentTheme.typography.caption)
            }
            Icon(Icons.Filled.ChevronRight, null, modifier = Modifier.size(16.dp), tint = secondary)
        }
    }
}

@Composable
private fun ReportRow(cells: List<String>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(cells.first(), modifier = Modifier.weight(1.6f), style = FluentTheme.typography.caption)
        for (i in 1..2) Text(cells[i], modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReportPlot(values: List<Float?>, lead: Boolean, seek: (Int) -> Unit) {
    val primary = FluentTheme.colors.text.accent.primary
    val secondary = FluentTheme.colors.text.text.secondary
    val scale = if (lead) ceil(values.filterNotNull().maxOf { abs(it) }).coerceAtLeast(1f) else 1f
    val latestSeek by rememberUpdatedState(seek)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (lead) Text(stringResource(R.string.report_lead), color = primary)
            else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.review_black_rate), color = primary)
                Text(stringResource(R.string.report_white), color = secondary)
            }
            Row {
                Column(Modifier.height(112.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    val labels = if (lead) listOf("+${scale.toInt()}", "0", "−${scale.toInt()}") else listOf("100%", "50%", "0%")
                    labels.forEach { Text(it, style = FluentTheme.typography.caption) }
                }
                Canvas(Modifier.weight(1f).height(112.dp).padding(8.dp).pointerInput(values.size) {
                    detectTapGestures { latestSeek(reviewStep(it.x / size.width.coerceAtLeast(1), values.lastIndex)) }
                }) {
                    for (y in listOf(0f, size.height / 2f, size.height)) {
                        drawLine(secondary.copy(alpha = .22f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                    for (white in listOf(false, true)) {
                        if (lead && white) continue
                        val color = if (white) secondary else primary
                        var last: Offset? = null
                        values.forEachIndexed { index, sample ->
                            if (sample == null) last = null else {
                                val x = if (values.size == 1) size.width / 2 else size.width * index / values.lastIndex
                                val y = when { lead -> .5f - .5f * sample / scale; white -> sample; else -> 1f - sample }
                                val point = Offset(x, size.height * y)
                                last?.let { drawLine(color, it, point, 2.dp.toPx()) }
                                drawCircle(color, 1.5.dp.toPx(), point)
                                last = point
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("#0", style = FluentTheme.typography.caption)
                Text(stringResource(R.string.report_jump), style = FluentTheme.typography.caption)
                Text("#${values.lastIndex}", style = FluentTheme.typography.caption)
            }
        }
    }
}

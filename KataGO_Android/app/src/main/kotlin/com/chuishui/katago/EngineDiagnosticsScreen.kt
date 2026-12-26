package com.chuishui.katago

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.engine.GtpEngine
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.darkColors
import io.github.composefluent.surface.Card
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun EngineDiagnosticsScreen(visible: Boolean, engine: GtpEngine, onBack: () -> Unit) {
    BackHandler(enabled = visible, onBack = onBack)
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
    ) {
        FluentTheme(colors = darkColors()) {
            var performance by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize().background(Color.Black)
                // Hit-test empty space too, so taps cannot play on the board below.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.diagnostics_title), modifier = Modifier.weight(1f),
                        style = FluentTheme.typography.title, color = Color.White)
                    SubtleButton(onClick = onBack) { Text(stringResource(R.string.back), color = Color.White) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(selected = !performance, onSelectedChanged = { performance = false }) {
                        Text(stringResource(R.string.diagnostics_log), color = Color.White)
                    }
                    PillButton(selected = performance, onSelectedChanged = { performance = true }) {
                        Text(stringResource(R.string.diagnostics_perf), color = Color.White)
                    }
                }
                if (performance) PerformanceView(engine) else EngineLogView(engine, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun EngineLogView(engine: GtpEngine, modifier: Modifier, compact: Boolean = false) {
    val limit = if (compact) 40 else 300
    val state = rememberLazyListState()
    val lines by produceState(engine.diagnostics.snapshot(limit), engine, limit) {
        while (true) {
            delay(400)
            val latest = engine.diagnostics.snapshot(limit)
            if (value.lastOrNull()?.sequence != latest.lastOrNull()?.sequence) {
                // Pin to the bottom only if the reader hasn't scrolled into history.
                val follow = !state.isScrollInProgress && !state.canScrollBackward
                value = latest
                if (follow) state.requestScrollToItem(0)
            }
        }
    }
    Box(modifier.background(Color.Black).padding(12.dp)) {
        if (lines.isEmpty()) {
            Text(stringResource(R.string.diagnostics_empty), color = Color.White, fontSize = 13.sp)
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = state, reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom)) {
                items(lines.asReversed(), key = { it.sequence }) { line ->
                    val time = line.elapsedMs
                    Text("+${time / 1000}.${(time % 1000).toString().padStart(3, '0')}  ${line.text}",
                        color = Color.White, style = FluentTheme.typography.body.copy(
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp))
                }
            }
        }
    }
}

private data class AppStats(val rssKiB: Long? = null, val threads: Int? = null)

private fun appStats(): AppStats = runCatching {
    // Android exposes the current process, not necessarily the separate CPU engine.
    val lines = File("/proc/self/status").readLines()
    val rss = lines.firstOrNull { it.startsWith("VmRSS:") }?.substringAfter(':')
        ?.trim()?.substringBefore(' ')?.toLongOrNull()
    val threads = lines.firstOrNull { it.startsWith("Threads:") }?.substringAfter(':')?.trim()?.toIntOrNull()
    AppStats(rss, threads)
}.getOrDefault(AppStats())

@Composable
private fun PerformanceView(engine: GtpEngine) {
    val app by produceState(AppStats()) {
        while (true) {
            value = withContext(Dispatchers.IO) { appStats() }
            delay(1000)
        }
    }
    val search by produceState(engine.diagnostics.search(), engine) {
        while (true) {
            delay(400)
            value = engine.diagnostics.search()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(if (search?.active == true) R.string.diagnostics_searching else R.string.diagnostics_last),
            style = FluentTheme.typography.title, color = Color.White)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("visits/s", search?.visitsPerSecond?.let { String.format(Locale.getDefault(), "%.1f", it) })
                Metric(stringResource(R.string.diagnostics_visits), search?.visits?.toString())
                Metric(stringResource(R.string.diagnostics_time), search?.elapsedMs?.let { "$it ms" })
            }
        }
        Text(stringResource(R.string.diagnostics_search_hint), style = FluentTheme.typography.caption,
            color = Color.White.copy(alpha = .72f))
        Text(stringResource(R.string.diagnostics_process), style = FluentTheme.typography.title, color = Color.White)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("RSS", app.rssKiB?.let { String.format(Locale.getDefault(), "%.1f MiB", it / 1024.0) })
                Metric(stringResource(R.string.diagnostics_threads), app.threads?.toString())
            }
        }
        Text(stringResource(R.string.diagnostics_process_hint), style = FluentTheme.typography.caption,
            color = Color.White.copy(alpha = .72f))
    }
}

@Composable
private fun Metric(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = Color.White)
        Text(value ?: "—", style = FluentTheme.typography.body.copy(fontFamily = FontFamily.Monospace), color = Color.White)
    }
}

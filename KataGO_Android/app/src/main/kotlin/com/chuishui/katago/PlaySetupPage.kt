package com.chuishui.katago

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.engine.HumanModelInfo
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PlaySetupPage(model: File, onDismiss: () -> Unit, onConfirm: (Int, String) -> Unit, onLoad: () -> Unit) {
    BackHandler(enabled = LocalMainPageActive.current, onBack = onDismiss)
    var size by rememberSaveable(model.path) { mutableIntStateOf(19) }
    var black by rememberSaveable(model.path) { mutableStateOf(true) }
    var human by remember(model) { mutableStateOf<Boolean?>(null) }
    var error by remember(model) { mutableStateOf<String?>(null) }
    LaunchedEffect(model) {
        val result = withContext(Dispatchers.IO) { runCatching { HumanModelInfo.requiresProfile(model) } }
        result.onSuccess { human = it }.onFailure { error = it.message ?: model.name }
    }
    Column(Modifier.fillMaxSize().background(FluentTheme.colors.background.mica.base)
        .navigationBarsPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.play_setup), style = FluentTheme.typography.title, modifier = Modifier.weight(1f))
            SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
        }
        Column(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.model_colon, model.name), style = FluentTheme.typography.body,
                color = FluentTheme.colors.text.text.secondary)
            error?.let { Text(stringResource(R.string.engine_error, it)) }
            SetupCard(stringResource(R.string.board_size)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in listOf(9, 13, 19)) {
                        PillButton(selected = n == size, onSelectedChanged = { size = n }) { Text("$n × $n") }
                    }
                }
            }
            SetupCard(stringResource(R.string.play_side)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(selected = black, onSelectedChanged = { black = true }) { Text(stringResource(R.string.side_black)) }
                    PillButton(selected = !black, onSelectedChanged = { black = false }) { Text(stringResource(R.string.side_white)) }
                }
            }
            if (human == true) HumanProfileCard()
        }
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Button(onClick = onLoad, disabled = human == null) { Text(stringResource(R.string.load_game)) }
            AccentButton(onClick = { onConfirm(size, if (black) "black" else "white") }, disabled = human == null) {
                Text(stringResource(R.string.action_play))
            }
        }
    }
}

@Composable
private fun SetupCard(heading: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(heading, style = FluentTheme.typography.body, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun HumanProfileCard() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("katago", Context.MODE_PRIVATE) }
    val initial = remember { HumanModelInfo.validProfile(prefs.getString("human_sl_profile", null)) }
    val styles = listOf("rank", "preaz", "proyear")
    var style by remember { mutableStateOf(initial.substringBefore('_')) }
    var rank by remember { mutableStateOf(if (style == "proyear") "5k" else initial.substringAfter('_')) }
    var year by remember { mutableStateOf(if (style == "proyear") initial.substringAfter('_') else "2023") }
    fun save() {
        val value = style + "_" + if (style == "proyear") year else rank
        prefs.edit().putString("human_sl_profile", HumanModelInfo.validProfile(value)).apply()
    }
    SetupCard(stringResource(R.string.human_strength)) {
        Text(stringResource(R.string.human_style), style = FluentTheme.typography.body)
        ComboBox(items = listOf(stringResource(R.string.human_modern), stringResource(R.string.human_classic),
            stringResource(R.string.human_pro)), selected = styles.indexOf(style),
            onSelectionChange = { index, _ -> style = styles[index]; save() })
        val pro = style == "proyear"
        Text(stringResource(if (pro) R.string.human_year else R.string.human_rank), style = FluentTheme.typography.body)
        val options = if (pro) HumanModelInfo.years.map { it.toString() } else HumanModelInfo.ranks
        val names = if (pro) options else options.map {
            stringResource(if (it.endsWith('k')) R.string.human_kyu else R.string.human_dan, it.dropLast(1).toInt())
        }
        key(pro) {
            ComboBox(items = names, selected = options.indexOf(if (pro) year else rank),
                onSelectionChange = { index, _ ->
                    if (pro) year = options[index] else rank = options[index]
                    save()
                })
        }
        Text(stringResource(R.string.human_hint), style = FluentTheme.typography.caption,
            color = FluentTheme.colors.text.text.secondary)
    }
}

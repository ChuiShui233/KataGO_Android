package com.chuishui.katago

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.save.GameSaveStore
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card

@Composable
fun SavePickerScreen(
    visible: Boolean,
    saves: List<GameSaveStore.SavedGame>,
    onPick: (GameSaveStore.SavedGame) -> Unit,
    onDelete: (GameSaveStore.SavedGame) -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }),
    ) {
        BackHandler(enabled = visible && LocalMainPageActive.current) { onDismiss() }
        SavePickerContent(
            saves = saves,
            onPick = onPick,
            onDelete = onDelete,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun SavePickerContent(
    saves: List<GameSaveStore.SavedGame>,
    onPick: (GameSaveStore.SavedGame) -> Unit,
    onDelete: (GameSaveStore.SavedGame) -> Unit,
    onDismiss: () -> Unit,
) {
    val fmt = remember { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()) }
    var toDelete by remember { mutableStateOf<GameSaveStore.SavedGame?>(null) }
    // Loading defaults to the manual archive; automatic recovery points are one switch away.
    var autoCategory by rememberSaveable { mutableStateOf(false) }
    val manualSaves = saves.filterNot { it.isAuto }
    val autoSaves = saves.filter { it.isAuto }
    val shown = if (autoCategory) autoSaves else manualSaves

    toDelete?.let { pending ->
        FluentModalDialog(
            onDismiss = { toDelete = null },
            title = stringResource(R.string.delete),
        ) {
            Text(stringResource(R.string.delete_model_confirm, fmt.format(java.util.Date(pending.file.lastModified()))))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { toDelete = null }) { Text(stringResource(R.string.back)) }
                AccentButton(onClick = {
                    onDelete(pending)
                    toDelete = null
                }) { Text(stringResource(R.string.delete)) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FluentTheme.colors.background.mica.base),
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.select_save),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(
                            if (autoCategory) R.string.auto_saves_count else R.string.manual_saves_count,
                            shown.size,
                        ),
                        fontSize = 12.sp,
                        color = FluentTheme.colors.text.text.secondary,
                    )
                }
                SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(selected = !autoCategory, onSelectedChanged = { autoCategory = false }) {
                    Text(stringResource(R.string.manual_saves_count, manualSaves.size))
                }
                PillButton(selected = autoCategory, onSelectedChanged = { autoCategory = true }) {
                    Text(stringResource(R.string.auto_saves_count, autoSaves.size))
                }
            }
            Spacer(Modifier.height(12.dp))
            if (shown.isEmpty()) {
                Card(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(if (autoCategory) R.string.no_auto_saves else R.string.no_saved_game),
                            fontSize = 14.sp,
                            color = FluentTheme.colors.text.text.secondary,
                        )
                    }
                }
            } else {
                // Each save is its own card; no shared container or dividers between entries.
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                ) {
                    items(shown, key = { it.file.absolutePath }) { saved ->
                        val ts = fmt.format(java.util.Date(saved.file.lastModified()))
                        val size = saved.boardSize
                        // Human side is the opposite of the engine's color in a saved game.
                        val side = if (saved.engineColor == 'B') R.string.side_white else R.string.side_black
                        Card(
                            onClick = { onPick(saved) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BoardThumbnail(size, saved.moves)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        ts,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        stringResource(R.string.save_item, "$size × $size", saved.moves.size,
                                            stringResource(side)),
                                        style = FluentTheme.typography.caption,
                                        color = FluentTheme.colors.text.text.secondary,
                                    )
                                }
                                SubtleButton(onClick = { toDelete = saved }) {
                                    Text(stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

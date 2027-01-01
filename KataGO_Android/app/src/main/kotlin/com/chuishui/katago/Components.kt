package com.chuishui.katago

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.ProgressRing
import io.github.composefluent.component.ProgressRingSize
import io.github.composefluent.surface.Card
import io.github.composefluent.surface.CardColor
import io.github.composefluent.surface.CardDefaults
import io.github.composefluent.component.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FluentDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .then(
                        if (dismissOnClickOutside) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss,
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)),
                ) {
                Card(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    cardColors = CardDefaults.cardColors(
                        default = CardColor(
                            fillColor = FluentTheme.colors.background.solid.quaternary,
                            contentColor = FluentTheme.colors.text.text.primary,
                            borderBrush = SolidColor(FluentTheme.colors.stroke.card.defaultSolid),
                        ),
                    ),
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                        content()
                    }
                }
            }
        }
    }
}

/**
 * True modal dialog opened in a real window layer (Compose
 * [androidx.compose.ui.window.Dialog]). Unlike [FluentDialog], which renders
 * inline in the composition and is thus clipped / scrolled by its parent
 * layout, this covers the entire screen no matter where it is invoked from.
 */
@Composable
fun FluentModalDialog(
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // A Dialog has its own window; let Compose (not the legacy adjustPan path)
        // handle the IME so the focused field stays above the keyboard with no
        // transparent/blank band at the bottom of the app.
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .systemBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                onClick = {},
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                cardColors = CardDefaults.cardColors(
                    default = CardColor(
                        fillColor = FluentTheme.colors.background.solid.quaternary,
                        contentColor = FluentTheme.colors.text.text.primary,
                        borderBrush = SolidColor(FluentTheme.colors.stroke.card.defaultSolid),
                    ),
                ),
            ) {
                Column(Modifier.padding(24.dp)) {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                    content()
                }
            }
        }
    }
}

/** Fluent ProgressRing with an optional caption, used while review data is being loaded. */
@Composable
internal fun FluentLoadingIndicator(
    modifier: Modifier = Modifier,
    message: String? = null,
    size: Dp = ProgressRingSize.Medium,
    vertical: Boolean = false,
) {
    val content: @Composable () -> Unit = {
        ProgressRing(size = size)
        if (message != null) {
            Text(
                text = message,
                style = FluentTheme.typography.caption,
                color = FluentTheme.colors.text.text.secondary,
            )
        }
    }
    if (vertical) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

/** Square board thumbnail used by archive, save and result cards; fades in once rendered. */
@Composable
internal fun BoardThumbnail(
    boardSize: Int,
    moves: List<BoardState.Move>,
    modifier: Modifier = Modifier,
    setup: List<BoardState.Move> = emptyList(),
    thumbnailSize: Dp = 64.dp,
) {
    val context = LocalContext.current.applicationContext
    val resolution = if (thumbnailSize >= 96.dp) 360 else 180
    val image by produceState<ImageBitmap?>(null, boardSize, moves, setup, resolution) {
        value = withContext(Dispatchers.Default) {
            val board = BoardState(boardSize)
            for (stone in setup) board.grid[stone.vertex] = stone.color
            for (move in moves) board.forcePlay(move.vertex, move.color, move.pass)
            BoardArtRenderer(context).use { renderer ->
                renderer.renderCropped(resolution, boardSize, board.grid, 0, 0, boardSize, boardSize, emptySet()).asImageBitmap()
            }
        }
    }
    Box(modifier.size(thumbnailSize), contentAlignment = Alignment.Center) {
        // Fade the finished board in once it has been rendered; no spinner ring while rendering.
        Crossfade(targetState = image, animationSpec = tween(240), label = "boardThumbnail") { bitmap ->
            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize())
        }
    }
}

@Composable
fun EditableValueText(
    value: String,
    onClick: () -> Unit,
    suffix: String = "",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Text(
        text = value + suffix,
        fontSize = 12.sp,
        color = if (enabled) Color.Unspecified else FluentTheme.colors.text.text.secondary.copy(alpha = 0.6f),
        modifier = modifier.then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

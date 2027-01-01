package com.chuishui.katago

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Icon
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.FullScreenMaximize
import io.github.composefluent.icons.filled.FullScreenMinimize

private val BoardToolButtonWidth = 40.dp
// Fluent Button/SubtleButton use a 32.dp minimum height, which is the Pass/Undo row height.
private val BoardToolButtonHeight = 32.dp
// Glyphs are drawn in a 24-unit grid; a 22.dp viewport scales the whole icon down slightly.
private val BoardToolIconSize = 22.dp

/**
 * Board toolbar: four original line glyphs (numbered stone, focus target, winrate trace and
 * engine console) plus the Fluent fullscreen toggle used by the landscape rail.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardTools(
    numbered: Boolean,
    toggle: (Boolean) -> Unit,
    review: () -> Unit,
    logs: () -> Unit,
    focusActive: Boolean = false,
    focusAvailable: Boolean = false,
    onFocus: () -> Unit = {},
    showFullscreen: Boolean = false,
    fullscreen: Boolean = false,
    onFullscreen: () -> Unit = {},
) {
    val label = stringResource(R.string.move_numbers)
    val ink = FluentTheme.colors.text.text.primary
    val accent = FluentTheme.colors.text.accent.primary
    val reviewLabel = stringResource(R.string.review_title)
    val logsLabel = stringResource(R.string.diagnostics_title)
    val focusLabel = stringResource(if (focusActive) R.string.focus_study_stop else R.string.focus_study_action)
    // FlowRow keeps every icon reachable in the narrow landscape rail: when five buttons do not
    // fit on one line the trailing ones wrap instead of being pushed out of the rail.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.size(BoardToolButtonWidth, BoardToolButtonHeight).clip(RoundedCornerShape(6.dp))
            .background(if (numbered) accent.copy(alpha = .13f) else Color.Transparent)
            .semantics { contentDescription = label }
            .toggleable(numbered, role = Role.Switch, onValueChange = toggle), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(BoardToolIconSize)) {
                val c = if (numbered) accent else ink
                val u = size.width / 24
                drawCircle(c, 9.5f * u, style = Stroke(1.6f * u))
                fun line(x: Int, y: Int, a: Int, b: Int) = drawLine(c, Offset(x*u,y*u), Offset(a*u,b*u), 1.8f*u, StrokeCap.Round)
                line(9,10,12,8); line(12,8,12,16); line(9,16,15,16)
            }
        }
        SubtleButton(
            onClick = { if (focusActive || focusAvailable) onFocus() },
            disabled = !(focusActive || focusAvailable),
            iconOnly = true,
            modifier = Modifier.size(BoardToolButtonWidth, BoardToolButtonHeight).clip(RoundedCornerShape(6.dp))
                .background(if (focusActive) accent.copy(alpha = .13f) else Color.Transparent)
                .semantics { contentDescription = focusLabel },
        ) {
            Canvas(Modifier.size(BoardToolIconSize)) {
                val c = if (focusActive) accent else ink
                val u = size.minDimension / 24
                val center = Offset(12 * u, 12 * u)
                drawCircle(c, 6.5f * u, center, style = Stroke(1.7f * u))
                drawCircle(c, 1.7f * u, center)
                fun tick(x1: Float, y1: Float, x2: Float, y2: Float) =
                    drawLine(c, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 1.7f * u, StrokeCap.Round)
                tick(12f, 2.5f, 12f, 5.5f); tick(12f, 18.5f, 12f, 21.5f)
                tick(2.5f, 12f, 5.5f, 12f); tick(18.5f, 12f, 21.5f, 12f)
            }
        }
        SubtleButton(onClick = review, iconOnly = true, modifier = Modifier.size(BoardToolButtonWidth, BoardToolButtonHeight).semantics { contentDescription = reviewLabel }) {
            Canvas(Modifier.size(BoardToolIconSize)) {
                val u = size.minDimension / 24
                // Peak and underline share the same top/bottom ink bounds as the first two icons.
                val points = listOf(3f to 17f, 9f to 10f, 13f to 14f, 21f to 2.6f)
                points.zipWithNext { a,b -> drawLine(ink, Offset(a.first*u,a.second*u), Offset(b.first*u,b.second*u), 1.9f*u, StrokeCap.Round) }
                drawLine(ink, Offset(3*u,21.65f*u), Offset(21*u,21.65f*u), 1.4f*u, StrokeCap.Round)
            }
        }
        SubtleButton(onClick = logs, iconOnly = true, modifier = Modifier.size(BoardToolButtonWidth, BoardToolButtonHeight).semantics { contentDescription = logsLabel }) {
            Canvas(Modifier.size(BoardToolIconSize)) {
                val u = size.minDimension / 24
                // The compact ">" keeps breathing room below, while "_" sits on the shared
                // bottom ink guide of the other icons (outer bottom edge at y = 22.3).
                drawLine(ink, Offset(3.5f*u,2.6f*u), Offset(11.3f*u,10.3f*u), 1.8f*u, StrokeCap.Round)
                drawLine(ink, Offset(11.3f*u,10.3f*u), Offset(3.5f*u,18*u), 1.8f*u, StrokeCap.Round)
                drawLine(ink, Offset(13.2f*u,21.4f*u), Offset(20.5f*u,21.4f*u), 1.8f*u, StrokeCap.Round)
            }
        }
        if (showFullscreen) {
            val fullscreenLabel = stringResource(if (fullscreen) R.string.fullscreen_exit else R.string.fullscreen_enter)
            SubtleButton(
                onClick = onFullscreen,
                iconOnly = true,
                modifier = Modifier
                    .size(BoardToolButtonWidth, BoardToolButtonHeight)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (fullscreen) accent.copy(alpha = .13f) else Color.Transparent)
                    .semantics { contentDescription = fullscreenLabel },
            ) {
                Icon(
                    imageVector = if (fullscreen) Icons.Filled.FullScreenMinimize else Icons.Filled.FullScreenMaximize,
                    contentDescription = null,
                    tint = if (fullscreen) accent else ink,
                    modifier = Modifier.size(BoardToolIconSize),
                )
            }
        }
    }
}

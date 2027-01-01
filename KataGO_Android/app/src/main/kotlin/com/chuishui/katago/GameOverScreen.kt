package com.chuishui.katago

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import io.github.composefluent.surface.CardColor
import io.github.composefluent.surface.CardDefaults

/**
 * Full-screen Fluent game-over result page shown when the game ends (engine
 * resigns or two passes finish the game). Replaces the old modal dialog and
 * reports the outcome from the human's perspective. Pure UI: all behaviour is
 * delegated through [onPlayAgain] / [onReview] / [onBackHome].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameOverScreen(
    visible: Boolean,
    title: String,
    message: String,
    result: String?,
    won: Boolean?,
    boardSize: Int,
    moves: List<BoardState.Move>,
    movesCount: Int,
    elapsed: String,
    humanColor: Char,
    reviewEnabled: Boolean,
    onPlayAgain: () -> Unit,
    onReview: () -> Unit,
    onBackHome: () -> Unit,
) {
    if (visible) BackHandler(onBack = onBackHome)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) + slideInVertically(tween(280)) { it / 16 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 16 },
    ) {
        val personalization = LocalPersonalization.current
        val accent = FluentTheme.colors.text.accent.primary
        val secondary = FluentTheme.colors.text.text.secondary
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (personalization.hasBackground) Modifier
                    else Modifier.background(FluentTheme.colors.background.mica.base)
                )
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.game_over),
                        style = FluentTheme.typography.title,
                        color = FluentTheme.colors.text.text.primary,
                    )
                    Card(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        cardColors = CardDefaults.cardColors(
                            default = CardColor(
                                fillColor = FluentTheme.colors.background.solid.quaternary,
                                contentColor = FluentTheme.colors.text.text.primary,
                                borderBrush = SolidColor(FluentTheme.colors.stroke.card.defaultSolid),
                            ),
                        ),
                    ) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // Hero: result badge + headline + explanation.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                ResultBadge(won)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        title,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (won == true) accent else FluentTheme.colors.text.text.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        message,
                                        style = FluentTheme.typography.body,
                                        color = secondary,
                                    )
                                }
                            }
                            HorizontalDivider(color = FluentTheme.colors.stroke.card.defaultSolid)
                            // Summary tiles: result, moves, time, color, board size.
                            FlowRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                result?.let {
                                    StatTile(stringResource(R.string.game_over_stat_result), it)
                                }
                                StatTile(stringResource(R.string.game_over_stat_moves), movesCount.toString())
                                StatTile(stringResource(R.string.game_over_stat_time), elapsed)
                                StatTile(
                                    stringResource(R.string.game_over_stat_side),
                                    stringResource(if (humanColor == 'B') R.string.side_black else R.string.side_white),
                                )
                                StatTile(stringResource(R.string.game_over_stat_board), "$boardSize × $boardSize")
                            }
                            if (moves.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    BoardThumbnail(
                                        boardSize = boardSize,
                                        moves = moves,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(FluentTheme.colors.controlAlt.secondary),
                                        thumbnailSize = 112.dp,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            stringResource(R.string.game_over_final_board),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            stringResource(R.string.game_over_stat_moves) + " · " + movesCount,
                                            style = FluentTheme.typography.caption,
                                            color = secondary,
                                        )
                                    }
                                }
                            }
                            // Actions: primary rematch, secondary review, subtle back home.
                            FlowRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AccentButton(onClick = onPlayAgain) {
                                    Text(stringResource(R.string.play_again))
                                }
                                Button(onClick = onReview, disabled = !reviewEnabled) {
                                    Text(stringResource(R.string.tab_review))
                                }
                                SubtleButton(onClick = onBackHome) {
                                    Text(stringResource(R.string.back_home))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultBadge(won: Boolean?) {
    val accent = FluentTheme.colors.text.accent.primary
    val label = stringResource(
        when (won) {
            true -> R.string.game_over_badge_win
            false -> R.string.game_over_badge_loss
            null -> R.string.game_over_badge_draw
        }
    )
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(
                if (won == true) accent.copy(alpha = 0.14f)
                else FluentTheme.colors.controlAlt.secondary
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = if (label.length > 1) 14.sp else 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won == true) accent else FluentTheme.colors.text.text.secondary,
        )
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    Column(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(FluentTheme.colors.controlAlt.secondary)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            style = FluentTheme.typography.caption,
            color = FluentTheme.colors.text.text.secondary,
        )
        Text(
            value,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

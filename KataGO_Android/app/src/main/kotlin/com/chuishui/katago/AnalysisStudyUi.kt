package com.chuishui.katago

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Slider
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import kotlin.math.roundToInt

/**
 * Explains the focused-analysis contract before entering point-selection mode.
 * Focus only steers extra search; it never plays the selected move.
 */
@Composable
internal fun FocusStudySetupDialog(
    visible: Boolean,
    initialProbability: Float,
    onDismiss: () -> Unit,
    onStart: (Float) -> Unit,
) {
    if (!visible) return
    var probability by remember(visible) {
        mutableStateOf(FocusStudy.normalizeProbability(initialProbability))
    }
    FluentModalDialog(onDismiss = onDismiss, title = stringResource(R.string.focus_study_title)) {
        // The dialog window supplies the available height. Scroll only the body so the title
        // stays visible while the description, slider and buttons remain reachable on short
        // screens or in landscape.
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(R.string.focus_study_desc),
                fontSize = 13.sp,
                color = FluentTheme.colors.text.text.secondary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.focus_study_notice),
                fontSize = 12.sp,
                color = FluentTheme.colors.text.text.secondary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.focus_study_strength, (probability * 100f).roundToInt()),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Slider(
                value = probability,
                onValueChange = { probability = FocusStudy.normalizeProbability(it) },
                valueRange = FocusStudy.MIN_UI_PROBABILITY..FocusStudy.MAX_UI_PROBABILITY,
            )
            Text(
                stringResource(R.string.focus_study_strength_hint),
                fontSize = 12.sp,
                color = FluentTheme.colors.text.text.secondary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                AccentButton(onClick = { onStart(probability) }) {
                    Text(stringResource(R.string.focus_study_start))
                }
            }
        }
    }
}

/**
 * One-line live status for focus study, placed in the same reserved status area
 * used by the optional AI-plan share row so board geometry never shifts.
 */
@Composable
internal fun FocusStudyStatusRow(
    targetLabel: String?,
    candidate: SearchCandidate?,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = FluentTheme.colors.text.accent.primary
    val text = when {
        targetLabel == null -> stringResource(R.string.focus_study_pick_hint)
        candidate == null -> stringResource(R.string.focus_study_status_pending, targetLabel)
        else -> {
            val visits = FocusStudy.formatVisits(candidate.visits)
            val winrate = FocusStudy.formatWinrate(candidate.winrate)
            if (winrate != null) {
                stringResource(R.string.focus_study_status, targetLabel, visits, winrate)
            } else {
                stringResource(R.string.focus_study_status_no_winrate, targetLabel, visits)
            }
        }
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 18.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.focus_study_stop),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            modifier = Modifier
                .clickable(onClick = onStop)
                .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
        )
    }
}

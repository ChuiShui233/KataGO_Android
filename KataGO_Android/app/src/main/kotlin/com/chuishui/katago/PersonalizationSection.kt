package com.chuishui.katago

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.config.PersonalizationSettings
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Slider
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalizationSection(
    settings: PersonalizationSettings,
    onSettingsChange: (PersonalizationSettings) -> Unit,
) {
    val context = LocalContext.current
    fun replaceBackground(uri: String) {
        val updated = settings.copy(backgroundUri = uri)
        updated.save(context)
        onSettingsChange(updated)
        context.removeCroppedImage(CropTarget.Background, settings.backgroundUri)
    }
    val crop = rememberImageCropper(CropTarget.Background, ::replaceBackground)
    Text(stringResource(R.string.personalization_title), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    Text(stringResource(R.string.personalization_hint), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.personalization_board_spacing), fontWeight = FontWeight.SemiBold)
    Text(String.format("%.0f dp", settings.boardSpacing), fontSize = 12.sp)
    Slider(
        value = settings.boardSpacing,
        onValueChange = {
            onSettingsChange(
                settings.copy(
                    boardSpacing = PersonalizationSettings.normalizeBoardSpacing(it.roundToInt().toFloat())
                )
            )
        },
        onValueChangeFinished = { settings.save(context) },
        valueRange = PersonalizationSettings.MIN_BOARD_SPACING..PersonalizationSettings.MAX_BOARD_SPACING,
        steps = 31,
    )
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.personalization_bg), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (settings.hasBackground) {
            Text(stringResource(R.string.personalization_bg_set), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
        }
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AccentButton(onClick = { crop(null) }) {
            Text(stringResource(R.string.personalization_bg_pick))
        }
        if (settings.hasBackground) {
            SubtleButton(onClick = { crop(Uri.parse(settings.backgroundUri)) }) {
                Text(stringResource(R.string.personalization_bg_crop))
            }
            SubtleButton(onClick = { replaceBackground("") }) {
                Text(stringResource(R.string.personalization_bg_clear))
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.personalization_overlay), fontWeight = FontWeight.SemiBold)
    Text(String.format("%.0f%%", settings.overlayAlpha * 100), fontSize = 12.sp)
    Slider(
        value = settings.overlayAlpha,
        onValueChange = { onSettingsChange(settings.copy(overlayAlpha = it)) },
        onValueChangeFinished = { settings.save(context) },
        valueRange = 0f..0.95f,
    )
    Spacer(Modifier.height(16.dp))
    if (settings.hasBackground) {
        Text(stringResource(R.string.personalization_board_alpha), fontWeight = FontWeight.SemiBold)
        Text(String.format("%.0f%%", settings.boardAlpha * 100), fontSize = 12.sp)
        Slider(
            value = settings.boardAlpha,
            onValueChange = { onSettingsChange(settings.copy(boardAlpha = it)) },
            onValueChangeFinished = { settings.save(context) },
            valueRange = 0.1f..1f,
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.personalization_blur), fontWeight = FontWeight.SemiBold)
        Text(String.format("%.0f dp", settings.blurRadius), fontSize = 12.sp)
        Slider(
            value = settings.blurRadius,
            onValueChange = { onSettingsChange(settings.copy(blurRadius = it)) },
            onValueChangeFinished = { settings.save(context) },
            valueRange = 0f..25f,
            steps = 24,
        )
    }
}

package com.chuishui.katago

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Text

/**
 * First-run "support the author" dialog shown once when the main screen is
 * reached: displays the reward QR code with a short note and a close button.
 */
@Composable
fun RewardDialog(onDismiss: () -> Unit) {
    FluentModalDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.about_support_title),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.about_support_hint),
                style = FluentTheme.typography.body,
                color = FluentTheme.colors.text.text.secondary,
                textAlign = TextAlign.Center,
            )
            Image(
                painter = painterResource(id = R.drawable.reward_qr),
                contentDescription = stringResource(R.string.about_support_title),
                modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)),
            )
            Text(
                stringResource(R.string.about_support_note),
                style = FluentTheme.typography.caption,
                color = FluentTheme.colors.text.text.secondary,
                textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                AccentButton(onClick = onDismiss) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

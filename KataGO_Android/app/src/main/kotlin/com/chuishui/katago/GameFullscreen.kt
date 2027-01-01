package com.chuishui.katago

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Icon
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.FullScreenMaximize
import io.github.composefluent.icons.filled.FullScreenMinimize
import kotlin.math.roundToInt

/** SharedPreferences key for the "hide other board buttons during play" setting. */
internal const val PREF_HIDE_BOARD_BUTTONS = "hide_board_buttons_during_play"

/**
 * Compact fullscreen toggle that sits in the normal game top bar. Its icon and accessibility
 * label switch between entering and leaving fullscreen.
 */
@Composable
internal fun FullscreenToggleButton(
    fullscreen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(if (fullscreen) R.string.fullscreen_exit else R.string.fullscreen_enter)
    SubtleButton(
        onClick = onClick,
        iconOnly = true,
        modifier = modifier
            .size(36.dp, 32.dp)
            .clip(RoundedCornerShape(6.dp))
            .semantics { contentDescription = label },
    ) {
        Icon(
            imageVector = if (fullscreen) Icons.Filled.FullScreenMinimize else Icons.Filled.FullScreenMaximize,
            contentDescription = null,
            tint = FluentTheme.colors.text.text.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Floating fullscreen / exit-fullscreen toggle rendered above the board. A dark translucent pill
 * keeps it legible over the wooden board and over custom backgrounds. The same control stays
 * available when all other buttons are hidden, so fullscreen can always be left again. While
 * fullscreen is active ("退出全屏") only the Fluent icon is shown; the label remains as the
 * accessibility / onClick description.
 */
@Composable
internal fun FullscreenOverlayButton(
    fullscreen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val label = stringResource(if (fullscreen) R.string.fullscreen_exit else R.string.fullscreen_enter)
    val iconOnly = fullscreen || !showLabel
    val shape = if (iconOnly) CircleShape else RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color(0xB3000000))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .heightIn(min = 40.dp)
            .padding(horizontal = if (iconOnly) 9.dp else 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (fullscreen) Icons.Filled.FullScreenMinimize else Icons.Filled.FullScreenMaximize,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(if (iconOnly) 22.dp else 20.dp),
        )
        if (!iconOnly) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Small chip shown while the fullscreen board is zoomed in; tapping it restores the 1x view. */
@Composable
internal fun BoardZoomResetChip(
    scale: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.fullscreen_reset_zoom, (scale * 100f).roundToInt())
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xB3000000))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Hides the Android status and navigation bars while [enabled] is true and brings them back when
 * fullscreen ends or the game screen leaves the composition. Transient bars revealed by a swipe
 * auto-hide again; returning from the background re-applies the immersive state.
 */
@Composable
internal fun HideSystemBarsInFullscreen(enabled: Boolean) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(enabled, view, lifecycleOwner) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        fun applyBars() {
            val c = controller ?: return
            if (enabled) {
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                c.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        applyBars()
        val observer = object : LifecycleEventObserver {
            override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                if (event == Lifecycle.Event.ON_RESUME) applyBars()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Never leave the window in immersive mode after fullscreen or the game ends.
            if (enabled) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

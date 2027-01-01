package com.chuishui.katago

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex

/**
 * Push + slight scale transition between two states that never draws more than two layers.
 * The settled state keeps its slot (and its remembered state) while the next state enters in
 * the other slot; an interrupted transition drops the old outgoing layer instead of stacking
 * a third one, which is what made fast tapping overlap.
 */
@Composable
internal fun <T : Any> ReviewSwitch(
    target: T,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    scale: Float = 0.96f,
    durationMs: Int = 240,
    direction: (from: T, to: T) -> Int = { _, _ -> 1 },
    content: @Composable (T) -> Unit,
) {
    var shownKey by remember { mutableStateOf(target) }
    var shownSlot by remember { mutableIntStateOf(0) }
    var leavingKey by remember { mutableStateOf<T?>(null) }
    var dir by remember { mutableIntStateOf(1) }
    val progress = remember { Animatable(1f) }
    val latestDirection by rememberUpdatedState(direction)
    var container by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(target) {
        if (target == shownKey) return@LaunchedEffect
        dir = latestDirection(shownKey, target)
        leavingKey = shownKey
        shownKey = target
        shownSlot = 1 - shownSlot
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        leavingKey = null
    }
    Box(modifier.clipToBounds().onSizeChanged { container = it }
        .animateContentSize(tween(durationMs, easing = FastOutSlowInEasing))) {
        for (slot in 0..1) {
            val incoming = slot == shownSlot
            val pageKey = if (incoming) shownKey else leavingKey ?: continue
            key(pageKey) {
                Box(Modifier.fillMaxWidth()
                    .zIndex(if (incoming) 1f else 0f)
                    .graphicsLayer {
                        fun place(sign: Float, fraction: Float) {
                            // Travel the whole container, not the layer's own size: pages of
                            // different heights then leave and enter at matching edges.
                            val axis = (if (vertical) container.height else container.width).toFloat()
                            val offset = sign * dir * fraction * axis
                            if (vertical) translationY = offset else translationX = offset
                            val s = 1f - (1f - scale) * fraction
                            scaleX = s
                            scaleY = s
                        }
                        val t = progress.value
                        if (incoming) {
                            if (leavingKey != null) place(1f, 1f - t) else place(1f, 0f)
                        } else {
                            place(-1f, t)
                        }
                    }) { content(pageKey) }
            }
        }
    }
}

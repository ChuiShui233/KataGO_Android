package com.chuishui.katago

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Icon
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.component.NavigationView
import io.github.composefluent.component.Text
import io.github.composefluent.component.menuItem
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.Home
import io.github.composefluent.icons.filled.Settings
import kotlinx.coroutines.launch

// A stone inside a rewind arrow. The vector inherits the same tint as the Fluent icons.
private val reviewIcon by lazy {
    ImageVector.Builder("Review", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3f, 4f)
            lineTo(3f, 9f)
            lineTo(8f, 9f)
            moveTo(3.6f, 9f)
            curveTo(4.9f, 5.4f, 8.2f, 3f, 12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7.8f, 21f, 4.3f, 18.2f, 3.3f, 14.3f)
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(15.5f, 12f)
            arcToRelative(3.5f, 3.5f, 0f, true, true, -7f, 0f)
            arcToRelative(3.5f, 3.5f, 0f, true, true, 7f, 0f)
            close()
        }
    }.build()
}

private val tabs by lazy {
    listOf(R.string.tab_play to Icons.Filled.Home, R.string.tab_review to reviewIcon,
        R.string.tab_settings to Icons.Filled.Settings)
}

internal val LocalBottomBarHeight = compositionLocalOf { 0.dp }
internal val LocalMainPageActive = compositionLocalOf { true }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainNavigation(
    pagerState: PagerState,
    background: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var highlight by remember(pagerState) { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    fun select(page: Int) {
        if (pagerState.targetPage == page) return
        scope.launch {
            val across = abs(page - pagerState.currentPage) > 1
            // Start from the visible fill, even when another tap reverses an unfinished transition.
            val fill = Animatable(highlight?.value ?: pagerState.currentPage + pagerState.currentPageOffsetFraction)
            highlight = fill
            try {
                launch {
                    fill.animateTo(page.toFloat(), tween(if (across) 260 else 180, easing = FastOutSlowInEasing))
                }
                pagerState.animateScrollToPage(page, animationSpec = tween(
                    durationMillis = if (across) 360 else 260, easing = FastOutSlowInEasing))
            } finally {
                if (highlight === fill) highlight = null
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            background()
            NavigationView(
                menuItems = {
                    tabs.forEachIndexed { page, (label, icon) ->
                        menuItem(
                            selected = pagerState.currentPage == page,
                            onClick = { select(page) },
                            text = { Text(stringResource(label)) },
                            icon = { Icon(icon, null, modifier = Modifier.size(20.dp)) },
                        )
                    }
                },
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                displayMode = NavigationDisplayMode.Top,
            ) { content() }
        } else {
            val settings = LocalPersonalization.current
            val ime = WindowInsets.isImeVisible
            val frost = !ime && Build.VERSION.SDK_INT >= 31 && settings.navBlur > 0 && settings.navOpacity < 100
            val layer = rememberGraphicsLayer()
            var heightPx by remember { mutableIntStateOf(0) }
            val bottom = with(LocalDensity.current) { if (ime) 0.dp else heightPx.toDp() }
            // Share the display list, not a bitmap. The blur is rendered only over the bottom strip.
            val capture = if (!frost) Modifier else Modifier.drawWithContent {
                val source = this
                layer.record { source.drawContent() }
                drawLayer(layer)
            }
            Box(Modifier.fillMaxSize().then(capture)) {
                background()
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).imePadding()) {
                    CompositionLocalProvider(LocalBottomBarHeight provides bottom) { content() }
                }
            }
            if (!ime) {
                val base = FluentTheme.colors.background.mica.base
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { heightPx = it.height }
                    // Keep taps in the gaps between buttons from hitting the list underneath.
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                    if (frost) {
                        Box(Modifier.matchParentSize().blur(settings.navBlur.dp).drawBehind {
                            drawRect(base)
                            translate(top = size.height - layer.size.height) { drawLayer(layer) }
                        })
                    }
                    // Paint behind the gesture handle, but inset only the interactive row.
                    Column(Modifier.fillMaxWidth().background(base.copy(alpha = settings.navOpacity / 100f))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                        Spacer(Modifier.fillMaxWidth().height(1.dp).background(FluentTheme.colors.stroke.card.defaultSolid))
                        BottomTabs(pagerState, highlight, ::select)
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(pager: PagerState, highlight: Animatable<Float, AnimationVector1D>?, select: (Int) -> Unit) {
    val tintedPage by remember(pager, highlight) {
        derivedStateOf { highlight?.value?.roundToInt() ?: pager.currentPage }
    }
    val colors = FluentTheme.colors
    val accent = colors.text.accent.primary
    Row(
        Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 8.dp, vertical = 4.dp)
            .drawBehind {
                // Read in the draw phase so scrolling does not recompose the tabs on every frame.
                val page = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, tabs.lastIndex.toFloat())
                val gap = 4.dp.toPx()
                val stride = (size.width + gap) / tabs.size
                fun left(position: Float) = stride * (if (layoutDirection == LayoutDirection.Rtl) tabs.lastIndex - position else position)
                val x = left(page)
                val fillX = left(highlight?.value ?: page)
                val width = stride - gap
                drawRoundRect(accent.copy(alpha = .10f), Offset(fillX, 0f), Size(width, size.height), CornerRadius(6.dp.toPx()))
                val mark = 24.dp.toPx()
                drawRoundRect(accent, Offset(x + (width - mark) / 2, 0f), Size(mark, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { page, (label, icon) ->
            val selected = tintedPage == page
            val ink = if (selected) accent else colors.text.text.secondary
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(6.dp))
                    .selectable(
                        selected = pager.currentPage == page,
                        interactionSource = null,
                        indication = null,
                        role = Role.Tab,
                        onClick = { select(page) },
                    )
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Image(icon, null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(ink))
                Text(stringResource(label), color = ink, fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

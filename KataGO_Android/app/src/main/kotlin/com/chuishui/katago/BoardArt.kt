/*
 * Original Android Bitmap/Canvas implementation for KataGO Android.
 *
 * The top-down board composition, radial-gradient stones, deterministic per-stone variation and clamshell
 * growth lines are adapted from Masame:
 *   https://github.com/Slymaster/masame (develop, ef3a6f5aab1f20a03201f678986d44d084911f60)
 *   Copyright (c) 2026 Sylvain Rey, MIT License.
 * Adapted files: src/board/BoardView.ts, src/board/noise.ts, src/board3d/logic.ts, src/board3d/stoneSets.ts,
 * src/board3d/sets/japonaise.ts and src/board3d/sets/japonaise.gl.ts.
 * Changes: replaced DOM Canvas/Three.js with Android Canvas pre-rendered sprites, layered software caches and
 * a shared geometry for touch input. No Three.js, fonts, HDRI or audio from Masame are bundled.
 * See THIRD_PARTY_NOTICES.md and assets/licenses/masame-MIT.txt.
 */
package com.chuishui.katago

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (Math.PI * 2.0).toFloat()
private const val SUN_X = 0.496f
private const val SUN_Y = 0.868f
private const val STONE_VARIANTS = 6
private const val PREPARED_WOOD_SIZE = 1280

/** Deterministic helpers adapted from Masame's src/board/noise.ts (MIT). */
internal object BoardNoise {
    fun hash(x: Int, y: Int, salt: Int): Float {
        var h = x * 374761393 + y * 668265263 + salt * (-2048144777)
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h.toLong() and 0xffffffffL).toFloat() / 4294967296f
    }
}

internal class BoardRng(seed: Int) {
    private var state = seed

    /** mulberry32, returning [0, 1). */
    fun next(): Float {
        state += 0x6D2B79F5
        var t = state
        t = (t xor (t ushr 15)) * (1 or t)
        t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
        return ((t xor (t ushr 14)).toLong() and 0xffffffffL).toFloat() / 4294967296f
    }
}

private fun rgb(r: Int, g: Int, b: Int): Int = Color.rgb(r, g, b)

private fun argb(alpha: Float, r: Int, g: Int, b: Int): Int =
    Color.argb((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt(), r, g, b)

private fun Paint.fill(): Paint = apply {
    style = Paint.Style.FILL
}

private fun Paint.stroke(): Paint = apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
}

/**
 * Loads the CC0 kaya diffuse texture once per process and rotates it so the fibres run player-to-player,
 * matching Masame's 3D top-face UV mapping and its Canvas2D grain direction.
 */
private object BoardArtAssets {
    private const val WOOD_ASSET = "board/kaya_diff.jpg"

    @Volatile
    private var kaya: Bitmap? = null

    fun kayaTexture(context: Context): Bitmap? {
        kaya?.let { if (!it.isRecycled) return it }
        synchronized(this) {
            kaya?.let { if (!it.isRecycled) return it }
            val source = try {
                context.applicationContext.assets.open(WOOD_ASSET).use { stream ->
                    BitmapFactory.decodeStream(
                        stream,
                        null,
                        BitmapFactory.Options().apply {
                            inScaled = false
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        },
                    )
                }
            } catch (e: Exception) {
                Log.w("BoardArt", "Kaya texture unavailable; using the procedural fallback", e)
                null
            } ?: return null

            val prepared = try {
                prepareRotatedSquare(source)
            } catch (e: Exception) {
                Log.w("BoardArt", "Could not prepare the kaya texture; using the procedural fallback", e)
                null
            }
            if (source !== prepared && !source.isRecycled) source.recycle()
            kaya = prepared
            return prepared
        }
    }

    /** Rotate 90 degrees (fibres vertical) and centre-crop the 2048x1732 source to a square. */
    private fun prepareRotatedSquare(source: Bitmap): Bitmap {
        val out = PREPARED_WOOD_SIZE
        val bitmap = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = out / source.height.toFloat()
        val cropY = -(scale * source.width - out) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.save()
        canvas.translate(out.toFloat(), cropY)
        canvas.rotate(90f)
        canvas.scale(scale, scale)
        canvas.drawBitmap(source, 0f, 0f, paint)
        canvas.restore()
        return bitmap
    }
}

/**
 * Renders the board through native Android Canvas bitmaps. Base wood/grid/labels, stone sprites and shadows
 * are cached by pixel size, while the small dynamic overlays are drawn on top. Safe to keep in a composable.
 */
class BoardArtRenderer(context: Context) : AutoCloseable {
    private val wood: Bitmap? = BoardArtAssets.kayaTexture(context)
    private var baseBitmap: Bitmap? = null
    private var baseKey: String = ""
    private var spriteSet: StoneSpriteSet? = null

    private data class StoneSpriteSet(
        val radiusPx: Int,
        val extent: Int,
        val shadow: Bitmap,
        val black: List<Bitmap>,
        val white: List<Bitmap>,
    )

    /**
     * Draws one complete board frame into [canvas]. Coordinates are in pixels; [density] only scales strokes,
     * text and texture detail. The canvas is not cleared, preserving the caller's background/personalization.
     */
    fun draw(
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        boardSize: Int,
        grid: List<Char>,
        lastMove: Int?,
        previewVertex: Int?,
        currentPlayer: Char,
        aiPlanVertex: Int?,
        tipVertices: List<Int>,
        moveNumbers: List<Int>? = null,
        searchCandidates: List<SearchCandidate> = emptyList(),
        motion: BoardMotionFrame? = null,
        focusVertex: Int? = null,
    ) {
        val side = min(widthPx, heightPx)
        if (side <= 1 || density <= 0f || boardSize < 2) return
        val g = BoardGeometry.create(side.toFloat(), density, boardSize)
        val base = ensureBase(g, density)
        val ox = (widthPx - side) / 2f
        val oy = (heightPx - side) / 2f

        canvas.save()
        canvas.translate(ox, oy)
        canvas.drawBitmap(base, 0f, 0f, null)
        val stones = ensureSprites(g.stoneRadius.roundToInt().coerceAtLeast(2))
        val placements = motion?.placementProgress ?: emptyMap()
        drawStoneLayer(canvas, g, grid, stones, placements)
        if (moveNumbers != null) drawMoveNumbers(canvas, g, grid, moveNumbers, placements)
        drawSearchCandidates(canvas, g, grid, stones, currentPlayer,
            if (searchCandidates.isEmpty()) emptyList() else motion?.candidates ?: searchCandidates.mapIndexed { index, candidate ->
                AnimatedSearchCandidate(candidate, 1f, if (index == 0) 1f else 0f)
            }, moveNumbers != null, motion?.pulse ?: 0f)
        drawDynamicOverlays(
            canvas = canvas,
            g = g,
            density = density,
            grid = grid,
            lastMove = lastMove,
            previewVertex = previewVertex,
            currentPlayer = currentPlayer,
            aiPlanVertex = if (searchCandidates.isEmpty()) aiPlanVertex else null,
            tipVertices = tipVertices.filter { tip -> searchCandidates.none { it.vertex == tip } },
            stones = stones,
            numberedStones = moveNumbers != null,
            placements = placements,
            focusVertex = focusVertex?.takeIf { searchCandidates.isEmpty() },
        )
        canvas.restore()
    }

    /** Renders the cropped "AI suggestion" thumbnail used inside chat bubbles. */
    fun renderCropped(
        px: Int,
        boardSize: Int,
        grid: List<Char>,
        topRow: Int,
        leftCol: Int,
        rows: Int,
        cols: Int,
        tipVertices: Set<Int>,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val density = 3f
        val bx = px * 0.036f
        val by = px * 0.032f
        val bw = px * 0.892f
        drawBoardBlock(canvas, bx, by, bw)

        val span = max(rows, cols)
        val cell = bw / (span + 0.85f)
        val gridW = (cols - 1) * cell
        val gridH = (rows - 1) * cell
        val originX = bx + bw / 2f - gridW / 2f
        val originY = by + bw / 2f - gridH / 2f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
            color = argb(0.86f, 43, 29, 14)
            strokeWidth = max(1.2f, density * 0.9f)
            strokeCap = Paint.Cap.SQUARE
        }
        for (r in 0 until rows) {
            val y = originY + r * cell
            canvas.drawLine(originX, y, originX + gridW, y, line)
        }
        for (c in 0 until cols) {
            val x = originX + c * cell
            canvas.drawLine(x, originY, x, originY + gridH, line)
        }

        val r = cell * 0.49f
        val stones = ensureSprites(r.roundToInt().coerceAtLeast(2))
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (rr in 0 until rows) {
            for (cc in 0 until cols) {
                val vertex = (topRow + rr) * boardSize + (leftCol + cc)
                val stone = grid.getOrNull(vertex)
                if (stone == 'B' || stone == 'W') {
                    canvas.drawBitmap(
                        stones.shadow,
                        originX + cc * cell - stones.extent,
                        originY + rr * cell - stones.extent,
                        shadow,
                    )
                }
            }
        }
        for (rr in 0 until rows) {
            for (cc in 0 until cols) {
                val vertex = (topRow + rr) * boardSize + (leftCol + cc)
                val stone = grid.getOrNull(vertex)
                if (stone == 'B' || stone == 'W') {
                    val black = stone == 'B'
                    val sprites = if (black) stones.black else stones.white
                    val variant = variantFor(leftCol + cc, topRow + rr, black)
                    canvas.drawBitmap(
                        sprites[variant],
                        originX + cc * cell - stones.extent,
                        originY + rr * cell - stones.extent,
                        shadow,
                    )
                }
            }
        }
        for (rr in 0 until rows) {
            for (cc in 0 until cols) {
                val vertex = (topRow + rr) * boardSize + (leftCol + cc)
                if (vertex in tipVertices) {
                    drawTipMarker(canvas, originX + cc * cell, originY + rr * cell, r, cell, density)
                }
            }
        }
        return bitmap
    }

    override fun close() = release()

    fun release() {
        // Do not recycle here: a RenderNode from the last Compose frame can still hold a reference until it is
        // replaced. Dropping the references lets GC reclaim the native pixels without a use-after-recycle risk.
        baseBitmap = null
        baseKey = ""
        spriteSet = null
    }

    /* ---------- cached board base ---------- */

    private fun ensureBase(g: BoardGeometry, density: Float): Bitmap {
        val key = "${g.n}|${g.viewportSize}|${g.boardLeft}|${g.boardSize}|${g.cell}|${g.labelFontPx}|$density"
        if (key == baseKey) baseBitmap?.let { if (!it.isRecycled) return it }
        val side = g.viewportSize.roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawBoardBlock(
            canvas = canvas,
            bx = g.boardLeft,
            by = g.boardTop,
            bw = g.boardSize,
        )
        drawGridAndCoordinates(canvas, g, density)
        baseBitmap = bitmap
        baseKey = key
        return bitmap
    }

    /**
     * Flat wood surface and warm light, without extruded sides, bevel strips or a drop shadow.
     * Adapted from Masame's drawBoard()/boardPath() (MIT).
     */
    private fun drawBoardBlock(
        canvas: Canvas,
        bx: Float,
        by: Float,
        bw: Float,
    ) {
        // Top face: the CC0 kaya diffuse, rotated upright and scaled to the board.
        val top = RectF(bx, by, bx + bw, by + bw)
        val texture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val woodBitmap = wood
        if (woodBitmap != null && !woodBitmap.isRecycled) {
            // drawBitmap scales the whole prepared square directly; no shader clamping at the right edge.
            texture.isFilterBitmap = true
            canvas.drawBitmap(
                woodBitmap,
                Rect(0, 0, woodBitmap.width, woodBitmap.height),
                top,
                texture,
            )
        } else {
            // Readable golden fallback if the asset is missing.
            texture.shader = LinearGradient(
                bx, by, bx + bw, by + bw,
                intArrayOf(rgb(224, 180, 110), rgb(202, 151, 78), rgb(184, 128, 61)),
                floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(top, texture)
        }

        // Warm afternoon light from the upper left.
        val light = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        light.shader = RadialGradient(
            bx + bw * 0.15f, by + bw * 0.10f, bw * 1.25f,
            intArrayOf(argb(0.16f, 255, 236, 196), argb(0.10f, 90, 50, 10)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(top, light)
    }

    /** Ink grid, star points and four-side coordinates, following Masame BoardView.drawGrid()/geom(). */
    private fun drawGridAndCoordinates(canvas: Canvas, g: BoardGeometry, density: Float) {
        val ink = argb(0.86f, 43, 29, 14)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
            color = ink
            strokeWidth = max(1f, density * 0.9f)
            strokeCap = Paint.Cap.BUTT
        }
        for (i in 1 until g.n - 1) {
            canvas.drawLine(g.x(i), g.gridTop, g.x(i), g.gridBottom, line)
            canvas.drawLine(g.gridLeft, g.y(i), g.gridRight, g.y(i), line)
        }
        line.strokeWidth = max(1.4f, density * 1.55f)
        line.strokeCap = Paint.Cap.SQUARE
        canvas.drawRect(RectF(g.gridLeft, g.gridTop, g.gridRight, g.gridBottom), line)

        val star = Paint(Paint.ANTI_ALIAS_FLAG).fill().apply { color = ink }
        val starRadius = min(g.cell * 0.085f, density * 3.6f)
        for ((row, col) in starPoints(g.n)) {
            canvas.drawCircle(g.x(col), g.y(row), starRadius, star)
        }

        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argb(0.62f, 58, 36, 14)
            textSize = g.labelFontPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val metrics = label.fontMetrics
        val baselineShift = -(metrics.ascent + metrics.descent) / 2f
        val dy = g.labelFontPx * 0.06f
        for (i in 0 until g.n) {
            val column = columnLabel(i)
            val row = (g.n - i).toString()
            canvas.drawText(column, g.x(i), g.gridTop - g.labelOffset + dy + baselineShift, label)
            canvas.drawText(column, g.x(i), g.gridBottom + g.labelOffset + dy + baselineShift, label)
            canvas.drawText(row, g.gridLeft - g.labelOffset, g.y(i) + baselineShift, label)
            canvas.drawText(row, g.gridRight + g.labelOffset, g.y(i) + baselineShift, label)
        }
    }

    /* ---------- pre-rendered stones ---------- */

    private fun variantFor(col: Int, row: Int, black: Boolean): Int {
        val salt = if (black) 11 else 23
        return (BoardNoise.hash(col, row, salt) * STONE_VARIANTS).toInt().coerceIn(0, STONE_VARIANTS - 1)
    }

    private fun ensureSprites(radiusPx: Int): StoneSpriteSet {
        val wanted = radiusPx.coerceAtLeast(2)
        spriteSet?.let { if (it.radiusPx == wanted) return it }
        val r = wanted.toFloat()
        val extent = ceil(r * 2f).toInt().coerceAtLeast(6)
        val size = extent * 2
        val shadow = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawContactShadow(Canvas(shadow), extent.toFloat(), extent.toFloat(), r)
        val black = (0 until STONE_VARIANTS).map { variant ->
            makeStoneSprite(size, extent, r, true, 101 + variant * 37)
        }
        val white = (0 until STONE_VARIANTS).map { variant ->
            makeStoneSprite(size, extent, r, false, 601 + variant * 53)
        }
        return StoneSpriteSet(wanted, extent, shadow, black, white).also { spriteSet = it }
    }

    /** Two soft radial passes: broad cast shadow down-right plus tight contact occlusion. */
    private fun drawContactShadow(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        val sx = cx + r * 0.26f * 1.4f * SUN_X
        val sy = cy + r * 0.26f * 1.4f * SUN_Y
        paint.shader = RadialGradient(
            sx, sy, r * 1.57f,
            intArrayOf(argb(0.44f, 48, 26, 6), argb(0f, 48, 26, 6)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sx, sy, r * 1.57f, paint)

        val tx = cx + r * 0.07f
        val ty = cy + r * 0.10f
        paint.shader = RadialGradient(
            tx, ty, r * 1.13f,
            intArrayOf(argb(0.24f, 34, 18, 5), argb(0f, 34, 18, 5)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(tx, ty, r * 1.13f, paint)
    }

    /**
     * A top-down biconvex stone. Colours, focus, highlight and shell growth lines come from Masame's
     * Japanese set; the extra bottom-right rim shade and small slate specular make the lens read as volume.
     */
    private fun makeStoneSprite(
        size: Int,
        extent: Int,
        r: Float,
        black: Boolean,
        seed: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = extent.toFloat()
        val cy = extent.toFloat()
        val rng = BoardRng(seed)
        val angle: Float
        val tone: Float
        if (black) {
            tone = (rng.next() - 0.5f) * 9f
            angle = rng.next() * TAU
        } else {
            angle = rng.next() * TAU
            tone = (rng.next() - 0.5f) * 6f
        }

        val stops = if (black) {
            arrayOf(
                intArrayOf(92, 92, 98),
                intArrayOf(54, 54, 59),
                intArrayOf(24, 24, 27),
                intArrayOf(13, 13, 15),
            )
        } else {
            arrayOf(
                intArrayOf(255, 254, 249),
                intArrayOf(246, 241, 230),
                intArrayOf(229, 221, 205),
                intArrayOf(212, 202, 184),
            )
        }
        val colors = IntArray(stops.size) { i ->
            val applyTone = !black || i < stops.lastIndex
            val j = if (applyTone) tone else 0f
            rgb(
                (stops[i][0] + j).roundToInt().coerceIn(0, 255),
                (stops[i][1] + j).roundToInt().coerceIn(0, 255),
                (stops[i][2] + j).roundToInt().coerceIn(0, 255),
            )
        }
        val positions = if (black) {
            floatArrayOf(0f, 0.32f, 0.78f, 1f)
        } else {
            floatArrayOf(0f, 0.55f, 0.88f, 1f)
        }
        val focusX = if (black) -0.38f else -0.30f
        val focusY = if (black) -0.42f else -0.36f
        val focusDistance = sqrt(focusX * focusX + focusY * focusY)
        val body = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).fill()
        body.shader = RadialGradient(
            cx + focusX * r, cy + focusY * r, r * (1f + focusDistance),
            colors, positions, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, body)

        if (!black) {
            // Hyuga clamshell growth lines: concentric arcs around a far centre, clipped to the stone.
            val clip = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            drawShellGrowth(canvas, cx, cy, r, angle, rng)
            canvas.restore()
        }

        val rim = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        if (black) {
            // Darker outer lens edge, kept a little softer on the lit side by the off-centre body gradient.
            rim.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(argb(0f, 8, 8, 10), argb(0.42f, 8, 8, 10)),
                floatArrayOf(0.68f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, rim)
            // Warm kaya bounce on the lower-right girdle.
            rim.shader = LinearGradient(
                cx - r * 0.2f, cy - r * 0.2f, cx + r * 0.70f, cy + r * 0.80f,
                intArrayOf(argb(0f, 255, 220, 170), argb(0f, 255, 220, 170), argb(0.11f, 255, 215, 160)),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, rim)
        } else {
            // A darker warm rim and a little translucency at the thin shell edge.
            rim.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(argb(0f, 136, 108, 72), argb(0.20f, 136, 108, 72)),
                floatArrayOf(0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, rim)
            rim.shader = LinearGradient(
                cx - r * 0.25f, cy - r * 0.25f, cx + r * 0.70f, cy + r * 0.80f,
                intArrayOf(argb(0f, 70, 45, 25), argb(0f, 70, 45, 25), argb(0.20f, 70, 45, 25)),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r, rim)
        }

        // Specular: subdued softbox on slate, brighter pearly highlight on clamshell.
        val hx = if (black) -0.36f else -0.34f
        val hy = if (black) -0.42f else -0.40f
        val hr = if (black) 0.50f else 0.42f
        val ha = if (black) 0.17f else 0.55f
        val highlight = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        highlight.shader = RadialGradient(
            cx + hx * r, cy + hy * r, r * hr,
            intArrayOf(argb(ha, 255, 250, 240), argb(0f, 255, 250, 240)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, highlight)
        if (black) {
            val sharp = Paint(Paint.ANTI_ALIAS_FLAG).fill()
            sharp.color = argb(0.22f, 255, 248, 235)
            canvas.drawCircle(cx - r * 0.36f, cy - r * 0.44f, r * 0.09f, sharp)
        } else {
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
                color = argb(0.34f, 120, 96, 62)
                strokeWidth = max(1.2f, r * 0.028f)
                strokeCap = Paint.Cap.BUTT
            }
            canvas.drawCircle(cx, cy, r - edge.strokeWidth * 0.25f, edge)
        }
        return bitmap
    }

    /** Port of BoardView.mark('growth') from Masame (MIT), using the same deterministic stroke recipe. */
    private fun drawShellGrowth(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        angle: Float,
        rng: BoardRng,
    ) {
        val far = r * 3.4f
        val ccx = cx + cos(angle) * far
        val ccy = cy + sin(angle) * far
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).stroke()
        paint.strokeCap = Paint.Cap.BUTT
        var radius = far - r * 1.1f
        while (radius < far + r * 1.1f) {
            if (rng.next() < 0.3f) {
                paint.color = argb(0.07f + rng.next() * 0.05f, 140, 128, 110)
                paint.strokeWidth = r * (0.05f + rng.next() * 0.04f)
                canvas.drawCircle(ccx, ccy, radius, paint)
                radius += r * (0.10f + rng.next() * 0.08f)
            } else {
                paint.color = argb(0.025f + rng.next() * 0.055f, 150, 126, 92)
                paint.strokeWidth = r * (0.012f + rng.next() * 0.03f)
                canvas.drawCircle(ccx, ccy, radius, paint)
                radius += r * (0.045f + rng.next() * 0.09f)
            }
        }
    }

    private fun drawStoneLayer(
        canvas: Canvas,
        g: BoardGeometry,
        grid: List<Char>,
        stones: StoneSpriteSet,
        placements: Map<Int, Float> = emptyMap(),
    ) {
        val n = g.n
        val extent = stones.extent
        val pixels = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        // Every shadow first, so a later shadow never darkens a neighbouring stone.
        for (idx in 0 until n * n) {
            val v = grid.getOrNull(idx) ?: continue
            if (v != 'B' && v != 'W') continue
            withPlacement(canvas, g, idx, placements) {
                canvas.drawBitmap(stones.shadow, g.x(idx % n) - extent, g.y(idx / n) - extent, pixels)
            }
        }
        for (idx in 0 until n * n) {
            val v = grid.getOrNull(idx) ?: continue
            if (v != 'B' && v != 'W') continue
            val black = v == 'B'
            val sprites = if (black) stones.black else stones.white
            val variant = variantFor(idx % n, idx / n, black)
            withPlacement(canvas, g, idx, placements) {
                canvas.drawBitmap(sprites[variant], g.x(idx % n) - extent, g.y(idx / n) - extent, pixels)
            }
        }
    }

    /**
     * A short drop and fade into place; numbers, last-move ring and stone use the identical transform.
     * It deliberately never scales, so neither stones nor the board appear to stretch while settling.
     */
    private inline fun withPlacement(
        canvas: Canvas, g: BoardGeometry, vertex: Int, placements: Map<Int, Float>, draw: () -> Unit,
    ) {
        val p = placements[vertex]?.coerceIn(0f, 1f) ?: 1f
        if (p >= 1f) { draw(); return }
        val x = g.x(vertex % g.n)
        val y = g.y(vertex / g.n)
        val save = canvas.save()
        canvas.translate(0f, -g.cell * 0.24f * (1f - p) * (1f - p))
        canvas.saveLayerAlpha(RectF(x - g.cell * 2f, y - g.cell * 2f, x + g.cell * 2f, y + g.cell * 2f),
            ((0.4f + 0.6f * p) * 255).toInt())
        draw()
        canvas.restoreToCount(save)
    }

    /* ---------- live overlays ---------- */

    /**
     * Move numbers on the current stones (passes included). Digit count controls the type size so even
     * three-digit endgame numbers stay inside a 19x19 phone stone; the last-move ring moves outward
     * to the girdle when numbers are on.
     */
    private fun drawMoveNumbers(
        canvas: Canvas,
        g: BoardGeometry,
        grid: List<Char>,
        moveNumbers: List<Int>,
        placements: Map<Int, Float> = emptyMap(),
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val r = g.stoneRadius
        for (idx in 0 until g.n * g.n) {
            val stone = grid.getOrNull(idx) ?: continue
            if (stone != 'B' && stone != 'W') continue
            val number = moveNumbers.getOrNull(idx) ?: 0
            if (number <= 0) continue
            val label = number.toString()
            paint.textSize = r * when {
                label.length == 1 -> 1.05f
                label.length == 2 -> 0.90f
                label.length == 3 -> 0.72f
                else -> 0.58f
            }
            paint.color = if (stone == 'B') {
                argb(0.94f, 248, 243, 232)
            } else {
                argb(0.90f, 30, 26, 22)
            }
            val metrics = paint.fontMetrics
            val baseline = g.y(idx / g.n) - (metrics.ascent + metrics.descent) / 2f
            withPlacement(canvas, g, idx, placements) {
                canvas.drawText(label, g.x(idx % g.n), baseline, paint)
            }
        }
    }

    private fun drawDynamicOverlays(
        canvas: Canvas,
        g: BoardGeometry,
        density: Float,
        grid: List<Char>,
        lastMove: Int?,
        previewVertex: Int?,
        currentPlayer: Char,
        aiPlanVertex: Int?,
        tipVertices: List<Int>,
        stones: StoneSpriteSet,
        numberedStones: Boolean,
        placements: Map<Int, Float> = emptyMap(),
        focusVertex: Int? = null,
    ) {
        val n = g.n
        val r = stones.radiusPx.toFloat()
        val extent = stones.extent
        val pixels = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        // Tap-to-confirm ghost stone: same material as the real stone, translucent and lightly ringed.
        if (previewVertex != null && previewVertex in 0 until n * n && grid.getOrNull(previewVertex) == ' ') {
            val black = currentPlayer == 'B'
            val sprites = if (black) stones.black else stones.white
            val cx = g.x(previewVertex % n)
            val cy = g.y(previewVertex / n)
            val ghost = Paint(pixels).apply { alpha = if (black) 132 else 145 }
            val variant = variantFor(previewVertex % n, previewVertex / n, black)
            canvas.drawBitmap(sprites[variant], cx - extent, cy - extent, ghost)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
                color = argb(0.50f, 58, 36, 14)
                strokeWidth = max(1.2f, density)
                strokeCap = Paint.Cap.BUTT
            }
            canvas.drawCircle(cx, cy, r * 0.985f, ring)
        }

        // Last-move ring, adapted from BoardView.lastRing()/Board3D.markerGeo().
        if (lastMove != null && lastMove in 0 until n * n) {
            val stone = grid.getOrNull(lastMove)
            if (stone == 'B' || stone == 'W') {
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
                    color = if (stone == 'B') argb(0.92f, 238, 230, 214) else argb(0.85f, 26, 26, 29)
                    strokeWidth = max(1.5f * density, r * 0.085f)
                    strokeCap = Paint.Cap.ROUND
                }
                val ringRadius = if (numberedStones) r * 0.78f else r * 0.40f
                withPlacement(canvas, g, lastMove, placements) {
                    canvas.drawCircle(g.x(lastMove % n), g.y(lastMove / n), ringRadius, ring)
                }
            }
        }

        // KataGo's planned move: translucent green halo + ring, only on an empty point.
        if (aiPlanVertex != null && aiPlanVertex in 0 until n * n && grid.getOrNull(aiPlanVertex) == ' ') {
            drawPlanMarker(canvas, g.x(aiPlanVertex % n), g.y(aiPlanVertex / n), g.stoneRadius, g.cell)
        }

        // Coach tips: green disc/ring with a white centre, drawn only on empty points like the existing BoardView.
        val tipSet = tipVertices.toHashSet()
        for (vertex in tipSet) {
            if (vertex !in 0 until n * n || grid.getOrNull(vertex) != ' ') continue
            drawTipMarker(canvas, g.x(vertex % n), g.y(vertex / n), g.stoneRadius, g.cell, density)
        }

        // Focus study: an amber target on the empty intersection receiving extra playouts.
        if (focusVertex != null && focusVertex in 0 until n * n && grid.getOrNull(focusVertex) == ' ') {
            drawFocusMarker(canvas, g.x(focusVertex % n), g.y(focusVertex / n), g.stoneRadius, g.cell, density)
        }
    }

    /** Search ghosts are not played stones; a coloured rim distinguishes them from the position. */
    private fun drawSearchCandidates(
        canvas: Canvas, g: BoardGeometry, grid: List<Char>, stones: StoneSpriteSet,
        player: Char, candidates: List<AnimatedSearchCandidate>, showNumbers: Boolean, pulse: Float,
    ) {
        val black = player == 'B'
        val sprites = if (black) stones.black else stones.white
        val pixels = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply { strokeWidth = g.cell * 0.055f }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = if (black) Color.WHITE else rgb(25, 30, 25)
        }
        for (animated in candidates) {
            val candidate = animated.candidate
            val opacity = animated.opacity.coerceIn(0f, 1f)
            val emphasis = animated.emphasis.coerceIn(0f, 1f)
            val v = candidate.vertex
            if (v !in grid.indices || grid[v] != ' ') continue
            val x = g.x(v % g.n)
            val y = g.y(v / g.n)
            val save = canvas.save()
            val scale = 0.90f + 0.10f * opacity
            canvas.scale(scale, scale, x, y)
            pixels.alpha = ((150 + candidate.probability.coerceIn(0f, 1f) * 80) * opacity).toInt()
            canvas.drawBitmap(sprites[variantFor(v % g.n, v / g.n, black)],
                x - stones.extent, y - stones.extent, pixels)
            rim.color = rgb((58 - 31 * emphasis).toInt(), (145 + 25 * emphasis).toInt(), (195 - 84 * emphasis).toInt())
            rim.alpha = (255 * opacity * (1f - 0.2f * emphasis * pulse)).toInt()
            rim.strokeWidth = g.cell * (0.055f + 0.025f * emphasis * pulse)
            canvas.drawCircle(x, y, g.stoneRadius * (0.94f + 0.025f * emphasis * pulse), rim)
            if (showNumbers) {
                val pct = candidate.probability * 100f
                val label = if (pct > 0f && pct < 0.1f) "<0.1%" else
                    String.format(java.util.Locale.ROOT, "%.1f%%", pct)
                text.textSize = g.stoneRadius * 0.66f
                val width = text.measureText(label)
                if (width > g.stoneRadius * 1.65f) text.textSize *= g.stoneRadius * 1.65f / width
                val metrics = text.fontMetrics
                text.alpha = (255 * opacity).toInt()
                canvas.drawText(label, x, y - (metrics.ascent + metrics.descent) / 2f, text)
            }
            canvas.restoreToCount(save)
        }
    }

    private fun drawPlanMarker(canvas: Canvas, cx: Float, cy: Float, r: Float, cell: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        fill.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(argb(0.40f, 46, 139, 87), argb(0.13f, 46, 139, 87)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, fill)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
            color = argb(0.94f, 46, 139, 87)
            strokeWidth = cell * 0.07f
        }
        canvas.drawCircle(cx, cy, r * 0.72f, ring)
    }

    private fun drawTipMarker(canvas: Canvas, cx: Float, cy: Float, r: Float, cell: Float, density: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        fill.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(argb(0.44f, 46, 139, 87), argb(0.28f, 46, 139, 87)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, fill)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
            color = argb(0.95f, 46, 139, 87)
            strokeWidth = max(density, cell * 0.068f)
        }
        canvas.drawCircle(cx, cy, r * 0.72f, ring)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).fill().apply { color = Color.WHITE }
        canvas.drawCircle(cx, cy, r * 0.15f, dot)
    }

    /** Amber halo + target ring/dot distinguish focused extra search from green AI tips and blue search ghosts. */
    private fun drawFocusMarker(canvas: Canvas, cx: Float, cy: Float, r: Float, cell: Float, density: Float) {
        val amber = intArrayOf(236, 148, 34)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).fill()
        fill.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(argb(0.42f, amber[0], amber[1], amber[2]), argb(0.12f, amber[0], amber[1], amber[2])),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, fill)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).stroke().apply {
            color = argb(0.98f, amber[0], amber[1], amber[2])
            strokeWidth = max(1.6f * density, cell * 0.075f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(cx, cy, r * 0.72f, ring)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).fill().apply { color = argb(0.98f, 255, 196, 92) }
        canvas.drawCircle(cx, cy, r * 0.17f, dot)
    }
}

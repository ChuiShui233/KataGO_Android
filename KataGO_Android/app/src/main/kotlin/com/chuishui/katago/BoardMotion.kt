package com.chuishui.katago

import kotlin.math.cos

data class AnimatedSearchCandidate(
    val candidate: SearchCandidate,
    val opacity: Float,
    val emphasis: Float,
)

data class BoardMotionFrame(
    val placementProgress: Map<Int, Float>,
    val candidates: List<AnimatedSearchCandidate>,
    val pulse: Float,
    val needsFrame: Boolean,
)

/** Pure animation state. Supply monotonic milliseconds from the caller's frame clock. */
class BoardMotion {
    companion object {
        /** Duration of the drop-and-settle animation for one placed stone. */
        const val PLACEMENT_DURATION_MS = 260L

        /**
         * Delay before announcing a human placement to the engine. The whole animation is allowed to
         * finish first so the engine search can never compete with its frames. Turning animations off
         * removes the wait entirely.
         */
        fun moveHandoffDelayMs(animationsEnabled: Boolean): Long =
            if (animationsEnabled) PLACEMENT_DURATION_MS else 0L
    }

    private data class Tween(val from: Float, val to: Float, val start: Long) {
        fun value(now: Long): Float {
            val t = ((now - start).coerceAtLeast(0L) / 160f).coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            return (from + (to - from) * eased).coerceIn(0f, 1f)
        }

        // Keeping the original clock for an unchanged target lets frequent analysis
        // batches finish a tween instead of asymptotically restarting it forever.
        fun target(next: Float, now: Long): Tween =
            if (next == to) this else Tween(value(now), next, now)
    }

    private data class Entry(
        val candidate: SearchCandidate,
        val opacity: Tween,
        val emphasis: Tween,
    )

    private var previousGrid: List<Char>? = null
    private var previousMoveCount = 0
    private var previousPlayer: Char? = null
    private var placementVertex: Int? = null
    private var placementStart = 0L
    private var entries = linkedMapOf<Int, Entry>()
    private var currentVertices: List<Int> = emptyList()
    private var pulseStart = 0L

    fun update(
        grid: List<Char>,
        moveCount: Int,
        candidates: List<SearchCandidate>,
        player: Char,
        nowMillis: Long,
    ) {
        val oldGrid = previousGrid
        val gridChanged = oldGrid != grid
        val positionChanged = gridChanged || previousPlayer != player || moveCount != previousMoveCount

        if (oldGrid == null || gridChanged || moveCount != previousMoveCount) {
            placementVertex = null
            if (oldGrid != null && oldGrid.size == grid.size &&
                moveCount.toLong() == previousMoveCount.toLong() + 1L
            ) {
                val added = grid.indices.filter { oldGrid[it] == ' ' && grid[it] != ' ' }
                // Captures may remove stones, but a normal move adds exactly one.
                val recolored = grid.indices.any {
                    oldGrid[it] != ' ' && grid[it] != ' ' && oldGrid[it] != grid[it]
                }
                if (added.size == 1 && !recolored) {
                    placementVertex = added.single()
                    placementStart = nowMillis
                }
            }
        }

        if (positionChanged || candidates.isEmpty()) {
            entries.clear()
            currentVertices = emptyList()
        }
        if (candidates.isNotEmpty()) {
            if (currentVertices.isEmpty()) pulseStart = nowMillis
            val next = linkedMapOf<Int, Entry>()
            // Vertex is the stable identity; defensive duplicate handling keeps first rank.
            for (candidate in candidates.distinctBy { it.vertex }) {
                val emphasis = if (next.isEmpty()) 1f else 0f
                val old = entries[candidate.vertex]
                next[candidate.vertex] = Entry(
                    candidate,
                    old?.opacity?.target(1f, nowMillis) ?: Tween(0f, 1f, nowMillis),
                    old?.emphasis?.target(emphasis, nowMillis) ?: Tween(0f, emphasis, nowMillis),
                )
            }
            currentVertices = next.keys.toList()
            for ((vertex, old) in entries) {
                if (vertex !in next && old.opacity.value(nowMillis) > 0f) {
                    next[vertex] = old.copy(
                        opacity = old.opacity.target(0f, nowMillis),
                        emphasis = old.emphasis.target(0f, nowMillis),
                    )
                }
            }
            entries = next
        }

        // Copy mutable board input so in-place board mutations are still detectable.
        previousGrid = grid.toList()
        previousMoveCount = moveCount
        previousPlayer = player
    }

    fun frame(nowMillis: Long): BoardMotionFrame {
        val placement = linkedMapOf<Int, Float>()
        placementVertex?.let { vertex ->
            val progress = ((nowMillis - placementStart).coerceAtLeast(0L) / PLACEMENT_DURATION_MS.toFloat())
                .coerceIn(0f, 1f)
            // Completed stones use the renderer's default fully-placed appearance.
            if (progress < 1f) placement[vertex] = progress
        }
        val animated = entries.mapNotNull { (vertex, entry) ->
            val opacity = entry.opacity.value(nowMillis)
            if (vertex !in currentVertices && opacity <= 0f) null
            else AnimatedSearchCandidate(entry.candidate, opacity, entry.emphasis.value(nowMillis))
        }
        val pulse = if (currentVertices.isEmpty()) 0f else {
            val phase = (nowMillis - pulseStart).coerceAtLeast(0L) % 1200L
            ((1.0 - cos(phase * (2.0 * Math.PI / 1200.0))) * 0.5).toFloat()
        }
        return BoardMotionFrame(placement, animated, pulse, placement.isNotEmpty() || animated.isNotEmpty())
    }
}

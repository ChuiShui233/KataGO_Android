package com.chuishui.katago.save

/**
 * Pure rules for automatic recovery checkpoints.
 *
 * The interval is measured in accepted moves (plies, including passes) since the
 * previous checkpoint. The default of one move keeps the original behaviour of
 * saving after every accepted position.
 */
object AutoSavePolicy {
    /** SharedPreferences key inside the "katago" preferences file. */
    const val PREF_AUTO_SAVE_INTERVAL = "auto_save_interval"
    const val DEFAULT_INTERVAL_MOVES = 1
    const val MIN_INTERVAL_MOVES = 1
    const val MAX_INTERVAL_MOVES = 20

    /** Clamps a saved preference or user input into the supported range. */
    fun normalizeInterval(value: Int): Int = value.coerceIn(MIN_INTERVAL_MOVES, MAX_INTERVAL_MOVES)

    /**
     * Whether a checkpoint should be written when the board holds [moveCount] moves.
     *
     * [lastCheckpointMoves] is the move count of the most recent checkpoint (or the
     * position the game started from). A regular checkpoint becomes due once at
     * least [intervalMoves] new moves have been accepted. Undoing back past that
     * checkpoint makes a fresh snapshot due immediately, so a recovery point never
     * keeps moves the player has taken back.
     */
    fun isAutoSaveDue(moveCount: Int, lastCheckpointMoves: Int, intervalMoves: Int): Boolean {
        if (moveCount <= 0) return false
        val step = normalizeInterval(intervalMoves)
        return moveCount < lastCheckpointMoves || moveCount - lastCheckpointMoves >= step
    }
}

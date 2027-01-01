package com.chuishui.katago.config

import android.content.Context
import android.net.Uri

data class PersonalizationSettings(
    val backgroundUri: String = "",
    val overlayAlpha: Float = 0.55f,
    val boardAlpha: Float = 1f,
    val blurRadius: Float = 0f,
    val navOpacity: Int = 78,
    val navBlur: Int = 16,
    /** Outer spacing kept around the game board, in dp. */
    val boardSpacing: Float = DEFAULT_BOARD_SPACING,
) {
    val hasBackground: Boolean get() = backgroundUri.isNotEmpty()

    fun save(context: Context) {
        context.getSharedPreferences("katago", Context.MODE_PRIVATE).edit()
            .putString("personalization_bg_uri", backgroundUri)
            .putFloat("personalization_overlay_alpha", overlayAlpha)
            .putFloat("personalization_board_alpha", boardAlpha)
            .putFloat("personalization_blur_radius", blurRadius)
            .putInt("nav_opacity", navOpacity.coerceIn(0, 100))
            .putInt("nav_blur", navBlur.coerceIn(0, 32))
            .putFloat("personalization_board_spacing", normalizeBoardSpacing(boardSpacing))
            .apply()
    }

    companion object {
        const val DEFAULT_BOARD_SPACING = 8f
        const val MIN_BOARD_SPACING = 0f
        const val MAX_BOARD_SPACING = 32f

        fun normalizeBoardSpacing(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_BOARD_SPACING, MAX_BOARD_SPACING) else DEFAULT_BOARD_SPACING

        fun load(context: Context): PersonalizationSettings {
            val prefs = context.getSharedPreferences("katago", Context.MODE_PRIVATE)
            return PersonalizationSettings(
                backgroundUri = prefs.getString("personalization_bg_uri", "") ?: "",
                overlayAlpha = prefs.getFloat("personalization_overlay_alpha", 0.55f),
                boardAlpha = prefs.getFloat("personalization_board_alpha", 1f),
                blurRadius = prefs.getFloat("personalization_blur_radius", 0f),
                navOpacity = prefs.getInt("nav_opacity", 78).coerceIn(0, 100),
                navBlur = prefs.getInt("nav_blur", 16).coerceIn(0, 32),
                boardSpacing = normalizeBoardSpacing(
                    prefs.getFloat("personalization_board_spacing", DEFAULT_BOARD_SPACING)
                ),
            )
        }
    }
}

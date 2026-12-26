package com.chuishui.katago.config

import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalizationSettingsTest {
    @Test fun boardSpacingDefaultsToTheOriginalPortraitPadding() {
        assertEquals(8f, PersonalizationSettings.DEFAULT_BOARD_SPACING)
        assertEquals(8f, PersonalizationSettings().boardSpacing)
    }

    @Test fun boardSpacingIsClampedToTheSliderRange() {
        assertEquals(0f, PersonalizationSettings.normalizeBoardSpacing(-4f))
        assertEquals(0f, PersonalizationSettings.normalizeBoardSpacing(0f))
        assertEquals(12f, PersonalizationSettings.normalizeBoardSpacing(12f))
        assertEquals(32f, PersonalizationSettings.normalizeBoardSpacing(32f))
        assertEquals(32f, PersonalizationSettings.normalizeBoardSpacing(120f))
    }

    @Test fun invalidBoardSpacingFallsBackToTheDefault() {
        assertEquals(8f, PersonalizationSettings.normalizeBoardSpacing(Float.NaN))
        assertEquals(8f, PersonalizationSettings.normalizeBoardSpacing(Float.POSITIVE_INFINITY))
    }
}

package com.chuishui.katago.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuFp16SettingTest {
    @Test
    fun enabledForcesOpenClFp16InGeneratedConfig() {
        assertEquals(listOf("openclUseFP16 = true"), GpuFp16Setting.configOverrides(enabled = true))
    }

    @Test
    fun disabledWritesNothingSoAutoTuningAndDefaultFp16StayUnchanged() {
        assertTrue(GpuFp16Setting.configOverrides(enabled = false).isEmpty())
    }

    @Test
    fun preferenceAndConfigKeysAreStable() {
        assertEquals("force_gpu_fp16", GpuFp16Setting.PREF_KEY)
        assertEquals("openclUseFP16", GpuFp16Setting.CONFIG_KEY)
    }
}

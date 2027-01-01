package com.chuishui.katago.config

/**
 * Experimental engine option: force FP16 compute on the OpenCL GPU backend.
 *
 * When enabled, the gtp.cfg generated for the next game pins KataGo's `openclUseFP16` option to
 * `true`, so capable GPUs use FP16 even when auto-tuning would have kept FP32. When disabled the
 * key is omitted entirely, leaving KataGo's default `auto` behaviour and the tuned FP16 settings
 * untouched. This only changes the generated config; the OpenCL tuning files are never edited.
 */
object GpuFp16Setting {
    const val PREF_KEY = "force_gpu_fp16"
    const val CONFIG_KEY = "openclUseFP16"

    /** Lines appended to the generated gtp.cfg overrides for [enabled]. */
    fun configOverrides(enabled: Boolean): List<String> =
        if (enabled) listOf("$CONFIG_KEY = true") else emptyList()

    fun load(prefs: android.content.SharedPreferences): Boolean =
        prefs.getBoolean(PREF_KEY, false)
}

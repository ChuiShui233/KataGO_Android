package com.chuishui.katago

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/** Preloaded stone impacts. Loading failure is silent and never delays a move. */
class StoneSoundPlayer(context: Context) : AutoCloseable {
    private var pool: SoundPool? = null
    private val sequence = StoneSoundSequence()
    @Volatile private var released = false

    init {
        try {
            val soundPool = SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
                .build()
            pool = soundPool
            soundPool.setOnLoadCompleteListener { _, id, status ->
                if (!released && status == 0) sequence.loaded(id)
            }
            for (resource in intArrayOf(R.raw.stone_place, R.raw.stone_place_2, R.raw.stone_place_3,
                R.raw.stone_place_4, R.raw.stone_place_5, R.raw.stone_place_6)) {
                runCatching { soundPool.load(context.applicationContext, resource, 1) }
            }
        } catch (_: RuntimeException) {
            close()
        }
    }

    fun play() {
        if (released) return
        // Never queue an unloaded sound: a delayed callback must not sound after a different move.
        val impact = sequence.next() ?: return
        runCatching { pool?.play(impact.id, impact.volume, impact.volume, 1, 0, impact.rate) }
    }

    fun pause() {
        runCatching { pool?.autoPause() }
    }

    override fun close() {
        released = true
        val old = pool
        pool = null
        runCatching { old?.setOnLoadCompleteListener(null) }
        runCatching { old?.release() }
    }
}

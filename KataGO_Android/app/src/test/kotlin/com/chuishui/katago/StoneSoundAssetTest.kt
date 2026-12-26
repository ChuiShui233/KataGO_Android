package com.chuishui.katago

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoneSoundAssetTest {
    @Test fun impactIsShortMonoPcmWithHeadroomAndSilentEndpoints() {
        val sounds = (1..6).map { i ->
            val suffix = if (i == 1) "" else "_$i"
            File("src/main/res/raw/stone_place$suffix.wav").readBytes()
        }
        assertEquals(6, sounds.map { it.contentHashCode() }.distinct().size)
        sounds.forEach { checkImpact(it) }
    }

    @Test fun variedPlaybackDoesNotRepeatAcrossRounds() {
        val sequence = StoneSoundSequence(kotlin.random.Random(42))
        assertEquals(null, sequence.next())
        (1..6).forEach { sequence.loaded(it) }
        val plays = List(600) { sequence.next()!! }
        assertTrue(plays.chunked(6).all { group -> group.map { it.id }.toSet().size == 6 })
        assertTrue(plays.windowed(3).all { group -> group.map { it.id }.toSet().size == 3 })
        assertTrue(plays.all { it.volume in .54f.. .641f && it.rate in .975f..1.026f })
        assertTrue(plays.map { it.rate }.distinct().size > 100)
    }

    @Test fun onlySuccessfullyLoadedSoundsAreUsed() {
        val sequence = StoneSoundSequence()
        sequence.loaded(0)
        assertEquals(null, sequence.next())
        sequence.loaded(7)
        repeat(4) { assertEquals(7, sequence.next()!!.id) }
        sequence.loaded(3)
        sequence.loaded(3)
        repeat(20) {
            assertEquals(3, sequence.next()!!.id)
            assertEquals(7, sequence.next()!!.id)
        }
    }

    private fun checkImpact(bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(bytes, 12, 4, Charsets.US_ASCII))
        assertEquals(16, buffer.getInt(16))
        assertEquals(1, buffer.getShort(20).toInt()) // PCM
        assertEquals(1, buffer.getShort(22).toInt()) // mono
        assertEquals(44100, buffer.getInt(24))
        assertEquals(16, buffer.getShort(34).toInt())
        assertEquals("data", String(bytes, 36, 4, Charsets.US_ASCII))
        assertEquals(bytes.size - 44, buffer.getInt(40))
        val samples = (bytes.size - 44) / 2
        assertTrue(samples / 44100.0 in 0.05..0.15)
        assertEquals(0, buffer.getShort(44).toInt())
        assertEquals(0, buffer.getShort(bytes.size - 2).toInt())
        val peak = (0 until samples).maxOf { kotlin.math.abs(buffer.getShort(44 + it * 2).toInt()) }
        assertTrue(peak in 1000..24000)
    }
}

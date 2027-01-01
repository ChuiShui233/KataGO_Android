package com.chuishui.katago.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CustomParamsStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val asset = """
        # sample config
        maxVisits = 500
        numSearchThreads = 6
        maxTime = 2.0
    """.trimIndent()

    @Test
    fun defaultAnalysisConfigOverridesBundledValuesWithCurrentSettings() {
        val text = CustomParamsStore.defaultAnalysisConfig(
            assetConfig = asset,
            maxVisits = 300,
            maxTimeSec = 5.0f,
            numThreads = 4,
            analysisPVLen = 12,
            nnMaxBatchSize = 8,
            visitCap = 0,
        )
        assertTrue(text.contains("maxVisits = 300"))
        assertTrue(text.contains("maxTime = 5.0"))
        assertTrue(text.contains("numSearchThreads = 4"))
        assertTrue(text.contains("analysisPVLen = 12"))
        assertTrue(text.contains("nnMaxBatchSize = 8"))
        assertEquals(1, Regex("(?m)^maxVisits\\s*=").findAll(text).count())
        assertFalse(text.contains("visitCapContempt"))
    }

    @Test
    fun defaultAnalysisConfigOmitsDisabledOptionalValuesAndAddsVisitCap() {
        val text = CustomParamsStore.defaultAnalysisConfig(
            assetConfig = asset,
            maxVisits = 120,
            maxTimeSec = 3.5f,
            numThreads = 2,
            analysisPVLen = 0,
            nnMaxBatchSize = 0,
            visitCap = 16,
        )
        assertFalse(Regex("(?m)^analysisPVLen\\s*=").containsMatchIn(text))
        assertFalse(Regex("(?m)^nnMaxBatchSize\\s*=").containsMatchIn(text))
        assertTrue(text.contains("visitCapContempt = 16"))
        assertTrue(text.contains("useNoisePruning = false"))
        assertTrue(text.contains("maxTime = 3.5"))
    }

    @Test
    fun tuningValidationRequiresVersionLine() {
        assertTrue(isValidTuningText("# comment\nVERSION=13\n1\n0\n"))
        assertFalse(isValidTuningText("not a tuning file"))
        assertFalse(isValidTuningText("# only comments\n"))
        assertFalse(isValidTuningText(""))
    }

    @Test
    fun copyNewestTuneFilePicksNewestValidTuning() {
        val tuneDir = folder.newFolder("opencltuning")
        val old = File(tuneDir, "tune13_gpuOld.txt").apply {
            writeText("VERSION=13\nold\n")
            setLastModified(1_000L)
        }
        val newest = File(tuneDir, "tune13_gpuNew.txt").apply {
            writeText("VERSION=13\nnew\n")
            setLastModified(2_000L)
        }
        File(tuneDir, "broken.txt").writeText("garbage")
        val target = File(folder.root, "params/tuning.txt")

        assertTrue(copyNewestTuneFile(tuneDir, target))
        assertEquals("VERSION=13\nnew\n", target.readText())
        assertTrue(old.exists() && newest.exists())
    }

    @Test
    fun copyNewestTuneFileFailsWhenNoValidFileExists() {
        val tuneDir = folder.newFolder("empty-tuning")
        File(tuneDir, "tune13_bad.txt").writeText("garbage")
        val target = File(folder.root, "params/tuning.txt")
        assertFalse(copyNewestTuneFile(tuneDir, target))
        assertFalse(target.exists())
    }
}

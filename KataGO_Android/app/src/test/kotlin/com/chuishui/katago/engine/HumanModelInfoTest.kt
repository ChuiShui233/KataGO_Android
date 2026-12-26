package com.chuishui.katago.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test

class HumanModelInfoTest {
    // Header layout of the official b18c384nbt-humanv0 model, with a neutral name.
    private val prefix = "renamed 15 22 19 20.0 20.0 20.0 20.0 40.0 0.25 150.0 "
    private val human = prefix + "1 0 0 0 0 0 0 0\ntrunk\n"
    private fun inspect(text: String) = HumanModelInfo.requiresProfile(text.byteInputStream())

    @Test fun contentNotNameDeterminesProfile() {
        assertTrue(inspect(human))
        assertFalse(inspect(prefix.replace("renamed", "humanv0") + "0 0 0 0 0 0 0 0\n"))
        assertTrue(inspect(human.replace(" 15 ", " 17 ").replace(" ", "\r\n")))
    }

    @Test fun compressedBinaryAndTextShareTheHeader() {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(human.toByteArray()); it.write(byteArrayOf(0, -1, 3)) }
        assertTrue(HumanModelInfo.requiresProfile(bytes.toByteArray().inputStream()))
    }

    @Test fun legacyAndPreMetadataVersionsAreOrdinary() {
        for (v in 3..12) assertFalse(inspect("old $v 22 19\ntrunk\n"))
        for (v in 13..14) assertFalse(inspect(prefix.replace(" 15 ", " $v ") + "trunk\n"))
    }

    @Test fun invalidOrUnsupportedHeadersStopBeforeEngineStart() {
        for (bad in listOf("", "bad 18 22 19 ", "bad 2 22 19 ", "x 15 22 19 ", prefix + "1 ",
            prefix + "-1 0 0 0 0 0 0 0 ", prefix + "2 0 0 0 0 0 0 0 ",
            human.replace("40.0", "NaN"), human.replace("0.25", "-1"),
            " ".repeat(4100) + human, "x".repeat(100) + human)) {
            assertTrue(runCatching { inspect(bad) }.isFailure)
        }
        assertTrue(runCatching { HumanModelInfo.requiresProfile(byteArrayOf(31, -117, 1).inputStream()) }.isFailure)
    }

    @Test fun humanReceivesExactlyOneProfileAndNoSecondaryModelOptions() {
        val cfg = "maxVisits = 100\nhumanSLProfile = _\nhumanSLProfile0 = \"\"\nhumanSLProfile =\n"
        val expected = "maxVisits = 100\nhumanSLProfile = rank_5k\n"
        assertEquals(expected, HumanModelInfo.configure(inspect(human), cfg))
        assertEquals(expected, HumanModelInfo.configure(true, expected))
        assertEquals("maxVisits = 100", HumanModelInfo.configure(false, "maxVisits = 100"))
    }

    @Test fun selectableProfilesAreAppliedOnlyToHumanModels() {
        assertEquals(29, HumanModelInfo.ranks.distinct().size)
        val choices = listOf("rank", "preaz").flatMap { style -> HumanModelInfo.ranks.map { "${style}_$it" } } +
            HumanModelInfo.years.map { "proyear_$it" }
        for (profile in choices) {
            assertEquals("x = 1\nhumanSLProfile = $profile\n", HumanModelInfo.configure(true, "x = 1", profile))
            assertEquals("x = 1", HumanModelInfo.configure(false, "x = 1", profile))
        }
        for (bad in listOf(null, "", "rank_21k", "preaz_0d", "proyear_2024", "rank_1k\nx = 2")) {
            assertEquals("rank_5k", HumanModelInfo.validProfile(bad))
        }
    }

    @Test fun packagedConfigAndOrdinaryModels() {
        val config = File("src/main/assets/gtp.cfg").readText()
        assertEquals(config, HumanModelInfo.configure(false, config))
        assertTrue(HumanModelInfo.configure(true, config).endsWith("humanSLProfile = rank_5k\n"))
        val models = File("../../KataGo/cpp/tests/models")
        if (models.isDirectory) {
            for (extension in listOf("bin.gz", "txt.gz")) {
                assertFalse(HumanModelInfo.requiresProfile(File(models, "g170-b6c96-s175395328-d26788732.$extension")))
            }
        }
    }
}

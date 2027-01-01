package com.chuishui.katago.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkStoreTest {
    private val html = """
        <h2 class="is-size-3"> Human-Trained Networks </h2>
        <div class="content">
        <p><br><strong>KataGo Human SL Network (July 2024)</strong><br>
        <a href="https://media.katagotraining.org/uploaded/networks/models_extra/b18c384nbt-humanv0.bin.gz">[Network file]</a>
        <a href="https://media.katagotraining.org/uploaded/networks/models_extra/b18c384nbt-humanv0.ckpt">[Raw pytorch checkpoint]</a></p>
        <p>Description text.</p>
        </div>
        <h2 class="is-size-3"> Strength-Finetuned Nets </h2>
        <div class="content">
        <p><br><strong>"FD3" Network</strong><br>
        <a href="https://media.katagotraining.org/uploaded/networks/models_extra/fd3.bin.gz">[Network file]</a></p>
        </div>
    """.trimIndent()

    @Test fun parsesOnlyHumanTrainedNetworks() {
        val models = NetworkStore.parseHuman(html)
        assertEquals(1, models.size)
        val model = models.single()
        assertEquals("KataGo Human SL Network (July 2024)", model.name)
        assertTrue(model.url.endsWith("b18c384nbt-humanv0.bin.gz"))
        assertEquals("human", model.tag)
    }

    @Test fun missingSectionYieldsNoModels() {
        assertTrue(NetworkStore.parseHuman("<h2>Other</h2><p>nothing</p>").isEmpty())
    }
}

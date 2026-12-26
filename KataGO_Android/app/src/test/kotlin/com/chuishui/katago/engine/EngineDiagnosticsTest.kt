package com.chuishui.katago.engine

import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class EngineDiagnosticsTest {
    @Test fun boundedSnapshotsAreStableAcrossConcurrentWriters() {
        val d = EngineDiagnostics()
        d.log("stderr", "before")
        val old = d.snapshot()
        List(4) { worker ->
            thread { repeat(250) { d.log("stderr", "$worker $it") } }
        }.forEach { it.join() }
        assertEquals("stderr before", old.single().text)
        assertEquals((702L..1001L).toList(), d.snapshot().map { it.sequence })
        assertEquals(1001L, d.snapshot(1).single().sequence)
    }

    @Test fun redactBeforeStorageAndBoundSingleLines() {
        val d = EngineDiagnostics()
        listOf("loading /data/user/0/my private file", "model C:\\Users\\private", "content://private",
            "Token=private", "https://private.example", "private@example.com").forEach {
            d.log("stderr", it)
        }
        assertTrue(d.snapshot().none { "private" in it.text })
        assertEquals("a b", EngineDiagnostics.sanitize("a\nb"))
        assertEquals(321, EngineDiagnostics.sanitize("x".repeat(100_000)).length)
    }

    @Test fun rateUsesOnlyNewRootVisitsEvenWhenInfoLoggingIsThrottled() {
        var now = 0L
        val d = EngineDiagnostics { now }
        assertNull(d.search())
        d.issued(1, "kata-genmove_analyze b 10 rootInfo true")
        now = 100
        d.info(1, "info move D4 visits 23 rootInfo visits 300 winrate 0.5")
        assertNull(d.search()!!.visitsPerSecond)
        now = 300
        d.info(1, "info move D4 visits 50 rootInfo visits 320")
        d.info(1, "info move D4 visits 50 rootInfo visits -1")
        d.info(2, "info move pass rootInfo visits 900")
        d.finished(2)
        assertEquals(2, d.snapshot().size)
        assertTrue(d.search()!!.active)
        now = 600
        d.info(1, "info move D4 visits 1")
        assertEquals(3, d.snapshot().size)
        d.finished(1)
        now = 999
        d.info(1, "info move D4 visits 1 rootInfo visits 400")
        assertEquals(EngineDiagnostics.Search(false, 600, 320, 100.0), d.search())
    }

    @Test fun interruptedSearchAndCounterResetDoNotPolluteNewRate() {
        var now = 0L
        val d = EngineDiagnostics { now }
        d.issued(1, "kata-search_analyze_cancellable b 50 rootInfo true")
        d.info(1, "info move pass rootInfo visits 1000")
        d.issued(2, "kata-genmove_analyze w 20 rootInfo true")
        d.finished(1)
        assertEquals(EngineDiagnostics.Search(true, 0, null, null), d.search())
        d.info(2, "info move pass rootInfo visits 42")
        now = 400
        d.info(2, "info move pass rootInfo visits 4")
        assertEquals(EngineDiagnostics.Search(true, 400, 4, null), d.search())
    }
}

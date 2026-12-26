package com.chuishui.katago.ai.tools

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KataGoToolsTest {

    private val infoLine =
        "info move D4 visits 50 winrate 0.52 scoreLead 1.2 prior 0.2 utility -0.1 order 1 pv D4 Q16 " +
            "info move Q16 visits 150 winrate 0.60 scoreLead 2.5 prior 0.4 utility 0.3 order 0 pv Q16 D4 C3 pass " +
            "rootInfo visits 200 winrate 0.58 scoreLead 2.1 utility 0.25"

    private fun snapshot(
        line: String = infoLine,
        moveNumber: Int = 4,
        analysisMoveNumber: Int = 4,
    ) = KataGoToolSnapshot(
        boardSize = 19,
        moveNumber = moveNumber,
        sideToMove = 'W',
        humanColor = 'B',
        komi = 7.5f,
        capturedBlack = 1,
        capturedWhite = 2,
        boardText = "X .\n. O\n落子记录：B D4 W Q16",
        moves = listOf(
            KataGoMoveRecord(1, 'B', "D4", 0.50f),
            KataGoMoveRecord(2, 'W', "Q16", 0.49f),
            KataGoMoveRecord(3, 'B', "C3"),
            KataGoMoveRecord(4, 'W', "pass", 0.58f),
        ),
        latestInfoLine = line,
        analysisMoveNumber = analysisMoveNumber,
        winrateBlack = 0.58f,
        scoreLeadBlack = 2.1f,
    )

    private fun tools(snap: KataGoToolSnapshot) = buildKataGoTools { snap }.associateBy { it.definition.name }

    @Test
    fun parsesRootAndAllCandidateFieldsIncludingPassInPv() {
        val parsed = KataGoAnalysisParser.parse(infoLine, 19)
        assertNotNull(parsed)
        parsed!!
        assertEquals(0.58f, parsed.rootWinrate!!, 0.0001f)
        assertEquals(2.1f, parsed.rootScoreLead!!, 0.0001f)
        assertEquals(200L, parsed.rootVisits)
        assertEquals(0.25f, parsed.rootUtility!!, 0.0001f)
        assertEquals(listOf("Q16", "D4"), parsed.candidates.map { it.move })
        val q16 = parsed.candidates[0]
        assertEquals(150L, q16.visits)
        assertEquals(0.60f, q16.winrate!!, 0.0001f)
        assertEquals(2.5f, q16.scoreLead!!, 0.0001f)
        assertEquals(0.4f, q16.prior!!, 0.0001f)
        assertEquals(0.3f, q16.utility!!, 0.0001f)
        assertEquals(0, q16.order)
        assertEquals(listOf("Q16", "D4", "C3", "pass"), q16.pv)
    }

    @Test
    fun parserReturnsNullForUnrelatedOrMalformedInput() {
        assertEquals(null, KataGoAnalysisParser.parse("", 19))
        assertEquals(null, KataGoAnalysisParser.parse("play D4", 19))
        assertEquals(null, KataGoAnalysisParser.parse("info move I10 visits 3", 19))
        val parsed = KataGoAnalysisParser.parse(
            "info move d4 visits nope winrate NaN scoreLead 2e-1 order -1 pv d4 pass extra",
            19,
        )
        assertNotNull(parsed)
        assertEquals("D4", parsed!!.candidates.single().move)
        assertEquals(null, parsed.candidates.single().visits)
        assertEquals(null, parsed.candidates.single().winrate)
        assertEquals(0.2f, parsed.candidates.single().scoreLead!!, 0.0001f)
        assertEquals(listOf("D4", "pass"), parsed.candidates.single().pv)
    }

    @Test
    fun exposesSixTools() {
        assertEquals(
            setOf(
                "get_katago_analysis",
                "get_katago_candidates",
                "get_katago_pv",
                "get_board_state",
                "get_game_info",
                "get_move_history",
            ),
            tools(snapshot()).keys,
        )
    }

    @Test
    fun analysisToolReturnsLiveRootEvaluation() = runBlocking {
        val result = JSONObject(tools(snapshot())["get_katago_analysis"]!!.execute(JSONObject()))
        assertTrue(result.getBoolean("available"))
        val analysis = result.getJSONObject("analysis")
        assertEquals(58.0, analysis.getDouble("rootWinrateBlackPct"), 0.001)
        assertEquals(42.0, analysis.getDouble("rootWinrateWhitePct"), 0.001)
        assertEquals(2.1, analysis.getDouble("rootScoreLeadBlack"), 0.001)
        assertEquals("Q16", analysis.getString("bestMove"))
        assertEquals(2, analysis.getInt("candidateCount"))
        assertEquals(4, result.getJSONObject("position").getInt("moveNumber"))
    }

    @Test
    fun candidatesToolHonoursLimitAndReturnsVisitShare() = runBlocking {
        val tool = tools(snapshot())["get_katago_candidates"]!!
        val limited = JSONObject(tool.execute(JSONObject().put("limit", 1)))
        val list = limited.getJSONArray("candidates")
        assertEquals(1, list.length())
        val q16 = list.getJSONObject(0)
        assertEquals("Q16", q16.getString("move"))
        assertEquals(150L, q16.getLong("visits"))
        assertEquals(75.0, q16.getDouble("visitSharePct"), 0.001)
        assertEquals(60.0, q16.getDouble("winrateBlackPct"), 0.001)
        assertEquals(4, q16.getJSONArray("pv").length())
        val clamped = JSONObject(tool.execute(JSONObject().put("limit", 99)))
        assertEquals(2, clamped.getJSONArray("candidates").length())
    }

    @Test
    fun pvToolSupportsRankAndCoordinateLookup() = runBlocking {
        val tool = tools(snapshot())["get_katago_pv"]!!
        val first = JSONObject(tool.execute(JSONObject()))
        assertEquals("Q16", first.getString("move"))
        assertEquals("Q16", first.getJSONArray("pv").getString(0))
        val second = JSONObject(tool.execute(JSONObject().put("rank", 2)))
        assertEquals("D4", second.getString("move"))
        assertEquals(2, second.getJSONArray("pv").length())
        val byCoord = JSONObject(tool.execute(JSONObject().put("move", "d4")))
        assertEquals("D4", byCoord.getString("move"))
        val missing = JSONObject(tool.execute(JSONObject().put("move", "A1")))
        assertFalse(missing.getBoolean("available"))
    }

    @Test
    fun staleAnalysisIsNeverPresentedAsCurrent() = runBlocking {
        val stale = tools(snapshot(moveNumber = 5, analysisMoveNumber = 4))
        assertFalse(JSONObject(stale["get_katago_analysis"]!!.execute(JSONObject())).getBoolean("available"))
        assertFalse(JSONObject(stale["get_katago_candidates"]!!.execute(JSONObject())).getBoolean("available"))
        assertFalse(JSONObject(stale["get_katago_pv"]!!.execute(JSONObject())).getBoolean("available"))
        val info = JSONObject(stale["get_game_info"]!!.execute(JSONObject()))
        assertEquals(5, info.getInt("moveNumber"))
        assertFalse(info.getBoolean("katagoAnalysisFresh"))
        assertEquals(4, info.getInt("katagoAnalysisMoveNumber"))
    }

    @Test
    fun boardInfoAndHistoryToolsReturnGameData() = runBlocking {
        val available = tools(snapshot())
        val board = JSONObject(available["get_board_state"]!!.execute(JSONObject()))
        assertEquals(19, board.getInt("boardSize"))
        assertTrue(board.getString("boardText").contains("落子记录"))
        val info = JSONObject(available["get_game_info"]!!.execute(JSONObject()))
        assertEquals(7.5, info.getDouble("komi"), 0.001)
        assertTrue(info.getBoolean("katagoAnalysisFresh"))
        assertEquals(2, info.getInt("capturedWhite"))
        val history = JSONObject(
            available["get_move_history"]!!.execute(JSONObject().put("last", 2)),
        )
        assertEquals(4, history.getInt("totalMoves"))
        assertEquals(2, history.getJSONArray("moves").length())
        val third = history.getJSONArray("moves").getJSONObject(0)
        assertEquals(3, third.getInt("number"))
        assertEquals("B", third.getString("color"))
        assertEquals("C3", third.getString("coord"))
        assertFalse(third.has("winrateBlackPct"))
        val fourth = history.getJSONArray("moves").getJSONObject(1)
        assertEquals("pass", fourth.getString("coord"))
        assertEquals(58.0, fourth.getDouble("winrateBlackPct"), 0.001)
    }
}

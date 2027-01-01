package com.chuishui.katago

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.chuishui.katago.config.CustomParamsStore
import com.chuishui.katago.config.deduplicateConfig
import com.chuishui.katago.engine.AutotuneWatchdog
import java.util.concurrent.TimeUnit
import kotlin.collections.ArrayDeque
import kotlin.math.roundToInt
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import io.github.composefluent.component.CheckBox
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState

import androidx.compose.foundation.text.KeyboardOptions
import io.github.composefluent.component.TextField
import io.github.composefluent.component.LiteFilter
import io.github.composefluent.component.PillButton
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.InfoBar
import io.github.composefluent.component.InfoBarDefaults
import io.github.composefluent.component.InfoBarSeverity
import com.chuishui.katago.engine.GtpEngine
import com.chuishui.katago.engine.HumanModelInfo
import com.chuishui.katago.engine.ModelStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.chuishui.katago.engine.NetworkModel
import com.chuishui.katago.config.ConfigExport
import com.chuishui.katago.config.GpuFp16Setting
import com.chuishui.katago.engine.NetworkStore
import com.chuishui.katago.go.BoardState
import com.chuishui.katago.game.AiMoveOutcome
import com.chuishui.katago.game.GameSetup
import com.chuishui.katago.ai.AiContainer
import com.chuishui.katago.ai.ProviderFactory
import com.chuishui.katago.ai.config.AiGlobalSettings
import com.chuishui.katago.ai.config.AiProviderConfig
import com.chuishui.katago.ai.model.AiChatMessage
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.provider.AiException
import com.chuishui.katago.ai.provider.ProviderStatus
import com.chuishui.katago.ai.tools.KataGoMoveRecord
import com.chuishui.katago.ai.tools.KataGoToolSnapshot
import com.chuishui.katago.ai.tools.buildKataGoTools
import com.chuishui.katago.goai.AiCommentaryResult
import com.chuishui.katago.goai.GoAiContext
import com.chuishui.katago.goai.GoAiPromptBuilder
import io.github.composefluent.FluentTheme
import io.github.composefluent.background.Mica
import io.github.composefluent.darkColors
import io.github.composefluent.lightColors
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.ContentDialog
import io.github.composefluent.component.ContentDialogButton
import io.github.composefluent.component.DialogSize
import io.github.composefluent.component.ProgressBar
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.Person
import io.github.composefluent.component.Icon
import io.github.composefluent.surface.Card
import io.github.composefluent.surface.CardColor
import io.github.composefluent.surface.CardDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import com.chuishui.katago.save.AutoSavePolicy
import com.chuishui.katago.save.GameSaveStore

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("katago", Context.MODE_PRIVATE)
        val code = prefs.getString("language", "system") ?: "system"
        super.attachBaseContext(applyLanguage(newBase, code))
    }

    private fun applyLanguage(base: Context, code: String): Context {
        if (code == "system") return base
        val locale = when (code) {
            "en" -> Locale("en")
            "zh" -> Locale("zh", "CN")
            "zh-rTW" -> Locale("zh", "TW")
            "ja" -> Locale("ja")
            "ko" -> Locale("ko")
            "de" -> Locale("de")
            else -> return base
        }
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    val engine = GtpEngine()
    private lateinit var reviewQueue: ReviewQueue
    private val archive by lazy { ReviewArchive(applicationContext) }
    private var archiveRevision by mutableIntStateOf(0)
    private var completedGame by mutableStateOf<ReviewRecord?>(null)
    private var reviewRecord by mutableStateOf<ReviewRecord?>(null)
    private var reviewStart by mutableStateOf<Int?>(null)
    private var training by mutableStateOf(false)
    private var returnToReviews by mutableStateOf(false)
    private var releasingGame: Job? = null
    val board = BoardState(19)

    val engineBusy = MutableStateFlow(false)
    val infoLine = MutableStateFlow("")

    var engineMode by mutableStateOf("cpu")
        private set

    var enginePreference by mutableStateOf(0)

    /** Force the OpenCL engine, overriding the crash lockout (gpuDisabled). */
    var forceGpu by mutableStateOf(false)
    var maxVisits by mutableStateOf(300)
    var maxTimeSec by mutableStateOf(5f)
    var numThreads by mutableStateOf(4)
    /** Experimental opponent model: 0 = off, otherwise opponent searches at most this many visits per position. */
    var visitCapContempt by mutableStateOf(OpponentVisitCap.DISABLED)
    var allowResignation by mutableStateOf(false)
    var ponderingEnabled by mutableStateOf(false)
    var stoneSoundEnabled by mutableStateOf(true)
    /** Board placement/search animations. Off also removes the hand-off wait before telling the engine. */
    var animationsEnabled by mutableStateOf(true)
    /** Hide every game-screen control except the board and the fullscreen toggle. */
    var hideBoardButtonsDuringPlay by mutableStateOf(false)
    /** Automatic rolling checkpoints are on by default and kept apart from manual saves. */
    var autoSaveEnabled by mutableStateOf(true)
    /** Save a recovery checkpoint every this many accepted moves (1 = every move). */
    var autoSaveInterval by mutableStateOf(AutoSavePolicy.DEFAULT_INTERVAL_MOVES)
    /** "Don't ask again this game" for undo; reset whenever a new game starts. */
    private var undoConfirmSuppressed by mutableStateOf(false)
    private var stoneSoundPlayer: StoneSoundPlayer? = null
    var analysisPVLen by mutableStateOf(0)

    /** Result of the last clvk libOpenCL.so import: (ok, status message). */
    var openClImportStatus by mutableStateOf<Pair<Boolean, String>?>(null)
        private set

    /** True when a clvk libOpenCL.so has been imported into filesDir. */
    var clvkInstalled by mutableStateOf(false)
        private set

    /** True when APK bundles a complete libOpenCL.so in jniLibs (builtin driver). */
    val isBuiltinClvk: Boolean
        get() = hasBuiltinDriver()

    private fun hasBuiltinDriver(): Boolean {
        if (com.chuishui.katago.BuildConfig.BUILTIN_CLVK) return true
        return try {
            val f = File(applicationInfo.nativeLibraryDir, "libOpenCL.so")
            if (!f.exists() || f.length() <= 1_000_000L) return false
            // aarch64 ELF check (e_machine == 183)
            java.io.RandomAccessFile(f, "r").use { raf ->
                if (raf.length() < 20) return false
                val b = ByteArray(20)
                raf.readFully(b)
                b[0] == 0x7f.toByte() && b[1] == 'E'.code.toByte() &&
                    b[2] == 'L'.code.toByte() && b[3] == 'F'.code.toByte() &&
                    ((b[18].toInt() and 0xff) or ((b[19].toInt() and 0xff) shl 8)) == 183
            }
        } catch (_: Exception) { false }
    }

    /** Progress (0..1) of an ongoing clvk import/download, or null when idle. */
    var openClTransferProgress by mutableStateOf<Float?>(null)
        private set

    /** 0 = idle, 1 = downloading, 2 = installing (copying into filesDir). */
    var openClTransferPhase by mutableStateOf(0)
        private set

    /** Current download speed in bytes per second, or null when not downloading. */
    var openClTransferSpeed by mutableStateOf<Float?>(null)
        private set

    /** True while a cloud download is in progress (not a local file import). */
    var openClDownloading by mutableStateOf(false)
        private set

    /** Confirm dialog for cancelling an in-flight cloud download. */
    var showCancelOpenClDialog by mutableStateOf(false)

    /** Battery-optimization exemption prompt shown at startup and again if the
     *  user returns from the system settings without granting it. */
    var showBatteryPrompt by mutableStateOf(false)
    var batteryPromptJustRequested by mutableStateOf(false)

    /** 0 = auto (≈ search threads). Only relevant for GPU engines. */
    var nnMaxBatchSize by mutableStateOf(0)

    /** When true, copy tuning from existing models instead of full autotune. */
    var autoCopyTuneFiles by mutableStateOf(true)
    /** Experimental: pin openclUseFP16 = true in the config generated for the next game. */
    var forceGpuFp16 by mutableStateOf(false)
    /** Experimental: use Download/KataGO-AOS/params/analysis.cfg instead of the Analysis sliders. */
    var customAnalysisParams by mutableStateOf(false)
    /** Experimental: pass Download/KataGO-AOS/params/tuning.txt to OpenCL via openclTunerFile. */
    var customTuningParams by mutableStateOf(false)
    /** Whether the custom tuning file currently exists on external storage. */
    var customTuningFileExists by mutableStateOf(false)

    /** Personalization: background, overlay, card alpha. */
    var personalization by mutableStateOf(com.chuishui.katago.config.PersonalizationSettings())

    /** Engine loading screen state. */
    var engineLoading by mutableStateOf(false)
        private set
    var engineLoadingMessage by mutableStateOf("")
        private set

    /** Jobs for the engine-loading coroutines, so the user can cancel a stuck load. */
    private var loadingJob: Job? = null
    private var autoSaveJob: Job? = null
    /** Move count at the latest scheduled checkpoint; regular saves are measured from here. */
    private var autoSaveAnchorMoves = 0
    /** Move count of the last automatic checkpoint confirmed on disk. */
    private var autoSaveConfirmedMoves = 0
    /** Bumped whenever a pending automatic save is replaced or cancelled. */
    private var autoSaveGeneration = 0L

    /** Error from the last engine-start attempt; shown once the retry also fails. */
    private var lastEngineError = ""

    /** 0 = follow system, 1 = light, 2 = dark. */
    var themePreference by mutableStateOf(0)

    /** Language code: "system", "en", "zh", "zh-rTW", "ja", "ko", "de". */
    var languagePreference by mutableStateOf("system")

    /** Bump to force the settings screen to refresh after a dialog confirm. */
    var settingsRefreshTick by mutableStateOf(0)
        private set

    /** GPU permanently disabled because a previous GPU start crashed. */
    var gpuDisabled by mutableStateOf(false)
        private set

    /** Whether the first-run welcome screen should be shown. */
    var showOnboarding by mutableStateOf(false)

    /** Current step of the onboarding flow (hoisted so the settings page can reopen it). */
    internal var onboardingStep by mutableStateOf(OnboardingStep.Welcome)
        private set

    /** True when the onboarding driver page was opened from the settings screen. */
    var onboardingFromSettings by mutableStateOf(false)

    /** Watchdog for OpenCL autotuning crash recovery. */
    private val autotuneWatchdog by lazy { AutotuneWatchdog(this) }

    var engineColor: Char by mutableStateOf('W')
        private set

    var boardSize by mutableStateOf(19)
        private set

    var lastMove by mutableStateOf<Int?>(null)
        private set

    /** Ghost-stone preview of the move the human is about to confirm. */
    var pendingHumanMove by mutableStateOf<Int?>(null)
        private set

    var statusText by mutableStateOf("")
        private set

    var winrate by mutableStateOf<Float?>(null)
        private set

    var scoreLead by mutableStateOf<Float?>(null)
        private set

    /** Per-AI-move snapshots of winrate/scoreLead, restored on undo. */
    private val winrateHistory = ArrayDeque<Float?>()
    private var blackRates by mutableStateOf<List<Float?>>(emptyList())
    private var currentPv by mutableStateOf<List<String>>(emptyList())
    @Volatile private var analysisId = -1

    // ---- Focus study: extra targeted visits on one user-picked empty point ----
    /** Whether focus-selection mode is active. While active, board taps pick/change the focus target only. */
    var focusStudyEnabled by mutableStateOf(false)
        private set
    var focusStudyProbability by mutableStateOf(FocusStudy.DEFAULT_PROBABILITY)
        private set
    var focusStudyTarget by mutableStateOf<Int?>(null)
        private set
    var focusStudyCandidate by mutableStateOf<SearchCandidate?>(null)
        private set
    var showFocusStudyDialog by mutableStateOf(false)
        private set
    private var aiAssistantEnabled by mutableStateOf(false)
    private var showStartupLogs by mutableStateOf(false)
    private var coachSession = 0L

    private fun invalidateAnalysis() {
        analysisId = -1
        currentPv = emptyList()
        humanAnalysisJob?.cancel()
        humanAnalysisJob = null
        val hadFocus = focusStudyEnabled || focusStudyTarget != null || showFocusStudyDialog
        focusStudyEnabled = false
        focusStudyTarget = null
        focusStudyCandidate = null
        showFocusStudyDialog = false
        if (hadFocus) {
            searchCandidates = emptyList()
            aiPlanVertex = null
        }
    }
    private val scoreLeadHistory = ArrayDeque<Float?>()

    var capturedBlack by mutableStateOf(0)
        private set

    var capturedWhite by mutableStateOf(0)
        private set

    var gpuDiag by mutableStateOf<String?>(null)
        private set

    var gameActive by mutableStateOf(false)
        private set

    /** True while the full-screen game-over result page (win/loss/draw) is on screen. */
    var showGameOverScreen by mutableStateOf(false)
        private set

    /** True while the one-time "support the author" reward dialog is on screen. */
    var showRewardDialog by mutableStateOf(false)
        private set

    /** Game-over headline ("You won" / "You lost" / "Draw"). */
    var gameOverTitle by mutableStateOf("")
        private set

    /** Game-over explanation (lead by N points / resignation reason). */
    var gameOverMessage by mutableStateOf("")
        private set

    /** Game-over result value shown in the summary tiles ("B+7.5" or "Opponent resigned"). */
    var gameOverResult by mutableStateOf<String?>(null)
        private set

    /** Game-over outcome from the human's perspective: true = win, false = loss, null = draw. */
    var gameOverWon by mutableStateOf<Boolean?>(null)
        private set

    /** The last game's parameters, so "play again" can restart it as-is. */
    private var lastGameSetup: GameSetup? = null

    /** Cumulative clock: milliseconds spent thinking on each side. */
    var humanThinkMs by mutableStateOf(0L)
        private set
    var aiThinkMs by mutableStateOf(0L)
        private set

    /** Whose clock currently runs: 'H' = human, 'A' = AI. Used to reset per turn. */
    var currentThinker by mutableStateOf<Char?>(null)
        private set

    /** Total game elapsed time since the game started. */
    var gameElapsedMs by mutableStateOf(0L)
        private set

    var models by mutableStateOf(listOf<File>())
        private set

    // ---- AI subsystem -----------------------------------------------

    lateinit var aiContainer: AiContainer
        private set

    var aiSettingsUi by mutableStateOf(AiSettingsUiState())
        private set

    var aiCommentary by mutableStateOf<AiCommentaryResult?>(null)
        private set

    var aiAnalyzing by mutableStateOf(false)
        private set

    var aiShowCommentary by mutableStateOf(true)
        private set

    /** Whether to draw a marker at the engine's current planned move while it thinks. */
    var aiShowAiPlan by mutableStateOf(false)
        private set

    /** Whether current stones carry their 1-based move number (passes included). */
    var showMoveNumbers by mutableStateOf(true)
        private set

    /** KataGo's currently favoured move (order 0 of the latest `info move`
     *  batch), parsed from the engine's analysis stream. Displayed on the board
     *  while the engine is thinking, when [aiShowAiPlan] is enabled. */
    var aiPlanVertex by mutableStateOf<Int?>(null)
        private set

    var searchCandidates by mutableStateOf<List<SearchCandidate>>(emptyList())
        private set

    // Fence queued reader-thread updates when a search ends or the position changes.
    @Volatile private var searchDisplayGeneration = 0L
    @Volatile private var searchDisplayActive = false

    private fun clearSearchDisplay() {
        searchDisplayActive = false
        searchDisplayGeneration++
        searchCandidates = emptyList()
        aiPlanVertex = null
    }

    /** Focus study only makes sense on the human's turn while the engine is idle. */
    private fun canStartFocusStudy(): Boolean =
        gameActive && !replayingSave && !engineBusy.value && board.currentPlayer != engineColor

    fun requestFocusStudy() {
        if (!canStartFocusStudy()) return
        pendingHumanMove = null
        showFocusStudyDialog = true
    }

    fun dismissFocusStudyDialog() {
        showFocusStudyDialog = false
    }

    fun beginFocusStudy(probability: Float) {
        showFocusStudyDialog = false
        if (!canStartFocusStudy()) return
        focusStudyProbability = FocusStudy.normalizeProbability(probability)
        getSharedPreferences("katago", MODE_PRIVATE).edit()
            .putFloat(FOCUS_PROBABILITY_PREF, focusStudyProbability).apply()
        pendingHumanMove = null
        focusStudyEnabled = true
        focusStudyTarget = null
        focusStudyCandidate = null
        searchCandidates = emptyList()
        aiPlanVertex = null
        // Restart the normal human-position stream so live candidates are captured for picking.
        startHumanPositionAnalysis()
    }

    fun stopFocusStudy() {
        if (!focusStudyEnabled && focusStudyTarget == null) return
        focusStudyEnabled = false
        focusStudyTarget = null
        focusStudyCandidate = null
        searchCandidates = emptyList()
        aiPlanVertex = null
        if (canStartFocusStudy()) startHumanPositionAnalysis()
    }

    private fun selectFocusTarget(vertex: Int) {
        if (!focusStudyEnabled || !canStartFocusStudy()) return
        // Ignore occupied, ko, and suicide points; KataGo would silently skip an illegal focus target.
        if (!board.isLegal(vertex, board.currentPlayer)) return
        pendingHumanMove = null
        focusStudyTarget = vertex
        focusStudyCandidate = null
        searchCandidates = emptyList()
        aiPlanVertex = null
        // A fresh analysis request replaces the previous stream; the app keeps the chosen
        // point until the user picks another one or leaves focus study.
        startHumanPositionAnalysis()
    }

    /** Multi-turn transcript shown in the commentary panel. Holds both the
     *  user's questions and the automatic explanations, so auto analysis and
     *  the dialogue render as the same bubble stream. */
    var aiChatHistory by mutableStateOf(listOf<AiChatMessage>())
        private set

    /** Question currently awaiting an AI answer (shows a bubble while loading). */
    var pendingAiQuestion by mutableStateOf<String?>(null)
        private set

    /** Raw AI request payload from the last coach call, for debug inspection. */
    var aiRawRequest by mutableStateOf<String?>(null)
        private set

    /** Raw AI response content from the last coach call, for debug inspection. */
    var aiRawResponse by mutableStateOf<String?>(null)
        private set

    /** Suggested move vertices from the latest AI answer, shown on the board. */
    var aiTipVertices by mutableStateOf<List<Int>>(emptyList())
        private set

    /** Last "info" line from the engine, used to extract best move / PV. */
    @Volatile
    private var lastMistakeInfoLine = ""

    /** Move count of the position that produced [lastMistakeInfoLine]; -1 when none yet. */
    @Volatile
    private var lastAnalysisMoveNumber = -1

    /**
     * KataGo's recommended move for the *human's* turn, captured before the
     * human plays. Requires pondering so the engine keeps analysing the
     * player-facing position; otherwise only the engine's own move is known.
     */
    @Volatile
    private var lastHumanBestMove: String? = null

    /** True when the last player move was the human's (enables mistake detection). */
    private var humanJustMoved = false

    /** True while a saved game's moves are being replayed by the engine; the
     *  board must not accept any human input during this time. */
    private var replayingSave = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("katago", MODE_PRIVATE)
        enginePreference = prefs.getInt("engine", 0)
        forceGpu = prefs.getBoolean("force_gpu", false)
        maxVisits = prefs.getInt("visits", 300)
        maxTimeSec = prefs.getFloat("max_time", 5f)
        numThreads = prefs.getInt("num_threads", 4).coerceIn(1, 8)
        visitCapContempt = OpponentVisitCap.normalize(prefs.getInt(OpponentVisitCap.PREF_KEY, OpponentVisitCap.DISABLED))
        allowResignation = prefs.getBoolean("allow_resignation", false)
        ponderingEnabled = prefs.getBoolean("pondering", true)
        stoneSoundEnabled = prefs.getBoolean("stone_sound", true)
        animationsEnabled = prefs.getBoolean("board_animations", true)
        hideBoardButtonsDuringPlay = prefs.getBoolean(PREF_HIDE_BOARD_BUTTONS, false)
        autoSaveEnabled = prefs.getBoolean("auto_save", true)
        autoSaveInterval = AutoSavePolicy.normalizeInterval(
            prefs.getInt(AutoSavePolicy.PREF_AUTO_SAVE_INTERVAL, AutoSavePolicy.DEFAULT_INTERVAL_MOVES)
        )
        // AI assistant is opt-in: fresh installs (and existing installs that never enabled it) start off.
        aiAssistantEnabled = prefs.getBoolean("ai_assistant_enabled", false)
        showStartupLogs = prefs.getBoolean("show_startup_logs", false)
        stoneSoundPlayer = StoneSoundPlayer(this)
        analysisPVLen = prefs.getInt("analysis_pv_len", 0)
        focusStudyProbability = FocusStudy.normalizeProbability(
            prefs.getFloat(FOCUS_PROBABILITY_PREF, FocusStudy.DEFAULT_PROBABILITY)
        )
        showMoveNumbers = prefs.getBoolean("show_move_numbers", true)
        nnMaxBatchSize = prefs.getInt("nn_max_batch", 0).coerceIn(0, 32)
        autoCopyTuneFiles = prefs.getBoolean("auto_copy_tune", true)
        forceGpuFp16 = GpuFp16Setting.load(prefs)
        customAnalysisParams = prefs.getBoolean(CustomParamsStore.PREF_CUSTOM_ANALYSIS, false)
        customTuningParams = prefs.getBoolean(CustomParamsStore.PREF_CUSTOM_TUNING, false)
        customTuningFileExists = CustomParamsStore.tuningFile.isFile
        personalization = com.chuishui.katago.config.PersonalizationSettings.load(this)
        themePreference = prefs.getInt("theme", 0)
        languagePreference = prefs.getString("language", "system") ?: "system"
        clvkInstalled = hasBuiltinDriver() || File(filesDir, "libOpenCL.so").exists()
        showOnboarding = !prefs.getBoolean("onboarded", false)
        enableEdgeToEdge()
        // First launch: if the system can still kill the background download,
        // ask for a battery-optimization exemption right away.
        val pm = getSystemService(PowerManager::class.java)
        showBatteryPrompt = !pm.isIgnoringBatteryOptimizations(packageName)
        // If the previous run left a native crash record from the GPU engine,
        // the process died in OpenCL init. Use the autotune watchdog to decide
        // whether to retry (with recovery markers), use safe defaults, or
        // permanently disable GPU. The watchdog handles up to 3 autotuning
        // crash retries before falling back. Crashes outside autotuning
        // (during normal play) still permanently disable GPU.
        val crashRecorded = hadNativeGpuCrash()
        val attemptAborted = prefs.getBoolean("gpu_attempt_pending", false)
        val permanentlyDisabled = prefs.getBoolean("gpu_disabled", false) ||
            autotuneWatchdog.isGpuPermanentlyDisabled()

        val crashAcknowledgedAt = prefs.getLong("gpu_reset_at", 0L)
        val currentNativeCrash = listOf("engine_native.log", "engine_native.prev.log").any { name ->
            val f = File(filesDir, name)
            f.exists() && f.lastModified() > crashAcknowledgedAt && f.readLines().takeLast(24).any { it.startsWith("CRASH signal=") }
        }
        if ((crashRecorded || attemptAborted) && !permanentlyDisabled && !forceGpu) {
            // Check if this was an autotuning crash (recoverable)
            if (!currentNativeCrash && autotuneWatchdog.hadCrashDuringAutotuning()) {
                when (autotuneWatchdog.handleAutotuneCrash()) {
                    AutotuneWatchdog.CrashRecoveryAction.RETRY_WITH_RECOVERY -> {
                        Log.i("MainActivity", "Autotune crash recovery: retrying with recovery markers")
                        // Don't set gpuDisabled - we'll retry GPU with recovery
                    }
                    AutotuneWatchdog.CrashRecoveryAction.USE_SAFE_DEFAULTS -> {
                        Log.i("MainActivity", "Autotune crash recovery: using safe defaults")
                    }
                    AutotuneWatchdog.CrashRecoveryAction.DISABLE_GPU -> {
                        gpuDisabled = true
                        prefs.edit().putBoolean("gpu_disabled", true).putBoolean("gpu_attempt_pending", false).apply()
                        if (enginePreference == 1) {
                            enginePreference = 2
                            prefs.edit().putInt("engine", 2).apply()
                        }
                    }
                }
            } else {
                // Crash during normal play or non-autotune GPU crash: permanent disable
                gpuDisabled = true
                prefs.edit().putBoolean("gpu_disabled", true).putBoolean("gpu_attempt_pending", false).apply()
                if (enginePreference == 1) {
                    enginePreference = 2
                    prefs.edit().putInt("engine", 2).apply()
                }
            }
        } else if (permanentlyDisabled && !forceGpu) {
            gpuDisabled = true
            prefs.edit().putBoolean("gpu_disabled", true).putBoolean("gpu_attempt_pending", false).apply()
            if (enginePreference == 1) {
                enginePreference = 2
                prefs.edit().putInt("engine", 2).apply()
            }
        }
        engine.onAnalysis = { id, line ->
            // Drop stale info lines on the reader thread before they can enqueue main-thread work.
            if (id == analysisId) {
                val generation = searchDisplayGeneration
                val active = searchDisplayActive
                lifecycleScope.launch(Dispatchers.Main) {
                    if (id != analysisId || !gameActive || replayingSave) return@launch
                    val root = WinrateHistory.parseRoot(line)
                    root?.blackWinrate?.let {
                        winrate = it
                        blackRates = WinrateHistory.record(blackRates, board.moves.size, it)
                    }
                    infoLine.value = line
                    lastMistakeInfoLine = line
                    lastAnalysisMoveNumber = board.moves.size
                    WinrateHistory.parse(line)?.let { sample ->
                        currentPv = sample.pv
                    }
                    root?.scoreLead?.let { scoreLead = it }
                    val captureAiPlan = active && searchDisplayActive &&
                        generation == searchDisplayGeneration && aiShowAiPlan
                    val focusSelection = focusStudyEnabled && focusStudyTarget == null
                    val focusedVertex = focusStudyTarget?.takeIf { focusStudyEnabled }
                    if (captureAiPlan || focusSelection || focusedVertex != null) {
                        val parsed = SearchCandidates.parse(line, board.size)
                        if (captureAiPlan) {
                            searchCandidates = parsed
                            aiPlanVertex = parsed.firstOrNull()?.vertex?.takeIf { it >= 0 }
                        } else if (focusSelection) {
                            // Ghost candidates help the user pick a likely move to deepen.
                            searchCandidates = parsed
                        }
                        if (focusedVertex != null) {
                            // Candidate visits already include the focused playouts redirected to this move.
                            parsed.firstOrNull { it.vertex == focusedVertex }?.let { focusStudyCandidate = it }
                        }
                    }
                }
            }
        }
        aiContainer = AiContainer(this)
        saveStore = GameSaveStore()
        reviewQueue = ReviewQueue(applicationContext, lifecycleScope, ::runReview) { record, points ->
            autoReviewSummary(applicationContext, aiContainer, record, points)
        }
        aiContainer.refreshProviders()
        refreshAiSettingsUi()
        refreshModels()
        // Mirror the foreground-service download state into the UI state, so the
        // onboarding page / InfoBar keep working even when the download runs
        // in the background service.
        lifecycleScope.launch {
            launch { OpenClDownloadWorker.progress.collect { openClTransferProgress = it } }
            launch { OpenClDownloadWorker.speed.collect { openClTransferSpeed = it } }
            launch { OpenClDownloadWorker.phase.collect { openClTransferPhase = it } }
            launch { OpenClDownloadWorker.downloading.collect { openClDownloading = it } }
            launch {
                OpenClDownloadWorker.status.collect { s ->
                    if (s != null) {
                        openClImportStatus = s
                        if (s.first) clvkInstalled = hasBuiltinDriver() || File(filesDir, "libOpenCL.so").exists()
                        Toast.makeText(this@MainActivity, s.second, Toast.LENGTH_LONG).show()
                        // Ask for the battery-optimization exemption only after
                        // the download finished: requesting it at download start
                        // opens a system page that pushes the app to the
                        // background, which makes Android 12+ refuse the
                        // foreground-service promotion.
                        if (s.first) requestBatteryOptimizationExemption()
                    }
                }
            }
        }
        setContent { Root() }
        reviewQueue.restore()
    }

    /** When the user returns from the "All files access" settings screen
     *  (or the runtime-permission dialog) the storage permission may have
     *  just been granted. Re-read the model list on every resume so the home
     *  page picks up the newly accessible models without needing a manual
     *  refresh. */
    override fun onResume() {
        super.onResume()
        if (ModelStore.hasStorageAccess(this)) refreshModels()
        customTuningFileExists = CustomParamsStore.tuningFile.isFile
        // Returned from the battery-optimization settings page without granting
        // the exemption: re-prompt so the background download stays reliable.
        if (batteryPromptJustRequested) {
            batteryPromptJustRequested = false
            val pm = getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(packageName)) showBatteryPrompt = true
        }
    }

    override fun onPause() {
        stoneSoundPlayer?.pause()
        // Keep the most recent moves safe before the app can be killed in the background.
        // Skip the write when this exact position is already checkpointed and idle.
        if (board.moves.size != autoSaveConfirmedMoves || autoSaveJob?.isActive == true) {
            scheduleAutoSave(force = true)
        }
        super.onPause()
    }

    private fun playPlacementSound(vertex: Int) {
        if (!stoneSoundEnabled || !gameActive || replayingSave || vertex !in board.grid.indices) return
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        stoneSoundPlayer?.play()
    }

    override fun onDestroy() {
        stoneSoundPlayer?.close()
        stoneSoundPlayer = null
        super.onDestroy()
        // Engine is shutting down normally; clear the watchdog pending flag
        // so next launch does not falsely detect a crash.
        autotuneWatchdog.onGpuStartSucceeded()
        engine.stop()
    }

    /** Restores the engine config to its fresh-install defaults: clears the
     *  matching prefs and resets the in-memory state so the next engine start
     *  writes a default gtp.cfg. UI-only prefs (theme, language) are kept. */
    fun restoreDefaultConfig() {
        val prefs = getSharedPreferences("katago", Context.MODE_PRIVATE)
        enginePreference = 0
        forceGpu = false
        gpuDisabled = false
        maxVisits = 300
        maxTimeSec = 5f
        numThreads = 4
        allowResignation = false
        ponderingEnabled = true
        analysisPVLen = 0
        nnMaxBatchSize = 0
        autoCopyTuneFiles = true
        forceGpuFp16 = false
        customAnalysisParams = false
        customTuningParams = false
        autotuneWatchdog.resetCrashLockout()
        prefs.edit()
            .remove("engine")
            .remove("force_gpu")
            .remove("gpu_disabled")
            .remove("gpu_attempt_pending")
            .remove("visits")
            .remove("max_time")
            .remove("num_threads")
            .remove("allow_resignation")
            .remove("pondering")
            .remove("analysis_pv_len")
            .remove("nn_max_batch")
            .remove("auto_copy_tune")
            .remove(GpuFp16Setting.PREF_KEY)
            .remove(CustomParamsStore.PREF_CUSTOM_ANALYSIS)
            .remove(CustomParamsStore.PREF_CUSTOM_TUNING)
            .apply()
        customTuningFileExists = CustomParamsStore.tuningFile.isFile
        settingsRefreshTick++
        Toast.makeText(this, getString(R.string.restore_defaults_done), Toast.LENGTH_SHORT).show()
    }

    // ---- OpenCL library import (clvk) --------------------------------------

    private fun importOpenClLib(context: Context, uri: Uri) {
        if (isBuiltinClvk) return
        openClImportStatus = true to getString(R.string.opencl_importing)
        openClTransferPhase = 3
        openClTransferProgress = 0f
        openClTransferSpeed = null
        lifecycleScope.launch {
            val (ok, msg) = withContext(Dispatchers.IO) {
                try {
                    val cache = context.cacheDir
                    val raw = File(cache, "opencl-import.bin")
                    val input = context.contentResolver.openInputStream(uri)
                        ?: return@withContext false to getString(R.string.opencl_import_bad)
                    input.use { i ->
                        raw.outputStream().use { o ->
                            val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                            var done = 0L
                            var n = i.read(buf)
                            val t0 = System.currentTimeMillis()
                            while (n >= 0) {
                                o.write(buf, 0, n)
                                done += n
                                openClTransferProgress = if (done > 0) 0.5f else 0f
                                val dt = System.currentTimeMillis() - t0
                                if (dt > 0) {
                                    openClTransferSpeed = done * 1000f / dt
                                }
                                n = i.read(buf)
                            }
                        }
                    }

                    openClTransferPhase = 2
                    openClTransferSpeed = null
                    val candidate = extractLibOpenClSo(raw)
                    val valid = candidate != null &&
                        candidate.length() > 1_000_000L &&
                        isAarch64Elf(candidate)
                    if (!valid) {
                        raw.delete()
                        return@withContext false to getString(R.string.opencl_import_bad)
                    }
                    openClTransferProgress = 0.9f
                    val dst = File(context.filesDir, "libOpenCL.so")
                    val tmp = File(context.filesDir, "libOpenCL.so.tmp")
                    candidate.copyTo(tmp, overwrite = true)
                    dst.delete()
                    if (!tmp.renameTo(dst)) {
                        tmp.copyTo(dst, overwrite = true)
                        tmp.delete()
                    }
                    raw.delete()
                    if (candidate !== raw) candidate.delete()
                    true to getString(R.string.opencl_import_ok)
                } catch (e: Exception) {
                    false to "Import failed: ${e.message}"
                }
            }
            openClTransferProgress = null
            openClTransferPhase = 0
            openClTransferSpeed = null
            openClImportStatus = ok to msg
            if (ok) clvkInstalled = hasBuiltinDriver() || File(context.filesDir, "libOpenCL.so").exists()
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    /** Starts the cloud download of libOpenCL.so via WorkManager so it keeps
     *  running (with a progress notification) even if the UI is closed or the
     *  process is killed. Also asks for a battery-optimization exemption. */
    fun downloadOpenClLib() {
        if (isBuiltinClvk) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        if (OpenClDownloadWorker.isDownloading()) return
        openClImportStatus = true to getString(R.string.opencl_importing)
        openClTransferPhase = 1
        openClTransferProgress = 0f
        openClTransferSpeed = null
        openClDownloading = true
        val request = OneTimeWorkRequestBuilder<OpenClDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniqueWork(
            "opencl_download",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /** Asks the system to whitelist the app against battery optimization. */
    private fun requestBatteryOptimizationExemption() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            Log.w("MainActivity", "battery optimization request failed", e)
        }
    }

    /** Cancels an in-flight cloud download, discarding any partial file.
     *  The worker's companion state flows are reset too, otherwise the
     *  collectors mirroring them back into the UI immediately re-assert the
     *  "downloading" state and the cancel appears to have no effect. */
    fun cancelOpenClDownload() {
        WorkManager.getInstance(this).cancelUniqueWork("opencl_download")
        OpenClDownloadWorker.downloading.value = false
        OpenClDownloadWorker.progress.value = null
        OpenClDownloadWorker.speed.value = null
        OpenClDownloadWorker.phase.value = 0
        OpenClDownloadWorker.status.value = null
        openClDownloading = false
        openClTransferProgress = null
        openClTransferPhase = 0
        openClTransferSpeed = null
    }

    // ---- model management -------------------------------------------------

    fun refreshModels() {
        models = ModelStore.listModels()
    }

    /** Dismisses the first-run welcome screen and remembers the choice. */
    fun finishOnboarding() {
        showOnboarding = false
        onboardingFromSettings = false
        getSharedPreferences("katago", MODE_PRIVATE)
            .edit()
            .putBoolean("onboarded", true)
            .apply()
    }

    fun exportConfig(context: Context, uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val zip = ConfigExport.buildZip(this@MainActivity, aiContainer)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(zip) }
                        ?: error("cannot open output stream")
                }
            }
            result.onSuccess {
                Toast.makeText(this@MainActivity, getString(R.string.config_export_done), Toast.LENGTH_SHORT).show()
            }.onFailure { e ->
                Toast.makeText(this@MainActivity, getString(R.string.config_export_fail, e.message ?: ""), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun importConfig(context: Context, uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("cannot open input stream")
                    ConfigExport.restoreFromZip(this@MainActivity, aiContainer, bytes)
                }
            }
            result.onSuccess {
                Toast.makeText(this@MainActivity, getString(R.string.config_import_done), Toast.LENGTH_SHORT).show()
                recreate()
            }.onFailure { e ->
                Toast.makeText(this@MainActivity, getString(R.string.config_import_fail, e.message ?: ""), Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Creates the default custom analysis file the first time the toggle is enabled. */
    fun onCustomAnalysisParamsChange(enabled: Boolean) {
        customAnalysisParams = enabled
        if (!enabled) return
        val visits = maxVisits
        val maxTime = maxTimeSec
        val threads = numThreads
        val pvLen = analysisPVLen
        val batch = nnMaxBatchSize
        val visitCap = visitCapContempt
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val asset = runCatching {
                        assets.open("gtp.cfg").bufferedReader().use { it.readText() }
                    }.getOrNull()
                    val content = CustomParamsStore.defaultAnalysisConfig(
                        assetConfig = asset ?: defaultConfig(),
                        maxVisits = visits,
                        maxTimeSec = maxTime,
                        numThreads = threads,
                        analysisPVLen = pvLen,
                        nnMaxBatchSize = batch,
                        visitCap = visitCap,
                    )
                    CustomParamsStore.ensureAnalysisFile(content)
                }
            }
            result.onFailure { e ->
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.custom_analysis_params_create_failed, e.message ?: ""),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /** Copies the current OpenCL tuning file to external storage when the toggle is enabled. */
    fun onCustomTuningParamsChange(enabled: Boolean) {
        customTuningParams = enabled
        if (!enabled) return
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { CustomParamsStore.copyTuningFromCache(cacheDir) }.getOrNull()
            }
            customTuningFileExists = file?.isFile == true
        }
    }

    /** Imports a user-selected OpenCL tuning file into Download/KataGO-AOS/params/tuning.txt. */
    fun importCustomTuning(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { CustomParamsStore.importTuning(this@MainActivity, uri) }
            }
            result.onSuccess {
                customTuningFileExists = true
                Toast.makeText(this@MainActivity, getString(R.string.custom_tuning_import_done), Toast.LENGTH_SHORT).show()
            }.onFailure { e ->
                customTuningFileExists = CustomParamsStore.tuningFile.isFile
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.custom_tuning_import_failed, e.message ?: ""),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    fun chooseModel(uri: Uri) {
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) { ModelStore.importModel(this@MainActivity, uri) }
            if (file != null) {
                Toast.makeText(this@MainActivity, getString(R.string.imported, file.name), Toast.LENGTH_LONG).show()
                refreshModels()
            } else {
                Toast.makeText(this@MainActivity, getString(R.string.import_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---- game save / load -------------------------------------------------

    private lateinit var saveStore: GameSaveStore

    private fun saveGame() {
        saveStore.save(
            boardSize = boardSize,
            engineColor = engineColor,
            moves = board.moves,
            humanThinkMs = humanThinkMs,
            aiThinkMs = aiThinkMs,
            gameElapsedMs = gameElapsedMs,
            chatHistory = aiChatHistory,
            blackWinrates = blackRates,
        ).onSuccess {
            Toast.makeText(this, getString(R.string.game_saved), Toast.LENGTH_SHORT).show()
        }.onFailure { e ->
            Toast.makeText(this, getString(R.string.save_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Writes a rolling recovery checkpoint after accepted positions. With an interval above one,
     * a regular snapshot is only written once that many new moves have been played since the
     * previous checkpoint; passing [force] captures the current position regardless (for example
     * when the game ends or auto-save is switched back on). Regular snapshots use a short
     * debounce to coalesce rapid undo/play changes; forced snapshots are written immediately.
     * Snapshots are copied on the main thread and written off it.
     */
    private fun scheduleAutoSave(force: Boolean = false) {
        if (!autoSaveEnabled || !gameActive || replayingSave) return
        val moveCount = board.moves.size
        if (moveCount == 0) {
            // Undoing back to an empty board starts a new cadence for this branch.
            cancelAutoSave()
            autoSaveAnchorMoves = 0
            autoSaveConfirmedMoves = 0
            return
        }
        if (!force && !AutoSavePolicy.isAutoSaveDue(moveCount, autoSaveAnchorMoves, autoSaveInterval)) return
        val snapshot = AutoSaveSnapshot(
            boardSize = boardSize,
            engineColor = engineColor,
            moves = board.moves.toList(),
            humanThinkMs = humanThinkMs,
            aiThinkMs = aiThinkMs,
            gameElapsedMs = gameElapsedMs,
            chatHistory = aiChatHistory.toList(),
            blackWinrates = blackRates.toList(),
        )
        cancelAutoSave()
        val generation = autoSaveGeneration
        autoSaveAnchorMoves = moveCount
        autoSaveJob = lifecycleScope.launch {
            if (!force) delay(350)
            val result = withContext(Dispatchers.IO) {
                saveStore.save(
                    boardSize = snapshot.boardSize,
                    engineColor = snapshot.engineColor,
                    moves = snapshot.moves,
                    humanThinkMs = snapshot.humanThinkMs,
                    aiThinkMs = snapshot.aiThinkMs,
                    gameElapsedMs = snapshot.gameElapsedMs,
                    chatHistory = snapshot.chatHistory,
                    blackWinrates = snapshot.blackWinrates,
                    auto = true,
                )
            }
            if (generation != autoSaveGeneration) return@launch
            result.onSuccess {
                autoSaveConfirmedMoves = snapshot.moves.size
            }.onFailure { e ->
                // Retry from the last confirmed checkpoint on the next accepted move.
                autoSaveAnchorMoves = autoSaveConfirmedMoves
                android.util.Log.w("KataGO", "Automatic save failed", e)
            }
        }
    }

    /** Invalidates any in-flight automatic save so it cannot move the checkpoint anchor. */
    private fun cancelAutoSave() {
        autoSaveGeneration++
        autoSaveJob?.cancel()
        autoSaveJob = null
    }

    /** Restarts the automatic-save cadence from [moveCount] (new or loaded game). */
    private fun resetAutoSaveAnchor(moveCount: Int) {
        cancelAutoSave()
        autoSaveAnchorMoves = moveCount
        autoSaveConfirmedMoves = moveCount
    }

    private data class AutoSaveSnapshot(
        val boardSize: Int,
        val engineColor: Char,
        val moves: List<BoardState.Move>,
        val humanThinkMs: Long,
        val aiThinkMs: Long,
        val gameElapsedMs: Long,
        val chatHistory: List<AiChatMessage>,
        val blackWinrates: List<Float?>,
    )

    // ---- game -------------------------------------------------------------

    /**
     * Komi per board size. The bundled models evaluate small boards badly at
     * 7.5 (empty 9x9 "black to move" drops to ~6% winrate), which makes the AI
     * look unbeatable from the first move. On 9x9/13x13, 7.0 keeps the opening
     * winrate near even; 19x19 keeps the standard 7.5.
     */
    fun komiFor(size: Int): Float = when {
        size <= 13 -> 7.0f
        else -> 7.5f
    }

    /**
     * Cancels a stuck engine-loading sequence from the loading screen's cancel
     * button. Stops the engine and returns to the home screen.
     */
    private fun cancelEngineLoading() {
        val loading = loadingJob ?: return
        loadingJob = null
        loading.cancel()
        lifecycleScope.launch {
            loading.join()
            withContext(Dispatchers.IO) { engine.stop() }
            engineLoading = false
        }
    }

    fun startGame(
        modelFile: File,
        size: Int,
        humanColor: String,
        replay: List<BoardState.Move>? = null,
        humanThinkMs0: Long = 0,
        aiThinkMs0: Long = 0,
        gameElapsedMs0: Long = 0,
        chatHistory0: List<AiChatMessage> = emptyList(),
        blackWinrates0: List<Float?> = emptyList(),
    ) {
        invalidateAnalysis()
        coachSession++
        aiContainer.coach.cancelPending()
        blackRates = WinrateHistory.resize(blackWinrates0, replay?.size ?: 0)
        loadingJob?.cancel()
        resetAutoSaveAnchor(replay?.size ?: 0)
        undoConfirmSuppressed = false
        completedGame = null
        gameOverResult = null
        gameOverWon = null
        lastGameSetup = GameSetup(modelFile, size, humanColor)
        clearSearchDisplay()
        lastMistakeInfoLine = ""
        lastAnalysisMoveNumber = -1
        pendingHumanMove = null
        aiPlanVertex = null
        aiTipVertices = emptyList()
        boardSize = size
        board.resize(size)
        lastMove = null
        winrate = null
        scoreLead = null
        winrateHistory.clear()
        scoreLeadHistory.clear()
        aiCommentary = null
        aiAnalyzing = false
        aiChatHistory = chatHistory0
        pendingAiQuestion = null
        humanJustMoved = false
        lastHumanBestMove = null
        aiContainer.mistakeDetector.reset()
        humanThinkMs = humanThinkMs0
        aiThinkMs = aiThinkMs0
        currentThinker = null
        gameElapsedMs = gameElapsedMs0
        syncCaptures()
        engineColor = if (humanColor == "black") 'W' else 'B'
        engineLoading = true
        engineLoadingMessage = getString(R.string.loading_engine)
        // 引擎启动提示只由加载界面（LoadingScreen）显示，主界面/对局状态栏不重复显示。
        statusText = ""
        loadingJob = lifecycleScope.launch {
            val tuneDir = File(cacheDir, "opencltuning")
            val activeMarker = File(tuneDir, "tuning_active.marker")
            val copyMarker = File(tuneDir, "tuning_copy.marker")
            while (engineLoading) {
                val msg = withContext(Dispatchers.IO) {
                    when {
                        activeMarker.exists() -> getString(R.string.loading_autotune)
                        copyMarker.exists() -> getString(R.string.loading_tune_file)
                        else -> getString(R.string.loading_engine)
                    }
                }
                engineLoadingMessage = msg
                delay(200)
            }
        }
        loadingJob = lifecycleScope.launch {
            gameActive = false
            reviewQueue.yieldToGame()
            releasingGame?.join()
            // Also wait for any cancelled training verification or previous Activity teardown.
            reviewEngineGate.withLock { }
            val needsProfile = try {
                withContext(Dispatchers.IO) { HumanModelInfo.requiresProfile(modelFile) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                engineLoading = false
                statusText = getString(R.string.engine_error, "${modelFile.name}: ${e.message}")
                return@launch
            }
            var ok = startEngineOnce(modelFile, size, replay, needsProfile)
            if (!ok) {
                engineLoadingMessage = getString(R.string.engine_retrying)
                delay(600)
                ok = startEngineOnce(modelFile, size, replay, needsProfile)
            }
            if (!ok) {
                engineLoading = false
                gameActive = false
                statusText = lastEngineError
            }
        }
    }

    /** One engine start attempt: writes gtp.cfg, picks the engine binary and
     *  starts it with a GTP handshake. Returns true on success; on failure it
     *  stops the engine, stores the error in [lastEngineError] and returns
     *  false so [startGame] can retry once before giving up. */
    private suspend fun startEngineOnce(
        modelFile: File,
        size: Int,
        replay: List<BoardState.Move>?,
        needsProfile: Boolean,
    ): Boolean {
        return try {
            val gpuFailed = bootEngine(modelFile, size, needsProfile, review = false)
            engineLoading = false
            gameActive = true
            if (engineMode != "gpu" && gpuFailed != null) {
                val log = engine.stderrLog()
                gpuDiag = getString(R.string.gpu_unavailable, engineFailureHint(gpuFailed)) +
                    "\n\n---- stderr ----\n" + log
            }
            if (replay != null) {
                replayingSave = true
                try {
                    for (m in replay) {
                        if (m.pass) {
                            checkReply("play ${m.color} pass", engine.send("play ${m.color} pass"))
                            board.forcePlay(-1, m.color, pass = true)
                        } else {
                            checkReply("play ${m.color} ${board.toGtpCoord(m.vertex)}", engine.send("play ${m.color} ${board.toGtpCoord(m.vertex)}"))
                            board.forcePlay(m.vertex, m.color)
                        }
                    }
                } finally {
                    replayingSave = false
                }
                syncCaptures()
                lastMove = board.moves.lastOrNull()?.takeIf { !it.pass }?.vertex
                if (board.currentPlayer == engineColor) {
                    statusText = getString(R.string.thinking)
                    engineMove()
                } else {
                    statusText = getString(R.string.your_move)
                }
            } else if (engineColor == 'B') {
                statusText = getString(R.string.you_play_white)
                engineMove()
            } else {
                statusText = getString(R.string.you_play_black)
            }
            if (gameActive && board.currentPlayer != engineColor && analysisId == -1) startHumanPositionAnalysis()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            withContext(Dispatchers.IO) { engine.stop() }
            val detail = engine.stderrLog().lines().takeLast(3).joinToString("\n")
            lastEngineError = getString(R.string.engine_error, (e.message ?: "") + "\n" + detail)
            false
        }
    }

    private suspend fun bootEngine(modelFile: File, size: Int, needsProfile: Boolean, review: Boolean, engine: GtpEngine = this.engine): Exception? {
        val config = File(cacheDir, "gtp.cfg")
        // Snapshot the settings before switching to the IO thread.
        val customAnalysis = customAnalysisParams
        val customTuning = customTuningParams
        val visitsSetting = maxVisits
        val maxTimeSetting = maxTimeSec
        val threadsSetting = numThreads
        val pvLenSetting = analysisPVLen
        val batchSetting = nnMaxBatchSize
        val visitCapSetting = visitCapContempt
        val allowResignSetting = allowResignation
        val ponderingSetting = ponderingEnabled
        val autoCopySetting = autoCopyTuneFiles
        val fp16Setting = forceGpuFp16
        withContext(Dispatchers.IO) {
            engine.stop()
            val asset = runCatching {
                assets.open("gtp.cfg").bufferedReader().use { it.readText() }
            }.getOrNull()
            // Experimental: when enabled, the external analysis.cfg replaces the bundled config
            // and the Analysis sliders. Missing files are regenerated from the defaults.
            val customText = if (customAnalysis) {
                loadOrCreateCustomAnalysisConfig(asset, visitsSetting, maxTimeSetting, threadsSetting, pvLenSetting, batchSetting, visitCapSetting)
            } else {
                null
            }
            val useCustom = customText != null
            val overrides = buildString {
                // The Analysis sliders are ignored while the custom parameter file is in use.
                if (!useCustom) {
                    appendLine("maxVisits = $visitsSetting")
                    appendLine("maxTime = ${if (review) 30 else maxTimeSetting}")
                    appendLine("numSearchThreads = $threadsSetting")
                    if (pvLenSetting > 0) appendLine("analysisPVLen = $pvLenSetting")
                    if (batchSetting > 0) appendLine("nnMaxBatchSize = $batchSetting")
                }
                appendLine("allowResignation = $allowResignSetting")
                // Default KataGo resigns only below a 5% winrate for 3
                // consecutive turns; by then it already "gives up" by
                // passing. Trigger resignation earlier (winrate < 25%
                // for 2 turns) so a hopeless AI resigns instead.
                appendLine("resignThreshold = -0.50")
                appendLine("resignConsecTurns = 2")
                appendLine("ponderingEnabled = ${!review && ponderingSetting}")
                appendLine("openclAutoCopyTuneFile = $autoCopySetting")
                // Experimental: force FP16 compute on the OpenCL GPU. When off no key is
                // written, so KataGo's default "auto" and tuned FP16 choices are preserved.
                GpuFp16Setting.configOverrides(fp16Setting).forEach { appendLine(it) }
                // Experimental: GPU games load the user's tuning file instead of the
                // auto-generated one in cacheDir/opencltuning.
                if (customTuning) {
                    val tuneFile = CustomParamsStore.tuningFile
                    val available = if (tuneFile.isFile && tuneFile.length() > 0L) tuneFile
                    else CustomParamsStore.copyTuningFromCache(cacheDir)
                    if (available != null) appendLine("openclTunerFile = ${available.absolutePath}")
                }
                appendLine("logToStderr = true")
                appendLine("logAllGTPCommunication = false")
                appendLine("logDir = ${cacheDir.absolutePath}")
                appendLine("homeDataDir = ${cacheDir.absolutePath}")
                appendLine("reportAnalysisWinratesAs = BLACK")
                // Experimental teaching mode: model the opponent of the searching side as
                // visit-capped. With no visitCapContemptPla, KataGo applies the cap to the
                // opponent automatically; upstream recommends the two companion settings.
                if (review) appendLine("searchFactorWhenWinning = 1.0")
                else if (!useCustom) OpponentVisitCap.configOverrides(visitCapSetting).forEach { appendLine(it) }
            }
            val baseConfig = deduplicateConfig((customText ?: (asset ?: defaultConfig())) + "\n" + overrides)
            val profile = getSharedPreferences("katago", MODE_PRIVATE).getString("human_sl_profile", null)
            config.writeText(HumanModelInfo.configure(needsProfile, baseConfig, profile))
        }
        val gpuSo = File(applicationInfo.nativeLibraryDir, "libkatago_opencl.so")
        val cpuSo = File(applicationInfo.nativeLibraryDir, "libkatago.so")
        val prefs = getSharedPreferences("katago", Context.MODE_PRIVATE)
        val candidates = LinkedHashSet<File>()
        // GPU mode is only valid when a clvk libOpenCL.so has been
        // installed; otherwise OpenCL cannot compile kernels at runtime
        // and every GPU start would fail or crash. Never let the app
        // select the GPU engine without it.
        if (forceGpu || enginePreference < 2) {
            if (!clvkInstalled) {
                enginePreference = 2
                forceGpu = false
                prefs.edit().putBoolean("force_gpu", false).apply()
                prefs.edit().putInt("engine", 2).apply()
            }
        }
        when {
            forceGpu -> if (gpuSo.exists() && clvkInstalled) candidates.add(gpuSo)
            enginePreference == 1 -> if (gpuSo.exists() && !gpuDisabled && clvkInstalled) candidates.add(gpuSo)
            enginePreference == 2 -> if (cpuSo.exists()) candidates.add(cpuSo)
            else -> {
                // auto: GPU first, CPU fallback -- but never touch GPU
                // again once a previous GPU start crashed the process.
                if (gpuSo.exists() && !gpuDisabled && clvkInstalled) candidates.add(gpuSo)
                if (cpuSo.exists()) candidates.add(cpuSo)
            }
        }
        if (candidates.isEmpty()) {
            val msg = when {
                forceGpu -> "libkatago_opencl.so not found"
                gpuDisabled -> "GPU disabled after crash; libkatago.so not found"
                else -> "libkatago.so not found"
            }
            throw IllegalStateException(msg)
        }

        var lastErr: Exception? = null
        var started = false
        var gpuFailed: Exception? = null
        val gpuAttempted = candidates.any { isGpuEngine(it.absolutePath) }
        // Crash watchdog: if the in-process GPU engine takes the process
        // down (even during System.loadLibrary, before native crash
        // handlers are installed), the watchdog detects this on next
        // launch and can retry with recovery markers (up to 3 times).
        val prefs2 = getSharedPreferences("katago", Context.MODE_PRIVATE)
        if (gpuAttempted) {
            autotuneWatchdog.prepareForGpuStart()
        }
        var gpuOk = false
        for (so in candidates) {
            try {
                engine.stop()
                engine.start(so.absolutePath, config.absolutePath, modelFile.absolutePath, filesDir.absolutePath)
                checkReply("boardsize $size", engine.send("boardsize $size"))
                val komi = komiFor(size)
                checkReply("komi $komi", engine.send("komi $komi"))
                checkReply("clear_board", engine.send("clear_board"))
                engineMode = if (isGpuEngine(so.absolutePath)) "gpu" else "cpu"
                if (isGpuEngine(so.absolutePath)) gpuOk = true
                started = true
                break
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (isGpuEngine(so.absolutePath)) gpuFailed = e
                lastErr = e
                engine.stop()
            }
        }
        if (gpuAttempted && gpuOk) {
            // GPU started its engine thread; leave gpu_attempt_pending true so
            // the watchdog can detect a crash during autotuning.  The flag is
            // cleared when the engine finishes normally (quit/exit).
        } else if (gpuAttempted) {
            // GPU failed with catchable exception; clear the pending flag
            // and let the watchdog handle recovery on next launch if needed.
            prefs2.edit().putBoolean("gpu_attempt_pending", false).commit()
        }
        if (!started) {
            engine.stop()
            throw lastErr ?: IllegalStateException("engine failed to start")
        }
        return gpuFailed
    }

    private suspend fun runReview(model: File, record: ReviewRecord, visits: Int, steps: List<Int>,
                                  point: (Int, ReviewPoint) -> Unit) = withContext(Dispatchers.IO) {
        reviewEngineGate.withLock {
            check(!gameActive && !engineLoading)
            // Do not route review analysis, diagnostics or interrupts through the live game client.
            val client = GtpEngine()
            try {
                if (engine.isRunning) engine.stop()
                bootEngine(model, record.boardSize, HumanModelInfo.requiresProfile(model), review = true, engine = client)
                analyzeReview(client, record, visits, steps, point)
            } finally {
                client.stop()
                getSharedPreferences("katago", MODE_PRIVATE).edit().putBoolean("gpu_attempt_pending", false).apply()
            }
        }
    }

    private suspend fun verifyTraining(record: ReviewRecord, step: Int, move: String): ReviewPoint? {
        val trial = trainingContinuation(record, step, move) ?: return null
        val config = reviewQueue.latestConfig(record) ?: return null
        if (!config.first.isFile) return null
        var result: ReviewPoint? = null
        try {
            reviewQueue.yieldToGame()
            runReview(config.first, trial, config.second, listOf(step + 1)) { _, point -> result = point }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } finally {
            if (!gameActive && !engineLoading) reviewQueue.resumeAfterGame()
        }
        return result
    }

    private fun archiveFinishedGame(result: String?) {
        val record = ReviewRecord(
            title = java.text.DateFormat.getDateTimeInstance().format(java.util.Date()),
            boardSize = board.size, moves = board.moves.toList(), blackWinrates = blackRates.toList(),
            komi = komiFor(board.size).toDouble(), rules = "chinese", result = result, player = humanColor(),
            instanceId = java.util.UUID.randomUUID().toString(),
        )
        completedGame = record
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { archive.save(record) }
                archiveRevision++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, getString(R.string.save_failed, e.message.orEmpty()), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openReview(record: ReviewRecord, step: Int? = null) {
        reviewStart = step
        reviewRecord = record.copy(komi = record.komi ?: komiFor(record.boardSize).toDouble(),
            rules = record.rules ?: "chinese")
    }

    private fun checkReply(cmd: String, reply: String) {
        val first = reply.lines().firstOrNull() ?: "= ERR empty reply"
        if (first.startsWith("? ") ||
            first.startsWith("= timeout") ||
            first.startsWith("= ERR") ||
            reply.contains("ERR", ignoreCase = true)
        ) {
            throw IllegalStateException("$cmd -> $reply")
        }
    }

    private fun defaultConfig(): String = buildString {
        appendLine("logToStderr = false")
        appendLine("gtpMaxVisits = 400")
        appendLine("gtpSimulatedEarlyTermMin = 0")
        appendLine("analysisPVLen = 13")
        appendLine("reportAnalysisWinratesAs = BLACK")
    }

    /**
     * Reads Download/KataGO-AOS/params/analysis.cfg, generating the default file with the
     * current Analysis settings when it is missing or empty. Returns null on I/O failure so
     * the engine falls back to the regular settings-generated config.
     */
    private fun loadOrCreateCustomAnalysisConfig(
        asset: String?,
        visits: Int,
        maxTime: Float,
        threads: Int,
        pvLen: Int,
        batch: Int,
        visitCap: Int,
    ): String? = runCatching {
        val file = CustomParamsStore.analysisFile
        if (!file.isFile || file.length() == 0L) {
            val content = CustomParamsStore.defaultAnalysisConfig(
                assetConfig = asset ?: defaultConfig(),
                maxVisits = visits,
                maxTimeSec = maxTime,
                numThreads = threads,
                analysisPVLen = pvLen,
                nnMaxBatchSize = batch,
                visitCap = visitCap,
            )
            CustomParamsStore.ensureAnalysisFile(content)
        }
        file.readText().takeIf { it.isNotBlank() } ?: error("custom analysis config is empty")
    }.onFailure {
        Log.w("MainActivity", "Custom analysis config unavailable: ${it.message}")
    }.getOrNull()

    private fun hasOpenCL(): Boolean {
        val paths = listOf(
            "/system/lib64/libOpenCL.so",
            "/system/vendor/lib64/libOpenCL.so",
            "/vendor/lib64/libOpenCL.so",
            "/system/vendor/libexec/qcom/libOpenCL.so",
        )
        return paths.any { File(it).exists() }
    }

    private fun Context.saveDiagnosticLog(text: String) {
        val file = File(getExternalFilesDir(null) ?: cacheDir, "engine_diag.txt")
        val appContext = applicationContext
        Thread {
            val message = try {
                file.writeText(text + "\n")
                getString(R.string.log_saved, file.absolutePath)
            } catch (e: Exception) {
                getString(R.string.save_failed, e.message.orEmpty())
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun engineFailureHint(e: Exception): String {
        val reason = e.message ?: ""
        val base = if (hasOpenCL()) "engine init" else "no libOpenCL.so on system"
        val err = engine.stderrLog().lines().filter { it.isNotBlank() }.takeLast(8).joinToString(" / ")
        return (listOf(base, reason, err).filter { it.isNotBlank() }.distinct()).joinToString(" · ")
    }

    /** True if the previous GPU run left a native crash record behind,
     *  or the autotune watchdog detected a crash during autotuning. */
    private fun hadNativeGpuCrash(): Boolean {
        return try {
            // Marker written by the native crash handler in-engine.
            if (File(filesDir, "gpu_crashed.marker").exists()) return true
            val resetAt = getSharedPreferences("katago", MODE_PRIVATE).getLong("gpu_reset_at", 0L)
            val candidates = listOf("engine_native.log", "engine_native.prev.log")
            for (name in candidates) {
                val logFile = File(filesDir, name)
                if (!logFile.exists() || logFile.lastModified() <= resetAt) continue
                // CRASH lines are appended by the native crash handler only
                // when a fatal signal was raised inside the in-process engine.
                val tail = logFile.readLines().takeLast(20)
                if (tail.any { it.startsWith("CRASH signal=") }) return true
            }
            // Also check if the autotune watchdog detected an autotuning crash
            // (based on checkpoint state and pending flag).
            if (autotuneWatchdog.hadCrashDuringAutotuning()) return true
            false
        } catch (e: Exception) {
            false
        }
    }

    private fun parseScoreLead(line: String): Float? {
        val m = Regex("""scoreLead (-?\d+\.\d+)""").find(line) ?: return null
        return m.groupValues[1].toFloatOrNull()
    }

    private fun formatWinratePct(frac: Float): String {
        if (frac.isNaN()) return "0%"
        val pct = frac * 100f
        if (pct <= 0f) return "0%"
        var decimals = when {
            pct >= 10f -> 0
            pct >= 1f -> 1
            else -> 2
        }
        var s = String.format("%.${decimals}f", pct)
        while (s.toDoubleOrNull() == 0.0 && decimals < 6) {
            decimals++
            s = String.format("%.${decimals}f", pct)
        }
        return "$s%"
    }

    private fun syncCaptures() {
        capturedBlack = board.blackCaptures
        capturedWhite = board.whiteCaptures
    }

    private fun updateShowMoveNumbers(enabled: Boolean) {
        showMoveNumbers = enabled
        getSharedPreferences("katago", MODE_PRIVATE)
            .edit()
            .putBoolean("show_move_numbers", enabled)
            .apply()
    }

    fun isGpuEngine(so: String?): Boolean =
        so?.endsWith("libkatago_opencl.so") == true

    suspend fun send(cmd: String): String = engine.send(cmd)

    private suspend fun engineMove() {
        pendingHumanMove = null
        engineBusy.value = true
        statusText = getString(R.string.thinking)
        winrate = null
        scoreLead = null
        try {
            var outcome = applyAiMove()
            if (outcome == AiMoveOutcome.FAILED && gameActive) {
                // Engine and local mirror drifted (e.g. the engine never got the
                // human's last move). Rebuild the engine position from the local
                // move list and ask again instead of leaving the game locked.
                syncEngineToLocal()
                outcome = applyAiMove()
            }
            if (outcome == AiMoveOutcome.FAILED) {
                gameActive = false
                statusText = getString(R.string.engine_error, "board out of sync with engine")
                return
            }
            if (outcome == AiMoveOutcome.RESIGNED) return
            syncCaptures()
            statusText = getString(R.string.your_move)
            winrateHistory.addLast(winrate)
            scoreLeadHistory.addLast(scoreLead)
            scheduleAutoSave()
            maybeFinishAfterMove()
            if (humanJustMoved) {
                humanJustMoved = false
                detectHumanMistake()
            }
            startHumanPositionAnalysis()
            } catch (e: Exception) {
                engineLoading = false
                gameActive = false
            statusText = getString(R.string.engine_error, e.message ?: "")
        } finally {
            engineBusy.value = false
        }
    }

    /**
     * Asks the engine for one move and applies it to the local mirror.
     *
     * @return [AiMoveOutcome.FAILED] if the engine's reply is an error, or its
     *         point is already occupied locally (mirror drift). [engineMove]
     *         resyncs and retries on that instead of silently locking the game.
     */
    private suspend fun applyAiMove(): AiMoveOutcome {
        clearSearchDisplay()
        searchDisplayActive = true
        return try {
            // GTP intervals are centiseconds. Request 10 Hz only when search visualization is enabled.
            val interval = if (aiShowAiPlan) 10 else 50
            val reply = engine.send("kata-genmove_analyze ${engineColor.lowercaseChar()} $interval rootInfo true") { analysisId = it }
            invalidateAnalysis()
            if (isErrorReply(reply)) return AiMoveOutcome.FAILED
            val coord = parseCoord(reply)
            when {
                coord == "resign" -> {
                    lastMove = null
                    finishAsWin()
                    AiMoveOutcome.RESIGNED
                }
                coord == "pass" -> {
                    board.forcePlay(-1, engineColor, pass = true)
                    lastMove = null
                    AiMoveOutcome.PASSED
                }
                else -> {
                    val v = fromGtp(coord)
                    if (v == null || board.isOccupied(v)) return AiMoveOutcome.FAILED
                    board.forcePlay(v, engineColor)
                    lastMove = v
                    playPlacementSound(v)
                    AiMoveOutcome.PLAYED
                }
            }
        } catch (e: Exception) {
            AiMoveOutcome.FAILED
        } finally {
            clearSearchDisplay()
        }
    }

    /** Ends the game because the engine resigned: the human won. */
    private fun finishAsWin() {
        scheduleAutoSave(force = true)
        gameActive = false
        statusText = getString(R.string.you_won)
        gameOverTitle = getString(R.string.you_won)
        gameOverMessage = getString(R.string.opponent_resigned)
        gameOverResult = getString(R.string.game_over_resigned)
        gameOverWon = true
        archiveFinishedGame(humanColor() + "+R")
        showGameOverScreen = true
    }

    /** Restarts the game with the same model, size and colour as before. */
    fun rematch() {
        showGameOverScreen = false
        lastGameSetup?.let { startGame(it.modelFile, it.size, it.humanColor) }
    }

    /** Replays the whole local move list into the engine so both stay in sync. */
    private suspend fun syncEngineToLocal() {
        engine.send("clear_board")
        for (m in board.moves) {
            val r = engine.send("play ${m.color} ${board.toGtpCoord(m.vertex)}")
            if (isErrorReply(r)) throw IllegalStateException(r.trimEnd())
        }
    }

    private fun isErrorReply(reply: String): Boolean {
        val lines = reply.lines().map { it.trim() }
        val first = lines.firstOrNull { it.isNotEmpty() } ?: return true
        return first.startsWith("? ") || first.contains("ERR", ignoreCase = true)
    }

    fun colorName(): String = engineColor.lowercaseChar().toString()

    fun side(): String = if (engineColor == 'W') getString(R.string.side_black) else getString(R.string.side_white)

    private fun parseCoord(reply: String): String {
        val lines = reply.lines().map { it.trim() }
        // Standard GTP: "= D4". kata-genmove_analyze: header "=" already
        // consumed, reply body is "play D4" (gtp.cpp prefixes "play " when
        // args.analyzing) or just "D4".
        val body = lines.firstOrNull { it.startsWith("= ") || it.startsWith("? ") }
            ?.removePrefix("= ")
            ?.removePrefix("? ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: lines.firstOrNull { it.isNotEmpty() && !it.startsWith("info ") && it != "=" }
                ?: return "pass"
        return body.removePrefix("play ").trim().ifEmpty { "pass" }
    }

    /** Board tap handler with a two-step confirm: the first tap on an empty
     *  intersection shows a ghost-stone preview, the second tap on the same
     *  intersection places the stone (prevents accidental moves). */
    fun onBoardTap(vertex: Int) {
        if (replayingSave || !gameActive || engineBusy.value) {
            pendingHumanMove = null
            return
        }
        if (focusStudyEnabled) {
            // Focus study never places a stone: board taps only choose/retarget the deep-search point.
            selectFocusTarget(vertex)
            return
        }
        if (board.currentPlayer == engineColor) {
            pendingHumanMove = null
            return
        }
        if (board.grid.getOrNull(vertex) != ' ') {
            pendingHumanMove = null
            return
        }
        if (pendingHumanMove == vertex) {
            pendingHumanMove = null
            humanPlay(vertex)
        } else {
            pendingHumanMove = vertex
        }
    }

    fun humanPlay(vertex: Int) {
        pendingHumanMove = null
        if (replayingSave || !gameActive || engineBusy.value) return
        if (board.currentPlayer == engineColor) return
        val color = board.currentPlayer
        lastHumanBestMove = parseBestCoord(lastMistakeInfoLine)
        if (!board.play(vertex, color)) {
            statusText = getString(R.string.illegal_move, "illegal")
            return
        }
        invalidateAnalysis()
        aiTipVertices = emptyList()
        lastMove = vertex
        syncCaptures()
        // Start the drop sound together with the placement animation instead of when the engine replies.
        playPlacementSound(vertex)
        statusText = getString(R.string.thinking)
        lifecycleScope.launch {
            engineBusy.value = true
            try {
                // Let the stone settle on screen before the engine starts thinking about the reply.
                // With animations disabled this is zero and the move is handed over immediately.
                val handoffDelay = BoardMotion.moveHandoffDelayMs(animationsEnabled)
                if (handoffDelay > 0L) {
                    // Stop the previous turn's background analysis first: leaving KataGo busy on the
                    // CPU/GPU while the stone animates steals frame time and makes the drop stutter.
                    engine.interrupt()
                    delay(handoffDelay)
                }
                val reply = engine.send("play $color ${board.toGtpCoord(vertex)}")
                if (isErrorReply(reply)) {
                    board.popLast()
                    lastMove = board.moves.lastOrNull()?.takeIf { !it.pass }?.vertex
                    syncCaptures()
                    statusText = getString(R.string.illegal_move, reply.trimEnd())
                    startHumanPositionAnalysis()
                    return@launch
                }
                scheduleAutoSave()
                humanJustMoved = true
                if (gameActive) engineMove()
            } catch (e: Exception) {
                gameActive = false
                statusText = getString(R.string.engine_error, e.message ?: "")
            } finally {
                engineBusy.value = false
            }
        }
    }

    fun humanPass() {
        pendingHumanMove = null
        if (!gameActive || engineBusy.value) return
        if (board.currentPlayer == engineColor) return
        val color = board.currentPlayer
        invalidateAnalysis()
        board.play(-1, color)
        aiTipVertices = emptyList()
        lastMove = null
        syncCaptures()
        statusText = getString(R.string.thinking)
        lifecycleScope.launch {
            engineBusy.value = true
            try {
                engine.send("play $color pass")
                scheduleAutoSave()
                maybeFinishAfterMove()
                humanJustMoved = true
                if (gameActive) engineMove()
            } catch (e: Exception) {
                gameActive = false
                statusText = getString(R.string.engine_error, e.message ?: "")
            } finally {
                engineBusy.value = false
            }
        }
    }

    fun undo() {
        pendingHumanMove = null
        if (!gameActive || engineBusy.value) return
        invalidateAnalysis()
        lifecycleScope.launch {
            engineBusy.value = true
            try {
                engine.send("undo")
                engine.send("undo")
                board.popTwo()
                blackRates = WinrateHistory.resize(blackRates, board.moves.size)
                aiTipVertices = emptyList()
                lastMove = board.moves.lastOrNull()?.takeIf { !it.pass }?.vertex
                syncCaptures()
                // Drop automatic explanations tied to the undone moves; the
                // user's own Q&A (moveNumber == null) is kept.
                val currentMoveNumber = board.moves.size
                aiChatHistory = aiChatHistory.filter {
                    it.moveNumber == null || it.moveNumber <= currentMoveNumber
                }
                aiCommentary = null
                winrateHistory.removeLastOrNull()
                scoreLeadHistory.removeLastOrNull()
                winrate = blackRates.lastOrNull() ?: winrateHistory.lastOrNull()
                scoreLead = scoreLeadHistory.lastOrNull()
                if (gameActive && board.currentPlayer == engineColor) {
                    engineMove()
                } else {
                    scheduleAutoSave()
                    statusText = getString(R.string.your_move)
                    startHumanPositionAnalysis()
                }
            } finally {
                engineBusy.value = false
            }
        }
    }

    fun newGame() {
        invalidateAnalysis()
        resetAutoSaveAnchor(0)
        undoConfirmSuppressed = false
        coachSession++
        aiContainer.coach.cancelPending()
        clearSearchDisplay()
        gameActive = false
        board.clear()
        lastMove = null
        winrate = null
        scoreLead = null
        winrateHistory.clear()
        scoreLeadHistory.clear()
        aiCommentary = null
        aiAnalyzing = false
        aiChatHistory = emptyList()
        aiTipVertices = emptyList()
        pendingAiQuestion = null
        humanJustMoved = false
        aiContainer.mistakeDetector.reset()
        humanThinkMs = 0
        aiThinkMs = 0
        currentThinker = null
        gameElapsedMs = 0
        syncCaptures()
        statusText = ""
        releasingGame = lifecycleScope.launch(Dispatchers.IO) { engine.stop() }
    }

    private suspend fun maybeFinishAfterMove() {
        val lastTwo = board.moves.takeLast(2)
        if (lastTwo.size == 2 && lastTwo.all { it.pass }) {
            // Keep the final position even when it falls between two regular checkpoints.
            scheduleAutoSave(force = true)
            val raw = engine.send("final_score")
            val v = raw.substringAfter("= ").trim()
            gameActive = false
            presentFinalResult(v)
        }
    }

    /** Shows the full-screen result page from KataGo's `final_score` reply
     *  ("B+7.5" / "W+3.5" black/white wins by points, or "0" for a draw),
     *  judged from the human's perspective. */
    private fun presentFinalResult(score: String) {
        archiveFinishedGame(score.takeIf { it == "0" || it.startsWith("B+") || it.startsWith("W+") })
        val human = humanColor()
        val won: Boolean? = when {
            score.startsWith("B+") -> human == 'B'
            score.startsWith("W+") -> human == 'W'
            else -> null
        }
        statusText = getString(R.string.game_over) + " ($score)"
        gameOverTitle = when (won) {
            true -> getString(R.string.you_won)
            false -> getString(R.string.you_lost)
            null -> getString(R.string.game_draw)
        }
        val margin = score.removePrefix("B+").removePrefix("W+")
        gameOverMessage = when (won) {
            true -> getString(R.string.you_lead_by, margin)
            false -> getString(R.string.ai_leads_by, margin)
            null -> getString(R.string.game_draw_detail)
        }
        gameOverResult = score
        gameOverWon = won
        showGameOverScreen = true
    }

    fun fromGtp(coord: String): Int? {
        if (coord.length < 2) return null
        val col = "ABCDEFGHJKLMNOPQRST".indexOf(coord[0].uppercaseChar())
        if (col < 0 || col >= boardSize) return null
        val row = coord.substring(1).toIntOrNull() ?: return null
        val r = boardSize - row
        if (r < 0 || r >= boardSize) return null
        return r * boardSize + col
    }

    // ---- AI subsystem - UI helpers --------------------------------------

    private fun refreshAiSettingsUi() {
        val s = aiContainer.globalSettings()
        aiSettingsUi = AiSettingsUiState(
            providers = aiContainer.providerIds().map { id ->
                val cfg = aiContainer.config(id)
                val p = aiContainer.registry.get(id)
                val configured = aiContainer.configStore.hasKey(id) && cfg.enabled
                AiProviderUi(
                    id = id,
                    name = cfg.displayName.ifBlank { id },
                    configured = configured,
                    statusLabel = providerStatusLabel(p?.health?.status, configured),
                )
            },
            global = s,
        )
        aiShowCommentary = aiAssistantEnabled && s.showCommentary
        aiShowAiPlan = s.showAiPlan
        if (!aiShowAiPlan) {
            searchCandidates = emptyList()
            aiPlanVertex = null
        }
    }

    private fun providerStatusLabel(status: ProviderStatus?, configured: Boolean): String =
        when {
            !configured -> getString(R.string.ai_status_not_configured)
            status == null -> getString(R.string.ai_status_not_configured)
            else -> when (status) {
                ProviderStatus.RATE_LIMITED -> getString(R.string.ai_status_rate_limited)
                ProviderStatus.QUOTA_EXCEEDED -> getString(R.string.ai_status_quota)
                ProviderStatus.AUTH_FAILED -> getString(R.string.ai_status_auth_failed)
                ProviderStatus.NETWORK_ERROR -> getString(R.string.ai_status_network)
                ProviderStatus.NOT_CONFIGURED -> getString(R.string.ai_status_not_configured)
                ProviderStatus.ERROR -> getString(R.string.ai_status_error)
                ProviderStatus.AVAILABLE -> getString(R.string.ai_status_available)
            }
        }

    private fun updateAiProvider(cfg: AiProviderConfig) {
        val normalized = cfg.copy(
            displayName = cfg.displayName.trim().take(40),
            baseUrl = cfg.baseUrl.trim(),
            model = cfg.model.trim(),
        )
        val saved = if (normalized.id.isBlank()) {
            val id = "custom_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
            normalized.copy(id = id)
        } else {
            normalized
        }
        aiContainer.saveProviderConfig(saved)
        refreshAiSettingsUi()
    }

    private fun removeAiProvider(providerId: String) {
        aiContainer.removeProvider(providerId)
        val global = aiContainer.globalSettings()
        if (global.preferredProviderId == providerId) {
            aiContainer.saveGlobalSettings(global.copy(preferredProviderId = "auto"))
        }
        refreshAiSettingsUi()
    }

    private fun updateAiGlobalSettings(settings: AiGlobalSettings) {
        aiContainer.saveGlobalSettings(settings)
        refreshAiSettingsUi()
    }

    private fun testAiProvider(providerId: String) {
        val cfg = aiContainer.config(providerId)
        if (cfg.apiKey.isBlank()) {
            Toast.makeText(this, R.string.ai_key_missing, Toast.LENGTH_LONG).show()
            return
        }
        testAiDraft(cfg)
    }

    private fun testAiDraft(cfg: AiProviderConfig) {
        val draft = if (cfg.id.isBlank()) cfg.copy(id = "draft-preview") else cfg
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val provider = ProviderFactory.create(draft) ?: throw IllegalStateException("请填写名称、Base URL 和模型 ID")
                    provider.testConnection()
                }
            }
            outcome.onSuccess { model ->
                aiContainer.registry.get(draft.id)?.health?.onSuccess(0)
                refreshAiSettingsUi()
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.ai_test_ok, model, "OK"),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { err ->
                val status = when (err) {
                    is AiException.AuthFailed -> ProviderStatus.AUTH_FAILED
                    is AiException.RateLimited -> ProviderStatus.RATE_LIMITED
                    is AiException.QuotaExceeded -> ProviderStatus.QUOTA_EXCEEDED
                    is AiException.NetworkError, is AiException.Timeout -> ProviderStatus.NETWORK_ERROR
                    else -> ProviderStatus.ERROR
                }
                aiContainer.registry.get(draft.id)?.health?.onFailure(status)
                refreshAiSettingsUi()
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.ai_test_fail, err.message ?: ""),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /**
     * Captures the live game and KataGo state for AI tools. Invoked each time
     * the model calls a tool, so repeated calls during one answer see the
     * newest analysis stream rather than a stale prompt-time snapshot.
     */
    private fun kataGoToolSnapshot(): KataGoToolSnapshot {
        val records = board.moves.mapIndexed { index, move ->
            val number = index + 1
            KataGoMoveRecord(
                number = number,
                color = move.color,
                coord = if (move.pass) "pass" else board.toGtpCoord(move.vertex),
                winrateBlack = blackRates.getOrNull(number),
            )
        }
        val recordTokens = records.joinToString(" ") { "${it.color} ${it.coord}" }
        return KataGoToolSnapshot(
            boardSize = board.size,
            moveNumber = board.moves.size,
            sideToMove = board.currentPlayer,
            humanColor = humanColor(),
            komi = komiFor(board.size),
            capturedBlack = capturedBlack,
            capturedWhite = capturedWhite,
            boardText = GoAiPromptBuilder.boardToText(
                boardSize = board.size,
                grid = board.grid.toList(),
                moves = recordTokens.split(" ").filter { it.isNotBlank() },
                currentPlayer = board.currentPlayer,
                humanColor = humanColor(),
            ),
            moves = records,
            latestInfoLine = lastMistakeInfoLine,
            analysisMoveNumber = lastAnalysisMoveNumber,
            winrateBlack = winrate,
            scoreLeadBlack = scoreLead,
        )
    }

    private fun askAiQuestion(question: String) {
        if (!aiAssistantEnabled) return
        val session = coachSession
        val moveRecord = board.moves.joinToString(" ") {
            "${it.color} ${board.toGtpCoord(it.vertex)}"
        }
        val context = GoAiContext(
            moveNumber = board.moves.size,
            player = board.currentPlayer,
            moveCoord = lastMove?.let { board.toGtpCoord(it) } ?: "",
            bestCoord = parseBestCoord(lastMistakeInfoLine),
            pv = parsePv(lastMistakeInfoLine),
            winrateAfterPct = winrate?.let { it * 100f },
            scoreLead = scoreLead,
            boardText = GoAiPromptBuilder.boardToText(
                boardSize = board.size,
                grid = board.grid.toList(),
                moves = moveRecord.split(" ").filter { it.isNotBlank() },
                currentPlayer = board.currentPlayer,
                humanColor = humanColor(),
            ),
            boardJson = GoAiPromptBuilder.boardToJson(
                boardSize = board.size,
                grid = board.grid.toList(),
                moves = moveRecord.split(" ").filter { it.isNotBlank() },
                currentPlayer = board.currentPlayer,
                humanColor = humanColor(),
            ),
            tools = buildKataGoTools(::kataGoToolSnapshot),
        )
        aiChatHistory = aiChatHistory + AiChatMessage("user", question)
        aiAnalyzing = true
        pendingAiQuestion = question
        lifecycleScope.launch {
            try {
                val result = aiContainer.coach.answer(question, context)
                if (!aiAssistantEnabled || session != coachSession) return@launch
                aiRawRequest = aiContainer.coach.lastRawRequest
                aiRawResponse = aiContainer.coach.lastRawResponse
                val answer = if (result.error == null) {
                    result.suggestion.ifBlank { result.summary }
                } else {
                    result.error
                }
                val tips = extractTipVertices(answer, board)
                val clean = GoAiPromptBuilder.stripTips(answer)
                aiTipVertices = tips
                aiChatHistory = aiChatHistory + AiChatMessage(
                    role = "assistant",
                    content = clean,
                    boardSize = board.size,
                    boardGrid = board.grid.toList(),
                    tipVertices = tips,
                )
            } finally {
                aiAnalyzing = false
                pendingAiQuestion = null
            }
        }
    }

    /** Global analysis (guide mode): sends the full board as JSON and lets the
     *  model reason autonomously with no token / reasoning limits. */
    private fun askGlobalQuestion(question: String) {
        if (!aiAssistantEnabled) return
        val session = coachSession
        val moveRecord = board.moves.joinToString(" ") {
            "${it.color} ${board.toGtpCoord(it.vertex)}"
        }
        val context = GoAiContext(
            moveNumber = board.moves.size,
            player = board.currentPlayer,
            moveCoord = lastMove?.let { board.toGtpCoord(it) } ?: "",
            boardJson = GoAiPromptBuilder.boardToJson(
                boardSize = board.size,
                grid = board.grid.toList(),
                moves = moveRecord.split(" ").filter { it.isNotBlank() },
                currentPlayer = board.currentPlayer,
                humanColor = humanColor(),
            ),
            tools = buildKataGoTools(::kataGoToolSnapshot),
        )
        aiChatHistory = aiChatHistory + AiChatMessage("user", question)
        aiAnalyzing = true
        pendingAiQuestion = question
        lifecycleScope.launch {
            try {
                val result = aiContainer.coach.answerGlobal(question, context)
                if (!aiAssistantEnabled || session != coachSession) return@launch
                aiRawRequest = aiContainer.coach.lastRawRequest
                aiRawResponse = aiContainer.coach.lastRawResponse
                val answer = if (result.error == null) {
                    result.suggestion.ifBlank { result.summary }
                } else {
                    result.error
                }
                val tips = extractTipVertices(answer, board)
                val clean = GoAiPromptBuilder.stripTips(answer)
                aiTipVertices = tips
                aiChatHistory = aiChatHistory + AiChatMessage(
                    role = "assistant",
                    content = clean,
                    boardSize = board.size,
                    boardGrid = board.grid.toList(),
                    tipVertices = tips,
                )
            } finally {
                aiAnalyzing = false
                pendingAiQuestion = null
            }
        }
    }

    /**
     * Detects a human mistake from the winrate swing and schedules an AI
     * explanation through the coach. The recorded *after* winrate is the
     * engine's re-evaluation after replying to the human's move, which is a
     * practical approximation of the position winrate after the human move.
     */
    private fun detectHumanMistake() {
        if (!aiAssistantEnabled) return
        val session = coachSession
        val s = aiContainer.globalSettings()
        if (s.autoAnalysisMode == AiGlobalSettings.AutoAnalysisMode.OFF) return
        val mover = humanColor()
        val moveNumber = board.moves.size
        val wr = winrate ?: return
        if (!aiShowCommentary) return
        val event = aiContainer.mistakeDetector.onMove(
            player = mover,
            moveNumber = moveNumber,
            blackWinrateAfter = wr,
            blackScoreLeadAfter = scoreLead,
            bestCoord = lastHumanBestMove,
            pv = parsePv(lastMistakeInfoLine),
            phase = phaseFor(moveNumber),
        ) ?: run { return }
        aiAnalyzing = true
        aiContainer.coach.onGameAdvance(moveNumber)
        aiContainer.coach.enqueueExplain(event) { result ->
            if (!aiAssistantEnabled || session != coachSession) return@enqueueExplain
            aiCommentary = result
            aiAnalyzing = false
            appendCommentaryToChat(result, moveNumber)
        }
    }

    /** Appends an automatic explanation as an assistant bubble in the transcript. */
    private fun appendCommentaryToChat(result: AiCommentaryResult, moveNumber: Int) {
        if (result.error != null) return
        val raw = buildString {
            result.summary.takeIf { it.isNotBlank() }?.let { append(it).append("\n") }
            result.reason.takeIf { it.isNotBlank() }?.let { append(it).append("\n") }
            result.suggestion.takeIf { it.isNotBlank() }?.let { append(it) }
        }.trim()
        val tips = extractTipVertices(raw, board)
        val clean = GoAiPromptBuilder.stripTips(raw)
        if (clean.isNotEmpty()) {
            aiTipVertices = tips
            aiChatHistory = aiChatHistory + AiChatMessage(
                role = "assistant",
                content = clean,
                moveNumber = moveNumber,
                boardSize = board.size,
                boardGrid = board.grid.toList(),
                tipVertices = tips,
            )
        }
    }

    private fun humanColor(): Char = if (engineColor == 'W') 'B' else 'W'

    /** In-flight background-analysis cancellation timer, so the GPU is not kept
     *  busy indefinitely while the human thinks. */
    private var humanAnalysisJob: Job? = null

    /**
     * Re-analyzes the current position (the human is about to move) so the
     * info stream reflects the human's best move rather than the engine's
     * pondering of its own reply. KataGo's pondering searches for *its* next
     * move on the human's turn, so its `info move` is the engine's own move;
     * a fresh analysis of the same position instead reports the best move
     * for the side to move (the human).
     *
     * Uses the cancellable variant so it never blocks the player: the search
     * runs in the background, and the moment the player makes a move the
     * engine preempts it with the "play" command and returns "play cancelled"
     * for the analysis, whose reply is never awaited. The search is also
     * interrupted after a short timeout so an idle human does not keep the
     * GPU crunching forever.
     */
    private fun startHumanPositionAnalysis() {
        if (!gameActive || replayingSave || board.currentPlayer == engineColor) return
        // Local winrate/PV sampling is independent of the optional commentary service.
        humanAnalysisJob?.cancel()
        val target = focusStudyTarget?.takeIf {
            focusStudyEnabled && it in board.grid.indices && board.grid[it] == ' '
        }
        val focusClause = FocusStudy.gtpClause(target, board.size, focusStudyProbability)
        val command = buildString {
            append("kata-search_analyze_cancellable ${humanColor()} 50 rootInfo true")
            if (focusClause != null) append(' ').append(focusClause)
        }
        engine.sendAsync(command) { analysisId = it }
        humanAnalysisJob = lifecycleScope.launch {
            // A focused stream gets the full configured thinking-time budget plus a small
            // safety margin; without a target keep the short background sampling timeout.
            delay(if (focusClause != null) FOCUS_STUDY_TIMEOUT_MS else HUMAN_ANALYSIS_TIMEOUT_MS)
            engine.interrupt()
        }
    }

    companion object {
        private val reviewEngineGate = Mutex()
        /** How long the background human-position analysis runs before being
         *  interrupted (a bare newline), so an idle player does not keep the
         *  GPU computing indefinitely. */
        private const val HUMAN_ANALYSIS_TIMEOUT_MS = 5_000L

        /** Safety cutoff for focus study; KataGo's maxTime setting normally ends the search first. */
        private const val FOCUS_STUDY_TIMEOUT_MS = 31_000L
        private const val FOCUS_PROBABILITY_PREF = "focus_study_probability"

        /** One-time flag: the "support the author" reward dialog was already shown on the main screen. */
        private const val PREF_REWARD_PROMPT_SHOWN = "reward_prompt_shown"
    }

    private fun parseBestCoord(line: String): String? {
        if (line.isBlank()) return null
        val m = Regex("""info move\s+([A-Za-z][\dA-Za-z]*)""").find(line) ?: return null
        val c = m.groupValues[1].uppercase()
        return c.takeIf { it != "PASS" && it != "RESIGN" }
    }

    private fun parsePv(line: String): String? {
        if (line.isBlank()) return null
        val m = Regex("""pv\s+(\S+(?:\s+\S+){0,5})""").find(line) ?: return null
        return m.groupValues[1].uppercase()
    }

    /** Extracts suggested move vertices from an AI answer: first from [tip] markers,
     *  then falling back to bare GTP coordinates (e.g. "D4", "Q16") scattered in the text. */
    private fun extractTipVertices(text: String, board: BoardState): List<Int> {
        val marked = GoAiPromptBuilder.parseTips(text).mapNotNull { board.fromGtpCoord(it) }
        if (marked.isNotEmpty()) return marked
        // Fallback: scan for bare coordinates like D4 / Q16 / K10.
        val coordRegex = Regex("""\b([A-HJ-T])([1-9]|1[0-9])\b""")
        val found = coordRegex.findAll(text)
            .map { it.groupValues[1] + it.groupValues[2] }
            .mapNotNull { board.fromGtpCoord(it) }
            .distinct()
            .toList()
        return found
    }

    private fun phaseFor(moveNumber: Int): String = when {
        moveNumber < 20 -> getString(R.string.ai_phase_opening)
        moveNumber < 80 -> getString(R.string.ai_phase_middle)
        else -> getString(R.string.ai_phase_endgame)
    }

    // ---- UI ---------------------------------------------------------------

    @Composable
    fun Root() {
        val context = LocalContext.current
        LaunchedEffect(gameActive, engineLoading, showGameOverScreen) {
            if (!gameActive && !engineLoading && !showGameOverScreen) {
                releasingGame?.join()
                reviewQueue.resumeAfterGame()
            }
        }
        // First time the main screen is reached (after onboarding), show the reward QR once.
        LaunchedEffect(showOnboarding, gameActive, reviewRecord, training) {
            if (!showOnboarding && !gameActive && reviewRecord == null && !training && !showRewardDialog) {
                val prefs = getSharedPreferences("katago", MODE_PRIVATE)
                if (!prefs.getBoolean(PREF_REWARD_PROMPT_SHOWN, false)) {
                    showRewardDialog = true
                    prefs.edit().putBoolean(PREF_REWARD_PROMPT_SHOWN, true).apply()
                }
            }
        }
        val darkTheme = when (themePreference) {
            2 -> true
            1 -> false
            else -> isSystemInDarkTheme()
        }
        val view = LocalView.current
        SideEffect {
            val window = (view.context as android.app.Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
        FluentTheme(colors = if (darkTheme) darkColors() else lightColors()) {
            MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
                Mica(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize()) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPersonalization provides personalization) {
                val wallpaper = remember(personalization.backgroundUri) {
                    if (!personalization.hasBackground) null else runCatching {
                        context.contentResolver.openInputStream(Uri.parse(personalization.backgroundUri))?.use {
                            android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap()
                        }
                    }.getOrNull()
                }
                val background: @Composable () -> Unit = {
                    wallpaper?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (personalization.blurRadius > 0f)
                                        Modifier.blur(radius = personalization.blurRadius.dp)
                                    else Modifier
                                ),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = personalization.overlayAlpha)),
                        )
                    }
                }
                if (showOnboarding || gameActive || reviewRecord != null || training || showGameOverScreen) background()
                // Every time the Vulkan driver page is opened, if the
                // background-download exemption is still missing, remind the
                // user so the download does not get killed in the background.
                LaunchedEffect(showOnboarding && onboardingStep == OnboardingStep.Vulkan) {
                    if (showOnboarding && onboardingStep == OnboardingStep.Vulkan) {
                        val pm = getSystemService(PowerManager::class.java)
                        if (!pm.isIgnoringBatteryOptimizations(packageName)) showBatteryPrompt = true
                    }
                }
                if (!showOnboarding) {
                    if (gameActive) {
                        GameScreen()
                    } else {
                    val pagerState = rememberPagerState(pageCount = { 3 })
                    LaunchedEffect(returnToReviews, reviewRecord == null) {
                        if (returnToReviews && reviewRecord == null) {
                            pagerState.scrollToPage(1)
                            returnToReviews = false
                        }
                    }
                    // Keep the main navigation composed while a review is open so the review screen
                    // slides in over the previous page (library / home / settings) instead of over
                    // an empty background. Training still replaces the main navigation entirely.
                    if (!training) MainNavigation(pagerState, background) {
                        // Keep the three destinations laid out so a two-tab jump never builds a page mid-animation.
                        HorizontalPager(state = pagerState, beyondViewportPageCount = 2) { page ->
                            androidx.compose.runtime.CompositionLocalProvider(LocalMainPageActive provides (pagerState.settledPage == page)) {
                                when (page) {
                                    0 -> HomeScreen(statusText)
                                    1 -> ReviewLibrary(saveStore, pagerState.settledPage == 1, archive, archiveRevision,
                                        extras = {
                                            ReviewHub(reviewQueue, onTraining = { training = true })
                                        },
                                        open = { openReview(it) })
                                    else -> SettingsScreen(
                                        enginePreference = enginePreference,
                                        onEnginePreferenceChange = { enginePreference = it },
                                        forceGpu = forceGpu,
                                        onForceGpuChange = { forceGpu = it },
                                        gpuDisabled = gpuDisabled,
                                        aiAssistantEnabled = aiAssistantEnabled,
                                        onAiAssistantEnabledChange = {
                                            aiAssistantEnabled = it
                                            coachSession++
                                            if (!it) aiContainer.coach.cancelPending()
                                            aiTipVertices = emptyList()
                                            aiAnalyzing = false
                                            pendingAiQuestion = null
                                            refreshAiSettingsUi()
                                        },
                                        showStartupLogs = showStartupLogs,
                                        onShowStartupLogsChange = { showStartupLogs = it },
                                        onResetGpuCrash = {
                                            autotuneWatchdog.resetCrashLockout()
                                            gpuDisabled = false
                                            settingsRefreshTick++
                                        },
                                        clvkInstalled = clvkInstalled,
                                        isBuiltinClvk = isBuiltinClvk,
                                        maxVisits = maxVisits,
                                        onMaxVisitsChange = { maxVisits = it },
                                        maxTimeSec = maxTimeSec,
                                        onMaxTimeSecChange = { maxTimeSec = it },
                                        numThreads = numThreads,
                                        onNumThreadsChange = { numThreads = it },
                                        analysisPVLen = analysisPVLen,
                                        onAnalysisPVLenChange = { analysisPVLen = it },
                                        nnMaxBatchSize = nnMaxBatchSize,
                                        onNnMaxBatchSizeChange = { nnMaxBatchSize = it },
                                        visitCapContempt = visitCapContempt,
                                        onVisitCapContemptChange = { visitCapContempt = OpponentVisitCap.normalize(it) },
                                        allowResignation = allowResignation,
                                        onAllowResignationChange = { allowResignation = it },
                                        ponderingEnabled = ponderingEnabled,
                                        onPonderingEnabledChange = { ponderingEnabled = it },
                                        stoneSoundEnabled = stoneSoundEnabled,
                                        onStoneSoundEnabledChange = { stoneSoundEnabled = it },
                                        animationsEnabled = animationsEnabled,
                                        onAnimationsEnabledChange = { animationsEnabled = it },
                                        hideBoardButtonsDuringPlay = hideBoardButtonsDuringPlay,
                                        onHideBoardButtonsDuringPlayChange = { hideBoardButtonsDuringPlay = it },
                                        autoSaveEnabled = autoSaveEnabled,
                                        onAutoSaveEnabledChange = {
                                            autoSaveEnabled = it
                                            if (it) {
                                                scheduleAutoSave(force = true)
                                            } else {
                                                cancelAutoSave()
                                                autoSaveAnchorMoves = autoSaveConfirmedMoves
                                            }
                                        },
                                        autoSaveInterval = autoSaveInterval,
                                        onAutoSaveIntervalChange = { requested ->
                                            val normalized = AutoSavePolicy.normalizeInterval(requested)
                                            if (normalized != autoSaveInterval) {
                                                autoSaveInterval = normalized
                                                // A shorter interval may already be due at this position.
                                                scheduleAutoSave()
                                            }
                                        },
                                        autoCopyTuneFiles = autoCopyTuneFiles,
                                        onAutoCopyTuneFilesChange = { autoCopyTuneFiles = it },
                                        forceGpuFp16 = forceGpuFp16,
                                        onForceGpuFp16Change = { forceGpuFp16 = it },
                                        customAnalysisParams = customAnalysisParams,
                                        onCustomAnalysisParamsChange = ::onCustomAnalysisParamsChange,
                                        customTuningParams = customTuningParams,
                                        onCustomTuningParamsChange = ::onCustomTuningParamsChange,
                                        customTuningFileExists = customTuningFileExists,
                                        onImportCustomTuning = ::importCustomTuning,
                                        themePreference = themePreference,
                                        onThemePreferenceChange = { themePreference = it },
                                        languagePreference = languagePreference,
                                        onLanguagePreferenceChange = { languagePreference = it },
                                        languageChangeEnabled = !(openClDownloading && !(showOnboarding && onboardingStep == OnboardingStep.Vulkan)),
                                        openClImportStatus = openClImportStatus,
                                        settingsRefreshTick = settingsRefreshTick,
                                        onSettingsRefreshTickChange = { settingsRefreshTick++ },
                                        onOpenClSetup = {
                                            showOnboarding = true
                                            onboardingFromSettings = true
                                            onboardingStep = OnboardingStep.Vulkan
                                        },
                                        recreate = ::recreate,
                                        onRestoreDefaults = ::restoreDefaultConfig,
                                        onExportConfig = ::exportConfig,
                                        onImportConfig = ::importConfig,
                                        aiSettings = aiSettingsUi,
                                        onAiGlobalChange = ::updateAiGlobalSettings,
                                        aiConfigOf = { id -> aiContainer.config(id) },
                                        onAiSaveProvider = ::updateAiProvider,
                                        onAiDeleteProvider = ::removeAiProvider,
                                        onAiTestProvider = ::testAiProvider,
                                        onAiTestDraft = ::testAiDraft,
                                        personalization = personalization,
                                        onPersonalizationChange = { personalization = it },
                                    )
                                }
                            }
                        }
                    }
                    val selectedReview = reviewRecord
                    if (selectedReview != null) {
                        // Swallow touches so the page behind the entering review cannot be tapped.
                        Box(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
                            }
                        )
                        ReviewWorkspace(selectedReview, models, reviewQueue, aiContainer, reviewStart) {
                            reviewRecord = null
                            reviewStart = null
                        }
                    } else if (training) {
                        TrainingHost(archive, reviewQueue, ::openReview, ::verifyTraining) { training = false }
                    }
                    val lastDiag = remember { mutableStateOf(gpuDiag) }
                    if (gpuDiag != null) lastDiag.value = gpuDiag
                    FluentDialog(
                        visible = gpuDiag != null,
                        onDismiss = { gpuDiag = null },
                        title = getString(R.string.engine_error_title),
                    ) {
                        lastDiag.value?.let { diag ->
                            Text(
                                diag,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(400.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                SubtleButton(onClick = {
                                    context.saveDiagnosticLog(diag)
                                }) { Text(stringResource(R.string.save_log)) }
                                AccentButton(onClick = { gpuDiag = null }, modifier = Modifier.align(Alignment.CenterVertically)) {
                                    Text(stringResource(R.string.back))
                                }
                            }
                        }
                    }
                }
                }
                }
                AnimatedVisibility(
                    visible = showOnboarding,
                    enter = slideInVertically(
                        initialOffsetY = { -it },
                        animationSpec = tween(durationMillis = 300),
                    ),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(durationMillis = 300),
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    OnboardingScreen(
                        darkTheme = darkTheme,
                        clvkInstalled = clvkInstalled,
                        isBuiltinClvk = isBuiltinClvk,
                        openClTransferProgress = openClTransferProgress,
                        openClTransferPhase = openClTransferPhase,
                        openClTransferSpeed = openClTransferSpeed,
                        openClDownloading = openClDownloading,
                        step = onboardingStep,
                        onStepChange = { onboardingStep = it },
                        fromSettings = onboardingFromSettings,
                        onImportOpenCl = ::importOpenClLib,
                        onDownloadOpenCl = ::downloadOpenClLib,
                        onCancelDownload = ::cancelOpenClDownload,
                        onFinished = ::finishOnboarding,
                    )
                }
                LoadingScreen(visible = engineLoading, message = engineLoadingMessage, onCancel = ::cancelEngineLoading,
                    showLogs = showStartupLogs, engine = engine)
                GameOverScreen(
                    visible = showGameOverScreen,
                    title = gameOverTitle,
                    message = gameOverMessage,
                    result = gameOverResult,
                    won = gameOverWon,
                    boardSize = completedGame?.boardSize ?: boardSize,
                    moves = completedGame?.moves.orEmpty(),
                    movesCount = completedGame?.moves?.size ?: board.moves.size,
                    elapsed = formatClock(gameElapsedMs),
                    humanColor = humanColor(),
                    reviewEnabled = completedGame != null,
                    onPlayAgain = ::rematch,
                    onReview = {
                        completedGame?.let { record ->
                            showGameOverScreen = false
                            newGame()
                            returnToReviews = true
                            openReview(record)
                        }
                    },
                    onBackHome = {
                        showGameOverScreen = false
                        newGame()
                    },
                )
                if (showRewardDialog) {
                    RewardDialog(onDismiss = { showRewardDialog = false })
                }
                // top-right InfoBar: a cloud download is running outside the
                // Vulkan install step (including after onboarding was finished).
                if (openClDownloading && !(showOnboarding && onboardingStep == OnboardingStep.Vulkan)) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 8.dp, end = 8.dp)
                            .widthIn(max = 320.dp),
                    ) {
                        InfoBar(
                            title = {
                                Text(stringResource(R.string.onboarding_download_running))
                            },
                            message = {
                                val progress = openClTransferProgress ?: 0f
                                Text(
                                    text = stringResource(
                                        R.string.onboarding_transfer_percent,
                                        (progress * 100).toInt(),
                                    ),
                                    color = FluentTheme.colors.text.text.secondary,
                                )
                                val speed = openClTransferSpeed
                                if (openClTransferPhase == 1 && speed != null) {
                                    Text(
                                        text = formatSpeed(speed),
                                        color = FluentTheme.colors.text.text.secondary,
                                    )
                                }
                            },
                            severity = InfoBarSeverity.Informational,
                            closeAction = {
                                InfoBarDefaults.CloseActionButton(onClick = { showCancelOpenClDialog = true })
                            },
                        )
                    }
                }
                if (showCancelOpenClDialog) {
                    CancelDownloadDialog(
                        onDismiss = { showCancelOpenClDialog = false },
                        onConfirm = {
                            showCancelOpenClDialog = false
                            cancelOpenClDownload()
                        },
                    )
                }
                // Battery-optimization exemption prompt. The "Grant again"
                // flavour is shown when the user came back from the system
                // settings without actually granting the exemption.
                if (showBatteryPrompt) {
                    FluentDialog(
                        visible = showBatteryPrompt,
                        onDismiss = { showBatteryPrompt = false },
                        title = stringResource(
                            if (batteryPromptJustRequested) R.string.battery_permission_again_title
                            else R.string.battery_permission_title
                        ),
                    ) {
                        Text(
                            stringResource(
                                if (batteryPromptJustRequested) R.string.battery_permission_again_message
                                else R.string.battery_permission_message
                            )
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SubtleButton(onClick = { showBatteryPrompt = false }) {
                                Text(stringResource(R.string.battery_permission_later))
                            }
                            AccentButton(onClick = {
                                batteryPromptJustRequested = true
                                showBatteryPrompt = false
                                requestBatteryOptimizationExemption()
                            }) {
                                Text(
                                    stringResource(
                                        if (batteryPromptJustRequested) R.string.battery_permission_again_confirm
                                        else R.string.battery_permission_request
                                    )
                                )
                            }
                        }
                    }
                }
                }
                }
            }
        }
    }

    @Composable
    fun StorageAccessDialog(
        visible: Boolean,
        onDismiss: () -> Unit,
        onGranted: () -> Unit = {},
    ) {
        val context = LocalContext.current
        if (Build.VERSION.SDK_INT >= 30) {
            FluentDialog(
                visible = visible,
                onDismiss = onDismiss,
                title = stringResource(R.string.storage_denied),
            ) {
                Text(stringResource(R.string.import_title))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
                    AccentButton(onClick = {
                        onDismiss()
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                                .setData(Uri.parse("package:${context.packageName}"))
                        )
                    }) { Text(stringResource(R.string.grant_access)) }
                }
            }
        } else {
            val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                if (it) onGranted()
            }
            FluentDialog(
                visible = visible,
                onDismiss = onDismiss,
                title = stringResource(R.string.storage_denied),
            ) {
                Text(stringResource(R.string.import_title))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
                    AccentButton(onClick = {
                        onDismiss()
                        perms.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }) { Text(stringResource(R.string.grant_access)) }
                }
            }
        }
    }

    @Composable
    fun HomeScreen(hint: String) {
        val context = LocalContext.current
        var showImport by rememberSaveable { mutableStateOf(false) }
        var showNetImport by rememberSaveable { mutableStateOf(false) }
        var playPath by rememberSaveable { mutableStateOf<String?>(null) }
        val showPlayFor = playPath?.let { File(it) }
        var showSavePicker by rememberSaveable { mutableStateOf(false) }
        var saveListTick by remember { mutableStateOf(0) }
        var fileToDelete by remember { mutableStateOf<File?>(null) }
        val deleteFileName = remember { mutableStateOf("") }
        LaunchedEffect(fileToDelete) {
            if (fileToDelete != null) deleteFileName.value = fileToDelete?.name ?: ""
        }

        val hasStorage = ModelStore.hasStorageAccess(context)
        LaunchedEffect(hasStorage) {
            if (hasStorage) refreshModels()
        }

        val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) chooseModel(uri)
        }

        // The model list scrolls under the acrylic; nested setup pages reserve the bar instead.
        val bottom = LocalBottomBarHeight.current
        val behindBar = models.isNotEmpty() && showPlayFor == null && !showNetImport && !showSavePicker
        Box(Modifier.fillMaxSize().padding(bottom = if (behindBar) 0.dp else bottom)) {
            Column(Modifier.fillMaxSize().padding(16.dp, 16.dp, 16.dp, if (behindBar) 0.dp else 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.app_name),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (hint.isNotEmpty()) {
                    Text(hint)
                    Spacer(Modifier.height(12.dp))
                }
                if (models.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(stringResource(R.string.models_empty))
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { showImport = true }) { Text(stringResource(R.string.action_import)) }
                            Button(onClick = { showNetImport = true }) { Text(stringResource(R.string.network_import)) }
                        }
                    }
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = if (behindBar) bottom + 16.dp else 0.dp)) {
                        Text(stringResource(R.string.models_title), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        models.forEach { file ->
                            Card(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .combinedClickable(
                                        onClick = { playPath = file.absolutePath },
                                        onLongClick = { fileToDelete = file },
                                    )
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            file.name,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(formatSize(file.length()))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(onClick = { playPath = file.absolutePath }) { Text(stringResource(R.string.action_play)) }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(onClick = { showImport = true }) { Text(stringResource(R.string.action_import)) }
                            Button(onClick = { showNetImport = true }) { Text(stringResource(R.string.network_import)) }
                            SubtleButton(onClick = { refreshModels() }) { Text(stringResource(R.string.action_refresh)) }
                        }
                    }
                }
            }

            val needsAccess = !ModelStore.hasStorageAccess(this@MainActivity)
            if (showImport && !needsAccess) {
                showImport = false
                importPicker.launch(arrayOf("application/gzip", "application/x-gzip", "application/octet-stream", "text/plain"))
            }
            StorageAccessDialog(
                visible = showImport,
                onDismiss = { showImport = false },
                onGranted = ::refreshModels,
            )

            val lastModel = remember { mutableStateOf<File?>(null) }
            SideEffect { if (showPlayFor != null) lastModel.value = showPlayFor }
            HomeSubPage(visible = showPlayFor != null) {
                val selected = showPlayFor ?: lastModel.value ?: return@HomeSubPage
                PlaySetupPage(
                    model = selected,
                    onDismiss = { playPath = null },
                    onConfirm = { size, color ->
                        showPlayFor?.let { startGame(it, size, color) }
                        playPath = null
                    },
                    onLoad = {
                        saveListTick++
                        showSavePicker = true
                    },
                )
            }

            var savedGames by remember { mutableStateOf<List<GameSaveStore.SavedGame>>(emptyList()) }
            LaunchedEffect(showSavePicker, saveListTick) {
                if (showSavePicker) savedGames = withContext(Dispatchers.IO) { saveStore.list() }
            }

            SavePickerScreen(
                visible = showSavePicker,
                saves = savedGames,
                onPick = { saved ->
                    showSavePicker = false
                    showPlayFor?.let { model ->
                        val humanColor = if (saved.engineColor == 'W') "black" else "white"
                        startGame(
                            model,
                            saved.boardSize,
                            humanColor,
                            replay = saved.moves,
                            humanThinkMs0 = saved.humanThinkMs,
                            aiThinkMs0 = saved.aiThinkMs,
                            gameElapsedMs0 = saved.gameElapsedMs,
                            chatHistory0 = saved.chatHistory,
                            blackWinrates0 = saved.blackWinrates,
                        )
                        Toast.makeText(this@MainActivity, getString(R.string.game_loaded), Toast.LENGTH_SHORT).show()
                    }
                    playPath = null
                },
                onDelete = { saved ->
                    saveStore.delete(saved)
                    saveListTick++
                },
                onDismiss = { showSavePicker = false },
            )

            FluentDialog(
                visible = fileToDelete != null,
                onDismiss = { fileToDelete = null },
                title = stringResource(R.string.delete_model_title),
            ) {
                Text(stringResource(R.string.delete_model_confirm, deleteFileName.value))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SubtleButton(onClick = { fileToDelete = null }) { Text(stringResource(R.string.back)) }
                    AccentButton(onClick = {
                        fileToDelete?.let { file ->
                            if (file.delete()) {
                                refreshModels()
                            }
                        }
                        fileToDelete = null
                    }) { Text(stringResource(R.string.delete)) }
                }
            }

            HomeSubPage(visible = showNetImport) {
                NetImportContent(onBack = { showNetImport = false })
            }
        }
    }

    @Composable
    private fun HomeSubPage(visible: Boolean, content: @Composable () -> Unit) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            content()
        }
    }

    @Composable
    private fun NetImportContent(onBack: () -> Unit) {
        BackHandler(enabled = LocalMainPageActive.current) { onBack() }
        val context = LocalContext.current
        var models by remember { mutableStateOf(listOf<NetworkModel>()) }
        var loading by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf("") }
        var downloadedTick by remember { mutableIntStateOf(0) }
        val progress = remember { mutableStateMapOf<String, Float>() }
        val active = remember { mutableStateMapOf<String, Boolean>() }
        val downloadedBytes = remember { mutableStateMapOf<String, Long>() }
        val totalBytes = remember { mutableStateMapOf<String, Long>() }
        val jobs = remember { mutableStateMapOf<String, Job>() }
        var toDelete by remember { mutableStateOf<NetworkModel?>(null) }
        // Keeps the dialog text intact while it fades out after toDelete is cleared.
        val lastDelete = remember { mutableStateOf<NetworkModel?>(null) }
        var selectedTag by remember { mutableStateOf("") }
        var showStorageDialog by remember { mutableStateOf(false) }
        var pendingDownload by remember { mutableStateOf<NetworkModel?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            models = NetworkStore.loadCache(context)
            loading = true
            try {
                val list = withContext(Dispatchers.IO) { NetworkStore.fetchModels(context) }
                if (list.isNotEmpty()) models = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = getString(R.string.net_fetch_failed)
            }
            loading = false
        }

        fun startDownload(model: NetworkModel) {
            if (!ModelStore.hasStorageAccess(context)) {
                pendingDownload = model
                showStorageDialog = true
                return
            }
            if (jobs.containsKey(model.url)) return
            if (NetworkStore.installedFile(model).exists()) {
                downloadedTick++
                return
            }
            val job = scope.launch {
                active[model.url] = true
                var last = -1f
                try {
                    val file = NetworkStore.download(context, model) { done, total ->
                        downloadedBytes[model.url] = done
                        totalBytes[model.url] = total
                        val frac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                        if (frac >= 1f || frac - last >= 0.005f) {
                            last = frac
                            progress[model.url] = frac
                        }
                    }
                    if (file != null) {
                        downloadedTick++
                        refreshModels()
                        Toast.makeText(this@MainActivity, getString(R.string.net_download_ok, file.name), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, getString(R.string.net_download_fail, model.name), Toast.LENGTH_SHORT).show()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, getString(R.string.net_download_fail, model.name), Toast.LENGTH_SHORT).show()
                } finally {
                    active[model.url] = false
                    progress.remove(model.url)
                    downloadedBytes.remove(model.url)
                    totalBytes.remove(model.url)
                    jobs.remove(model.url)
                }
            }
            jobs[model.url] = job
        }

        fun cancelDownload(model: NetworkModel) {
            jobs[model.url]?.cancel()
            jobs.remove(model.url)
            active[model.url] = false
            progress.remove(model.url)
            downloadedBytes.remove(model.url)
            totalBytes.remove(model.url)
        }

        Box(Modifier.fillMaxSize().background(FluentTheme.colors.background.mica.base)) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.net_title),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    SubtleButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    models.isEmpty() && loading -> Text(stringResource(R.string.net_refreshing))
                    models.isEmpty() && error.isNotEmpty() -> Text(error)
                    models.isEmpty() -> Text(stringResource(R.string.net_no_models))
                    else -> {
                        val tags = remember(models) {
                            models.map { it.tag }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .sortedBy { it.substring(1).toIntOrNull() ?: Int.MAX_VALUE }
                        }
                        Column {
                            val allTags = listOf("") + tags
                            LiteFilter(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                allTags.forEach { tag ->
                                    val label = if (tag.isEmpty()) stringResource(R.string.net_all) else tag
                                    val selected = selectedTag == tag
                                    PillButton(
                                        selected = selected,
                                        onSelectedChanged = { selectedTag = if (selectedTag != tag) tag else "" },
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            val filtered = remember(models, selectedTag) {
                                if (selectedTag.isEmpty()) models
                                else models.filter { it.tag == selectedTag }
                            }
                            val listState = rememberLazyListState()
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(filtered, key = { it.url }) { model ->
                                        val isDownloaded = remember(model.name, downloadedTick) {
                                            NetworkStore.installedFile(model).exists()
                                        }
                                        val isActive = active[model.url] == true
                                        val p = progress[model.url] ?: 0f
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(12.dp)) {
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            model.name,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            if (model.tag == "human") stringResource(R.string.net_human_desc)
                                                            else stringResource(R.string.net_rating, model.rating.toInt(), model.date.take(10)),
                                                            fontSize = 12.sp,
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    if (isDownloaded) {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Text(
                                                                stringResource(R.string.net_downloaded),
                                                                fontSize = 12.sp,
                                                                modifier = Modifier.align(Alignment.CenterVertically),
                                                            )
                                                            SubtleButton(onClick = {
                                                                lastDelete.value = model
                                                                toDelete = model
                                                            }) {
                                                                Text(stringResource(R.string.delete))
                                                            }
                                                        }
                                                    } else if (isActive) {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            SubtleButton(onClick = { cancelDownload(model) }) {
                                                                Text(stringResource(R.string.net_cancel))
                                                            }
                                                            Button(
                                                                onClick = {},
                                                                disabled = true,
                                                            ) {
                                                                Text(stringResource(R.string.net_downloading, (p * 100).roundToInt()))
                                                            }
                                                        }
                                                    } else {
                                                        Button(onClick = { startDownload(model) }) {
                                                            Text(stringResource(R.string.net_download))
                                                        }
                                                    }
                                                }
                                                if (isActive) {
                                                    Spacer(Modifier.height(8.dp))
                                                    ProgressBar(
                                                        progress = p,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    val dl = downloadedBytes[model.url] ?: 0L
                                                    val tot = totalBytes[model.url] ?: 0L
                                                    Text(
                                                        if (tot > 0) "${formatSize(dl)} / ${formatSize(tot)}"
                                                        else formatSize(dl),
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                FluentVScrollbar(listState)
                            }
                        }
                    }
                }
            }

            FluentDialog(
                visible = toDelete != null,
                onDismiss = { toDelete = null },
                title = stringResource(R.string.delete_model_title),
            ) {
                val model = toDelete ?: lastDelete.value
                Text(stringResource(R.string.delete_model_confirm, model?.name ?: ""))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SubtleButton(onClick = { toDelete = null }) { Text(stringResource(R.string.back)) }
                    AccentButton(onClick = {
                        model?.let { target ->
                            val file = NetworkStore.installedFile(target)
                            if (file.delete()) {
                                downloadedTick++
                                refreshModels()
                                Toast.makeText(this@MainActivity, getString(R.string.net_deleted, file.name), Toast.LENGTH_SHORT).show()
                            }
                        }
                        toDelete = null
                    }) { Text(stringResource(R.string.delete)) }
                }
            }

            StorageAccessDialog(
                visible = showStorageDialog,
                onDismiss = { showStorageDialog = false },
                onGranted = {
                    pendingDownload?.let { startDownload(it) }
                    pendingDownload = null
                },
            )
        }
    }

    @Composable
    fun FluentVScrollbar(state: LazyListState) {
        BoxWithConstraints(Modifier.fillMaxHeight().width(8.dp)) {
            val info = state.layoutInfo
            val vis = info.visibleItemsInfo
            if (vis.isEmpty() || info.totalItemsCount <= 1) return@BoxWithConstraints
            val firstIndex = vis.first().index
            val lastIndex = vis.last().index
            val viewportItems = (lastIndex - firstIndex + 1).coerceAtLeast(1)
            if (info.totalItemsCount <= viewportItems) return@BoxWithConstraints
            val thumbHeight = (maxHeight * viewportItems / info.totalItemsCount).coerceAtLeast(16.dp)
            val scrollFraction = firstIndex.toFloat() /
                (info.totalItemsCount - viewportItems).toFloat().coerceAtLeast(1f)
            val thumbTop = (maxHeight - thumbHeight) * scrollFraction.coerceIn(0f, 1f)
            Box(
                Modifier
                    .offset { IntOffset(0, thumbTop.roundToPx()) }
                    .fillMaxWidth()
                    .height(thumbHeight)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(FluentTheme.colors.controlAlt.secondary)
            )
        }
    }

    @Composable
    fun FluentHScrollbar(state: ScrollState) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp)) {
            if (state.maxValue <= 0) return@BoxWithConstraints
            val viewport = maxWidth.value
            val content = viewport + state.maxValue.toFloat()
            val thumbWidth = maxWidth.times(viewport / content).coerceAtLeast(16.dp)
            val scrollFraction = state.value.toFloat() / state.maxValue.toFloat()
            val thumbLeft = (maxWidth - thumbWidth) * scrollFraction.coerceIn(0f, 1f)
            Box(
                Modifier
                    .offset { IntOffset(thumbLeft.roundToPx(), 0) }
                    .fillMaxHeight()
                    .width(thumbWidth)
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(FluentTheme.colors.controlAlt.secondary)
            )
        }
    }

    @Composable
    fun FluentDialog(
        visible: Boolean,
        onDismiss: () -> Unit,
        title: String,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // Use the explicit-color Card overload: the no-onClick overload paints
                // with background.layer.default, which is translucent (designed to sit
                // on Mica/Acrylic). A dialog must be opaque so it doesn't bleed through.
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)),
                ) {
                    Card(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        cardColors = CardDefaults.cardColors(
                            default = CardColor(
                                fillColor = FluentTheme.colors.background.solid.quaternary,
                                contentColor = FluentTheme.colors.text.text.primary,
                                borderBrush = SolidColor(FluentTheme.colors.stroke.card.defaultSolid),
                            ),
                        ),
                    ) {
                        Column(Modifier.padding(24.dp)) {
                            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            content()
                        }
                    }
                }
            }
        }
    }

    /** Slightly smaller than Fluent's default 14sp body text, used across the game title bars. */
    private val GameTitleBarFontSize = 13.sp

    @Composable
    private fun GameTopBar(
        busy: Boolean,
        onBack: () -> Unit,
        onSave: () -> Unit,
        onNew: () -> Unit,
        onFullscreen: () -> Unit,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubtleButton(onClick = onBack, disabled = busy) {
                Text(stringResource(R.string.back), fontSize = GameTitleBarFontSize)
            }
            val capLabel = if (visitCapContempt > 0) stringResource(R.string.visit_cap_badge, visitCapContempt) else null
            Text("$boardSize ${if (engineMode == "gpu") "· GPU" else "· CPU"}" +
                if (capLabel != null) " · $capLabel" else "", fontSize = GameTitleBarFontSize)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                SubtleButton(onClick = onSave, disabled = busy) {
                    Text(stringResource(R.string.save_game), fontSize = GameTitleBarFontSize)
                }
                SubtleButton(onClick = onNew, disabled = busy) {
                    Text(stringResource(R.string.new_game), fontSize = GameTitleBarFontSize)
                }
                FullscreenToggleButton(fullscreen = false, onClick = onFullscreen)
            }
        }
    }

    @Composable
    private fun GameStatusBlock(compact: Boolean = false) {
        val searchCandidatesSummary = if (aiShowAiPlan && searchCandidates.isNotEmpty()) {
            val visits = String.format(java.util.Locale.ROOT, "%.0f", searchCandidates.sumOf { it.visits.toDouble() })
            stringResource(R.string.search_status_inline, statusText, searchCandidates.size, visits)
        } else {
            statusText
        }
        val passText = if (aiShowAiPlan && searchCandidates.isNotEmpty()) {
            searchCandidates.firstOrNull { it.vertex == -1 }?.let { pass ->
                if (showMoveNumbers) stringResource(R.string.search_pass_share,
                    String.format(java.util.Locale.ROOT, "%.1f%%", pass.probability * 100f))
                else stringResource(R.string.pass)
            }
        } else null
        Column(Modifier.fillMaxWidth()) {
            if (!compact || searchCandidatesSummary.isNotBlank()) {
                Text(searchCandidatesSummary, modifier = Modifier.align(Alignment.CenterHorizontally),
                    textAlign = TextAlign.Center,
                    maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
            if (!compact) {
                Spacer(Modifier.height(4.dp))
                CaptureSummaryRow(Modifier.padding(horizontal = 10.dp))
            }
            if (focusStudyEnabled) {
                // Focus study reuses the same 18dp status slot so live updates never move/resize the board.
                Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
                    FocusStudyStatusRow(
                        targetLabel = focusStudyTarget?.let { board.toGtpCoord(it) },
                        candidate = focusStudyCandidate,
                        onStop = ::stopFocusStudy,
                    )
                }
            } else if (aiShowAiPlan) {
                // Reserve the pass-share row even while empty so live search updates never move the board.
                Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
                    passText?.let { text ->
                        Text(
                            text,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }

    /** Balanced black/white capture counters for the landscape information rail. */
    @Composable
    private fun CaptureSummaryRow(modifier: Modifier = Modifier) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptureChip('B', capturedBlack, Modifier.weight(1f))
            CaptureChip('W', capturedWhite, Modifier.weight(1f))
        }
    }

    @Composable
    private fun CaptureChip(color: Char, count: Int, modifier: Modifier) {
        val description = stringResource(if (color == 'B') R.string.cap_black else R.string.cap_white, count)
        Row(
            modifier.height(28.dp).clip(RoundedCornerShape(8.dp))
                .background(FluentTheme.colors.controlAlt.secondary)
                .semantics { contentDescription = description }
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(13.dp).clip(CircleShape).background(stoneColor(color))
                    .border(1.dp, if (color == 'B') Color(0xFF777777) else Color(0xFF999999), CircleShape)
            )
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.capture_badge, count), fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }

    @Composable
    private fun GameBoardStage(
        busy: Boolean,
        modifier: Modifier = Modifier,
        zoom: BoardZoom = BoardZoom.Identity,
        zoomEnabled: Boolean = false,
        onZoomChange: (BoardZoom) -> Unit = {},
    ) {
        val plan = aiPlanVertex
        val focusing = focusStudyEnabled && !busy && board.currentPlayer != engineColor
        BoardView(
            board = board,
            lastMove = lastMove,
            previewVertex = pendingHumanMove,
            aiPlanVertex = if (aiShowAiPlan && busy &&
                board.currentPlayer == engineColor &&
                plan != null && board.grid[plan] == ' '
            ) plan else null,
            onTap = { vertex -> onBoardTap(vertex) },
            // Suggestions returned by auto-analysis (or a user question) belong on the board in both
            // commentary and guide modes. Stale tips are cleared on every position change.
            tipVertices = if (aiShowCommentary) aiTipVertices else emptyList(),
            showMoveNumbers = showMoveNumbers,
            searchCandidates = when {
                aiShowAiPlan && busy && board.currentPlayer == engineColor -> searchCandidates
                // While picking a focus point, show live candidate ghosts; after picking, only the amber target remains.
                focusing && focusStudyTarget == null -> searchCandidates
                else -> emptyList()
            },
            focusVertex = if (focusing) focusStudyTarget else null,
            outerPadding = personalization.boardSpacing.dp,
            animationsEnabled = animationsEnabled,
            zoom = zoom,
            zoomEnabled = zoomEnabled,
            onZoomChange = onZoomChange,
            modifier = modifier.then(
                if (personalization.hasBackground) {
                    Modifier.graphicsLayer { alpha = personalization.boardAlpha }
                } else {
                    Modifier
                }
            ),
        )
    }

    @Composable
    private fun GameActionRow(
        busy: Boolean,
        tools: @Composable () -> Unit = {},
        onPass: () -> Unit = { humanPass() },
        onUndo: () -> Unit = { undo() },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onPass, modifier = Modifier.weight(1f), disabled = busy) {
                Text(stringResource(R.string.pass))
            }
            SubtleButton(onClick = onUndo, modifier = Modifier.weight(1f), disabled = busy) {
                Text(stringResource(R.string.undo))
            }
            tools()
        }
    }

    /** Compact right-hand pane for unfolded/tablet/landscape windows: board stays visible while AI updates. */
    @Composable
    private fun GameWideSidePanel(
        busy: Boolean,
        guideMode: Boolean,
        onToggleGuide: (Boolean) -> Unit,
        landscape: Boolean = false,
        tools: @Composable () -> Unit = {},
        onPass: () -> Unit = { humanPass() },
        onUndo: () -> Unit = { undo() },
    ) {
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).then(
                if (landscape) Modifier else Modifier.padding(bottom = 8.dp)
            ),
        ) {
            if (!landscape) Spacer(Modifier.height(8.dp))
            if (landscape) {
                GameActionRow(busy, onPass = onPass, onUndo = onUndo)
                Spacer(Modifier.height(8.dp))
            }
            GameStatusBlock(compact = landscape)
            Spacer(Modifier.height(8.dp))
            if (gameActive && aiShowCommentary) {
                AiCommentaryPanel(
                    commentary = aiCommentary,
                    loading = aiAnalyzing,
                    visible = true,
                    chatHistory = aiChatHistory,
                    pendingQuestion = pendingAiQuestion,
                    guideMode = guideMode,
                    onToggleGuide = onToggleGuide,
                    onAskQuestion = ::askAiQuestion,
                    onClearChat = {
                        aiChatHistory = emptyList()
                        aiTipVertices = emptyList()
                    },
                    compactHeader = landscape,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (gameActive && !landscape) {
                PkWinrateBar()
                Spacer(Modifier.height(8.dp))
            }
            if (!landscape) GameActionRow(busy, tools, onPass = onPass, onUndo = onUndo)
        }
    }

    @Composable
    fun GameScreen() {
        val busy by engineBusy.collectAsState()
        var showExitConfirm by remember { mutableStateOf(false) }
        var showNewConfirm by remember { mutableStateOf(false) }
        var showLogs by rememberSaveable { mutableStateOf(false) }
        var showReview by rememberSaveable { mutableStateOf(false) }
        var showPassConfirm by remember { mutableStateOf(false) }
        var showUndoConfirm by remember { mutableStateOf(false) }
        var undoDontAskAgain by remember { mutableStateOf(false) }
        var fullscreen by rememberSaveable { mutableStateOf(false) }
        var boardZoom by remember { mutableStateOf(BoardZoom.Identity) }
        val requestPass: () -> Unit = { if (!busy) showPassConfirm = true }
        val requestUndo: () -> Unit = {
            if (!busy) {
                if (undoConfirmSuppressed) {
                    undo()
                } else {
                    undoDontAskAgain = false
                    showUndoConfirm = true
                }
            }
        }
        var guideMode by remember { mutableStateOf(false) }
        val pagerState = rememberPagerState(pageCount = { 2 })
        val enterFullscreen: () -> Unit = {
            // Entering fullscreen leaves the study tools behind: close focus study (and its
            // pending picker) so the minimal board-only view never stays in focus-selection mode.
            dismissFocusStudyDialog()
            stopFocusStudy()
            guideMode = false
            boardZoom = BoardZoom.Identity
            fullscreen = true
        }
        val exitFullscreen: () -> Unit = {
            fullscreen = false
            boardZoom = BoardZoom.Identity
        }
        // Portrait keeps the fullscreen toggle in the top bar; the landscape rail has no top bar,
        // so its toolbar (BoardTools) renders the extra toggle itself.
        val tools: @Composable (Boolean) -> Unit = { includeFullscreen ->
            val focusAvailable = gameActive && !busy && !replayingSave && board.currentPlayer != engineColor
            BoardTools(showMoveNumbers, ::updateShowMoveNumbers, review = {
                if (!busy && currentPv.isEmpty()) startHumanPositionAnalysis()
                showReview = true
            }, logs = { showLogs = true },
                focusActive = focusStudyEnabled,
                focusAvailable = focusAvailable || focusStudyEnabled,
                onFocus = { if (focusStudyEnabled) stopFocusStudy() else requestFocusStudy() },
                showFullscreen = includeFullscreen,
                fullscreen = fullscreen,
                onFullscreen = enterFullscreen,
            )
        }
        HideSystemBarsInFullscreen(fullscreen)

        BackHandler(enabled = gameActive && !showLogs && !showReview) {
            if (fullscreen) {
                exitFullscreen()
            } else if (guideMode) {
                guideMode = false
            } else if (focusStudyEnabled) {
                stopFocusStudy()
            } else if (!busy) {
                showExitConfirm = true
            }
        }

        LaunchedEffect(gameActive) {
            while (gameActive) {
                delay(200)
                gameElapsedMs += 200
                val thinker = if (engineBusy.value) 'A' else 'H'
                if (thinker != currentThinker) {
                    currentThinker = thinker
                    if (thinker == 'A') aiThinkMs = 0 else humanThinkMs = 0
                }
                if (thinker == 'A') aiThinkMs += 200 else humanThinkMs += 200
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Use the real Compose window constraints, so unfolding, folding, rotation and multi-window
            // all switch layout without relying on a particular Samsung hinge/device model.
            val twoPane = GameLayoutPolicy.modeFor(maxWidth.value, maxHeight.value) == GameLayoutMode.TWO_PANE
            val landscape = twoPane && maxWidth > maxHeight
            LaunchedEffect(guideMode, twoPane) {
                if (!twoPane) pagerState.animateScrollToPage(if (guideMode) 1 else 0,
                    animationSpec = tween(360, easing = FastOutSlowInEasing))
            }
            val railWidth = ((maxWidth - maxHeight) / 2).coerceAtLeast(minOf(150.dp, maxWidth * .27f))
            val boardOnly = GameChromePolicy.boardOnly(fullscreen, hideBoardButtonsDuringPlay)
            if (boardOnly) {
                // Minimal play view: the board fills the window and the only overlay is the
                // fullscreen toggle (plus a zoom reset chip while a fullscreen zoom is active).
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    GameBoardStage(
                        busy = busy,
                        modifier = Modifier.fillMaxSize(),
                        zoom = boardZoom,
                        zoomEnabled = GameChromePolicy.zoomEnabled(fullscreen),
                        onZoomChange = { boardZoom = it },
                    )
                    Column(
                        Modifier.align(Alignment.TopEnd).padding(12.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FullscreenOverlayButton(
                            fullscreen = fullscreen,
                            onClick = { if (fullscreen) exitFullscreen() else enterFullscreen() },
                        )
                        if (fullscreen && boardZoom.isZoomed) {
                            BoardZoomResetChip(
                                scale = boardZoom.scale,
                                onClick = { boardZoom = BoardZoom.Identity },
                            )
                        }
                    }
                }
            } else {
            // Landscape needs only the status-bar safe inset; portrait keeps all gesture/navigation insets.
            Column(Modifier.fillMaxSize().then(
                if (landscape) Modifier.statusBarsPadding() else Modifier.safeDrawingPadding()
            )) {
                if (!landscape) GameTopBar(
                    busy = busy,
                    onBack = {
                        if (guideMode) guideMode = false else if (!busy) showExitConfirm = true
                    },
                    onSave = { saveGame() },
                    onNew = { showNewConfirm = true },
                    onFullscreen = enterFullscreen,
                )
                if (twoPane) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        if (landscape) {
                            Column(Modifier.width(railWidth).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    SubtleButton(onClick = { if (guideMode) guideMode = false else showExitConfirm = true }, disabled = busy) {
                                        Text(stringResource(R.string.back), fontSize = GameTitleBarFontSize)
                                    }
                                    val capLabel = if (visitCapContempt > 0) stringResource(R.string.visit_cap_badge, visitCapContempt) else null
                                    Text("$boardSize · ${engineMode.uppercase()}" +
                                        if (capLabel != null) " · $capLabel" else "", style = FluentTheme.typography.caption,
                                        fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
                                }
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) { tools(true) }
                                PkWinrateBar(compact = true)
                                CaptureSummaryRow()
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    SubtleButton(onClick = { saveGame() }, disabled = busy, modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.save_game))
                                    }
                                    SubtleButton(onClick = { showNewConfirm = true }, disabled = busy, modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.new_game))
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            GameBoardStage(busy = busy, modifier = Modifier.fillMaxWidth().weight(1f))
                        }
                        Column((if (landscape) Modifier.width(railWidth) else Modifier.weight(1f)).fillMaxHeight()) {
                            if (guideMode && !landscape) {
                                AiGuideScreen(
                                    commentary = aiCommentary,
                                    loading = aiAnalyzing,
                                    chatHistory = aiChatHistory,
                                    pendingQuestion = pendingAiQuestion,
                                    guideMode = guideMode,
                                    onToggleGuide = { guideMode = it },
                                    onAskQuestion = ::askGlobalQuestion,
                                    onClearChat = {
                                        aiChatHistory = emptyList()
                                        aiTipVertices = emptyList()
                                    },
                                    rawRequest = aiRawRequest,
                                    rawResponse = aiRawResponse,
                                )
                            } else if (!guideMode) {
                                GameWideSidePanel(
                                    busy = busy,
                                    guideMode = guideMode,
                                    onToggleGuide = { guideMode = it },
                                    landscape = landscape,
                                    tools = { tools(false) },
                                    onPass = requestPass,
                                    onUndo = requestUndo,
                                )
                            }
                        }
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f),
                        userScrollEnabled = guideMode,
                    ) { page ->
                        if (page == 0) {
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                // The board size depends only on the page's stable constraints, never on changing
                                // status text or AI commentary, so a move can no longer make it grow or shrink.
                                val boardSide = minOf(maxWidth, maxOf(180.dp, maxHeight - 216.dp))
                                Column(Modifier.fillMaxSize()) {
                                    GameStatusBlock()
                                    Spacer(Modifier.height(4.dp))
                                    GameBoardStage(
                                        busy = busy,
                                        modifier = Modifier.size(boardSide).align(Alignment.CenterHorizontally),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    GameActionRow(busy, { tools(false) }, onPass = requestPass, onUndo = requestUndo)
                                    if (gameActive) {
                                        // Commentary gets the remaining height and scrolls inside it; its loading
                                        // indicator, bubbles and AI replies can no longer resize the board above.
                                        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) {
                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = !guideMode && aiShowCommentary,
                                                enter = fadeIn(tween(450, easing = FastOutSlowInEasing)) + slideInVertically(tween(450, easing = FastOutSlowInEasing)) { it / 2 },
                                                exit = fadeOut(tween(350, easing = FastOutSlowInEasing)) + slideOutVertically(tween(350, easing = FastOutSlowInEasing)) { it / 2 },
                                                modifier = Modifier.fillMaxSize(),
                                            ) {
                                                Column(
                                                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                                ) {
                                                    AiCommentaryPanel(
                                                        commentary = aiCommentary,
                                                        loading = aiAnalyzing,
                                                        visible = true,
                                                        chatHistory = aiChatHistory,
                                                        pendingQuestion = pendingAiQuestion,
                                                        guideMode = guideMode,
                                                        onToggleGuide = { guideMode = it },
                                                        onAskQuestion = ::askAiQuestion,
                                                        onClearChat = {
                                                            aiChatHistory = emptyList()
                                                            aiTipVertices = emptyList()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        PkWinrateBar()
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                            }
                        } else {
                            AiGuideScreen(
                                commentary = aiCommentary,
                                loading = aiAnalyzing,
                                chatHistory = aiChatHistory,
                                pendingQuestion = pendingAiQuestion,
                                guideMode = guideMode,
                                onToggleGuide = { guideMode = it },
                                onAskQuestion = ::askGlobalQuestion,
                                onClearChat = {
                                    aiChatHistory = emptyList()
                                    aiTipVertices = emptyList()
                                },
                                rawRequest = aiRawRequest,
                                rawResponse = aiRawResponse,
                            )
                        }
                    }
                }
            }
            // In landscape the guide opens its own full-screen page (as on portrait), rather than
            // squeezing the conversation into the narrow analysis rail beside the board.
            AnimatedVisibility(
                visible = landscape && guideMode,
                enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(180)),
                exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160)),
            ) {
                Box(
                    Modifier.fillMaxSize().background(FluentTheme.colors.background.mica.base)
                        .pointerInput(Unit) {
                            awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                        }
                        .safeDrawingPadding()
                ) {
                    AiGuideScreen(
                        commentary = aiCommentary,
                        loading = aiAnalyzing,
                        chatHistory = aiChatHistory,
                        pendingQuestion = pendingAiQuestion,
                        guideMode = guideMode,
                        onToggleGuide = { guideMode = it },
                        onAskQuestion = ::askGlobalQuestion,
                        onClearChat = {
                            aiChatHistory = emptyList()
                            aiTipVertices = emptyList()
                        },
                        rawRequest = aiRawRequest,
                        rawResponse = aiRawResponse,
                    )
                }
            }
            }
        }

        GameReviewScreen(showReview, boardSize, board.moves.toList(), blackRates, currentPv) { showReview = false }
        EngineDiagnosticsScreen(showLogs, engine) { showLogs = false }
        FocusStudySetupDialog(
            visible = showFocusStudyDialog,
            initialProbability = focusStudyProbability,
            onDismiss = ::dismissFocusStudyDialog,
            onStart = ::beginFocusStudy,
        )
        ContentDialog(
            title = stringResource(R.string.exit_game_confirm_title),
            visible = showExitConfirm,
            size = DialogSize.Max,
            primaryButtonText = stringResource(R.string.exit_game_confirm_primary),
            closeButtonText = stringResource(R.string.exit_game_confirm_close),
            onButtonClick = { button ->
                showExitConfirm = false
                when (button) {
                    ContentDialogButton.Primary -> newGame()
                    else -> {}
                }
            },
            content = {
                Text(stringResource(R.string.exit_game_confirm_message))
            },
        )
        ContentDialog(
            title = stringResource(R.string.new_game_confirm_title),
            visible = showNewConfirm,
            size = DialogSize.Max,
            primaryButtonText = stringResource(R.string.new_game_confirm_primary),
            closeButtonText = stringResource(R.string.new_game_confirm_close),
            onButtonClick = { button ->
                showNewConfirm = false
                when (button) {
                    ContentDialogButton.Primary -> if (!busy) newGame()
                    else -> {}
                }
            },
            content = {
                Text(stringResource(R.string.new_game_confirm_message))
            },
        )
        ContentDialog(
            title = stringResource(R.string.pass_confirm_title),
            visible = showPassConfirm,
            size = DialogSize.Max,
            primaryButtonText = stringResource(R.string.pass),
            closeButtonText = stringResource(R.string.cancel),
            onButtonClick = { button ->
                showPassConfirm = false
                when (button) {
                    ContentDialogButton.Primary -> if (!busy) humanPass()
                    else -> {}
                }
            },
            content = {
                Text(stringResource(R.string.pass_confirm_message))
            },
        )
        ContentDialog(
            title = stringResource(R.string.undo_confirm_title),
            visible = showUndoConfirm,
            size = DialogSize.Max,
            primaryButtonText = stringResource(R.string.undo),
            closeButtonText = stringResource(R.string.cancel),
            onButtonClick = { button ->
                showUndoConfirm = false
                when (button) {
                    ContentDialogButton.Primary -> {
                        if (undoDontAskAgain) undoConfirmSuppressed = true
                        if (!busy) undo()
                    }
                    else -> {}
                }
            },
            content = {
                Column {
                    Text(stringResource(R.string.undo_confirm_message))
                    Spacer(Modifier.height(12.dp))
                    CheckBox(
                        undoDontAskAgain,
                        stringResource(R.string.undo_confirm_dont_ask),
                        onCheckStateChange = { undoDontAskAgain = it },
                    )
                }
            },
        )
    }

    @Composable
    private fun PkWinrateBar(compact: Boolean = false) {
        val humanColor = if (engineColor == 'W') 'B' else 'W'
        val aiColor = engineColor
        val dark = when (themePreference) {
            2 -> true
            1 -> false
            else -> isSystemInDarkTheme()
        }
        val currentWinrate = winrate
        val humanWin = when {
            currentWinrate == null -> 0.5f
            humanColor == 'B' -> currentWinrate.coerceIn(0f, 1f)
            else -> 1f - currentWinrate.coerceIn(0f, 1f)
        }
        val humanPctText = formatWinratePct(humanWin)
        val aiPctText = formatWinratePct(1f - humanWin)
        val players: @Composable RowScope.() -> Unit = {
            PkSide(humanColor, false, humanThinkMs, dark, Modifier.weight(1f))
            PkSide(aiColor, true, aiThinkMs, dark, Modifier.weight(1f))
        }
        if (compact) Row(Modifier.fillMaxWidth(), content = players)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (compact) 6.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!compact) PkSide(
                color = humanColor,
                isAi = false,
                thinkMs = humanThinkMs,
                dark = dark,
                modifier = Modifier.weight(1f),
            )
            Column(Modifier.weight(1.6f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(humanPctText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(aiPctText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().height(10.dp)
                        .background(Color(0x20000000), RoundedCornerShape(5.dp))
                ) {
                    Box(
                        Modifier.fillMaxWidth(humanWin.coerceIn(0f, 1f)).fillMaxHeight()
                            .align(Alignment.CenterStart)
                            .background(stoneColor(humanColor), RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp))
                    )
                    Box(
                        Modifier.fillMaxWidth((1f - humanWin).coerceIn(0f, 1f)).fillMaxHeight()
                            .align(Alignment.CenterEnd)
                            .background(stoneColor(aiColor), RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
                    )
                }
                Spacer(Modifier.height(4.dp))
                val leadText = scoreLead?.let { lead ->
                    val humanLead = if (humanColor == 'B') lead else -lead
                    val absLead = String.format("%.1f", kotlin.math.abs(humanLead))
                    when {
                        humanLead > 0.05f -> stringResource(R.string.lead_ahead, absLead)
                        humanLead < -0.05f -> stringResource(R.string.lead_behind, absLead)
                        else -> stringResource(R.string.lead_even)
                    }
                } ?: "-"
                Text(
                    stringResource(R.string.ai_moves_score, board.moves.size, leadText),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Text(
                    stringResource(R.string.game_time, formatClock(gameElapsedMs)),
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            if (!compact) PkSide(
                color = aiColor,
                isAi = true,
                thinkMs = aiThinkMs,
                dark = dark,
                modifier = Modifier.weight(1f),
            )
        }
    }

    @Composable
    private fun PkSide(color: Char, isAi: Boolean, thinkMs: Long, dark: Boolean, modifier: Modifier) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            PlayerIdentity(isAi)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape)
                    .background(stoneColor(color))
                    .border(1.5.dp, stoneBorder(color, dark), CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(if (color == 'B') R.string.side_black else R.string.side_white), fontSize = 11.sp)
            }
            Spacer(Modifier.height(2.dp))
            Text(formatClock(thinkMs), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    private fun stoneColor(color: Char): Color =
        if (color == 'B') Color(0xFF1B1B1B) else Color(0xFFE8E8E8)

    /** Contrast ring so stones stay visible: dark theme outlines black, light theme outlines white. */
    private fun stoneBorder(color: Char, dark: Boolean): Color =
        if (dark) {
            if (color == 'B') Color(0xFFFFFFFF) else Color(0x22000000)
        } else {
            if (color == 'B') Color(0x44000000) else Color(0xFF666666)
        }

    private fun formatClock(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun formatSize(bytes: Long): String =
        when {
            bytes >= 1L shl 30 -> "%.1f GB".format(bytes.toDouble() / (1L shl 30))
            bytes >= 1L shl 20 -> "%.1f MB".format(bytes.toDouble() / (1L shl 20))
            else -> "%.1f KB".format(bytes.toDouble() / 1024)
        }
}

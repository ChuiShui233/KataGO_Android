package com.chuishui.katago

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import io.github.composefluent.FluentTheme
import io.github.composefluent.ProvideTextStyle
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.FluentDialog
import io.github.composefluent.component.Icon
import io.github.composefluent.component.Slider
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.icons.Icons
import io.github.composefluent.icons.filled.ChatMultiple
import io.github.composefluent.icons.filled.ChevronRight
import io.github.composefluent.icons.filled.Copy
import io.github.composefluent.icons.filled.Document
import io.github.composefluent.icons.filled.Flag
import io.github.composefluent.icons.filled.Flash
import io.github.composefluent.icons.filled.Heart
import io.github.composefluent.icons.filled.Home
import io.github.composefluent.icons.filled.Info
import io.github.composefluent.icons.filled.Person
import io.github.composefluent.icons.filled.Play
import io.github.composefluent.icons.filled.Search
import io.github.composefluent.icons.filled.Save
import io.github.composefluent.icons.filled.Settings
import io.github.composefluent.icons.filled.Search
import io.github.composefluent.icons.filled.Settings
import io.github.composefluent.surface.Card
import com.chuishui.katago.config.CustomParamsStore
import com.chuishui.katago.config.GpuFp16Setting
import com.chuishui.katago.save.AutoSavePolicy
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    enginePreference: Int,
    onEnginePreferenceChange: (Int) -> Unit,
    forceGpu: Boolean,
    onForceGpuChange: (Boolean) -> Unit,
    gpuDisabled: Boolean,
    onResetGpuCrash: () -> Unit,
    showStartupLogs: Boolean,
    onShowStartupLogsChange: (Boolean) -> Unit,
    clvkInstalled: Boolean,
    isBuiltinClvk: Boolean = false,
    maxVisits: Int,
    onMaxVisitsChange: (Int) -> Unit,
    maxTimeSec: Float,
    onMaxTimeSecChange: (Float) -> Unit,
    numThreads: Int,
    onNumThreadsChange: (Int) -> Unit,
    analysisPVLen: Int,
    onAnalysisPVLenChange: (Int) -> Unit,
    nnMaxBatchSize: Int,
    onNnMaxBatchSizeChange: (Int) -> Unit,
    visitCapContempt: Int,
    onVisitCapContemptChange: (Int) -> Unit,
    allowResignation: Boolean,
    onAllowResignationChange: (Boolean) -> Unit,
    ponderingEnabled: Boolean,
    onPonderingEnabledChange: (Boolean) -> Unit,
    stoneSoundEnabled: Boolean,
    onStoneSoundEnabledChange: (Boolean) -> Unit,
    animationsEnabled: Boolean,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    hideBoardButtonsDuringPlay: Boolean,
    onHideBoardButtonsDuringPlayChange: (Boolean) -> Unit,
    autoSaveEnabled: Boolean,
    onAutoSaveEnabledChange: (Boolean) -> Unit,
    autoSaveInterval: Int,
    onAutoSaveIntervalChange: (Int) -> Unit,
    autoCopyTuneFiles: Boolean,
    onAutoCopyTuneFilesChange: (Boolean) -> Unit,
    forceGpuFp16: Boolean,
    onForceGpuFp16Change: (Boolean) -> Unit,
    customAnalysisParams: Boolean,
    onCustomAnalysisParamsChange: (Boolean) -> Unit,
    customTuningParams: Boolean,
    onCustomTuningParamsChange: (Boolean) -> Unit,
    customTuningFileExists: Boolean,
    onImportCustomTuning: (Uri) -> Unit,
    themePreference: Int,
    onThemePreferenceChange: (Int) -> Unit,
    languagePreference: String,
    onLanguagePreferenceChange: (String) -> Unit,
    languageChangeEnabled: Boolean,
    openClImportStatus: Pair<Boolean, String>?,
    settingsRefreshTick: Int,
    onSettingsRefreshTickChange: () -> Unit,
    onOpenClSetup: () -> Unit,
    recreate: () -> Unit,
    onRestoreDefaults: () -> Unit,
    onExportConfig: (Context, Uri) -> Unit,
    onImportConfig: (Context, Uri) -> Unit,
    aiAssistantEnabled: Boolean,
    onAiAssistantEnabledChange: (Boolean) -> Unit,
    aiSettings: AiSettingsUiState,
    onAiGlobalChange: (com.chuishui.katago.ai.config.AiGlobalSettings) -> Unit,
    aiConfigOf: (String) -> com.chuishui.katago.ai.config.AiProviderConfig,
    onAiSaveProvider: (com.chuishui.katago.ai.config.AiProviderConfig) -> Unit,
    onAiDeleteProvider: (String) -> Unit,
    onAiTestProvider: (String) -> Unit,
    onAiTestDraft: (com.chuishui.katago.ai.config.AiProviderConfig) -> Unit,
    personalization: com.chuishui.katago.config.PersonalizationSettings,
    onPersonalizationChange: (com.chuishui.katago.config.PersonalizationSettings) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("katago", Context.MODE_PRIVATE) }
    fun saveInt(key: String, value: Int) { prefs.edit().putInt(key, value).apply() }
    fun saveFloat(key: String, value: Float) { prefs.edit().putFloat(key, value).apply() }
    fun saveBool(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    fun saveString(key: String, value: String) { prefs.edit().putString(key, value).apply() }

    var selectedCategory by remember { mutableIntStateOf(-1) }
    var showReinstallConfirm by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = LocalMainPageActive.current && selectedCategory != -1) {
        selectedCategory = -1
    }

    Box(Modifier.fillMaxSize()) {
        val transitionDuration = 300
        val forwardSpec = slideInHorizontally(tween(transitionDuration)) { it } + fadeIn(tween(transitionDuration)) togetherWith
                slideOutHorizontally(tween(transitionDuration)) { -it / 3 } + fadeOut(tween(transitionDuration))
        val backSpec = slideInHorizontally(tween(transitionDuration)) { -it / 3 } + fadeIn(tween(transitionDuration)) togetherWith
                slideOutHorizontally(tween(transitionDuration)) { it } + fadeOut(tween(transitionDuration))

        AnimatedContent(
            targetState = selectedCategory,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (targetState > initialState) forwardSpec else backSpec
            },
            label = "settings-nav",
        ) { category ->
            when (category) {
                -1 -> SettingsMainPage(
                    isBuiltinClvk = isBuiltinClvk,
                    onSelectCategory = { selectedCategory = it },
                )
                0 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_engine),
                    onBack = { selectedCategory = -1 },
                ) {
                    EngineSettingsContent(
                        enginePreference = enginePreference,
                        onEnginePreferenceChange = onEnginePreferenceChange,
                        forceGpu = forceGpu,
                        onForceGpuChange = onForceGpuChange,
                        gpuDisabled = gpuDisabled,
                        onResetGpuCrash = onResetGpuCrash,
                        showStartupLogs = showStartupLogs,
                        onShowStartupLogsChange = onShowStartupLogsChange,
                        clvkInstalled = clvkInstalled,
                        autoCopyTuneFiles = autoCopyTuneFiles,
                        onAutoCopyTuneFilesChange = onAutoCopyTuneFilesChange,
                        forceGpuFp16 = forceGpuFp16,
                        onForceGpuFp16Change = onForceGpuFp16Change,
                        customTuningParams = customTuningParams,
                        onCustomTuningParamsChange = onCustomTuningParamsChange,
                        customTuningFileExists = customTuningFileExists,
                        onImportCustomTuning = onImportCustomTuning,
                        saveInt = ::saveInt,
                        saveBool = ::saveBool,
                    )
                }
                1 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_ai),
                    onBack = { selectedCategory = -1 },
                ) {
                    AiSettingsContent(
                        aiAssistantEnabled = aiAssistantEnabled,
                        onAiAssistantEnabledChange = {
                            onAiAssistantEnabledChange(it)
                            saveBool("ai_assistant_enabled", it)
                        },
                        aiSettings = aiSettings,
                        onAiGlobalChange = onAiGlobalChange,
                        aiConfigOf = aiConfigOf,
                        onAiSaveProvider = onAiSaveProvider,
                        onAiDeleteProvider = onAiDeleteProvider,
                        onAiTestProvider = onAiTestProvider,
                        onAiTestDraft = onAiTestDraft,
                    )
                }
                2 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_analysis),
                    onBack = { selectedCategory = -1 },
                ) {
                    AnalysisSettingsContent(
                        enginePreference = enginePreference,
                        customAnalysisParams = customAnalysisParams,
                        onCustomAnalysisParamsChange = onCustomAnalysisParamsChange,
                        maxVisits = maxVisits,
                        onMaxVisitsChange = onMaxVisitsChange,
                        maxTimeSec = maxTimeSec,
                        onMaxTimeSecChange = onMaxTimeSecChange,
                        numThreads = numThreads,
                        onNumThreadsChange = onNumThreadsChange,
                        analysisPVLen = analysisPVLen,
                        onAnalysisPVLenChange = onAnalysisPVLenChange,
                        nnMaxBatchSize = nnMaxBatchSize,
                        onNnMaxBatchSizeChange = onNnMaxBatchSizeChange,
                        visitCapContempt = visitCapContempt,
                        onVisitCapContemptChange = onVisitCapContemptChange,
                        settingsRefreshTick = settingsRefreshTick,
                        onSettingsRefreshTickChange = onSettingsRefreshTickChange,
                        saveInt = ::saveInt,
                        saveFloat = ::saveFloat,
                        saveBool = ::saveBool,
                    )
                }
                3 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_game),
                    onBack = { selectedCategory = -1 },
                ) {
                    GameSettingsContent(
                        allowResignation = allowResignation,
                        onAllowResignationChange = onAllowResignationChange,
                        ponderingEnabled = ponderingEnabled,
                        onPonderingEnabledChange = onPonderingEnabledChange,
                        stoneSoundEnabled = stoneSoundEnabled,
                        onStoneSoundEnabledChange = onStoneSoundEnabledChange,
                        animationsEnabled = animationsEnabled,
                        onAnimationsEnabledChange = onAnimationsEnabledChange,
                        hideBoardButtonsDuringPlay = hideBoardButtonsDuringPlay,
                        onHideBoardButtonsDuringPlayChange = onHideBoardButtonsDuringPlayChange,
                        autoSaveEnabled = autoSaveEnabled,
                        onAutoSaveEnabledChange = onAutoSaveEnabledChange,
                        autoSaveInterval = autoSaveInterval,
                        onAutoSaveIntervalChange = onAutoSaveIntervalChange,
                        showAiPlan = aiSettings.global.showAiPlan,
                        onShowAiPlanChange = { onAiGlobalChange(aiSettings.global.copy(showAiPlan = it)) },
                        saveBool = ::saveBool,
                        saveInt = ::saveInt,
                    )
                }
                4 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_ui),
                    onBack = { selectedCategory = -1 },
                ) {
                    UiSettingsContent(
                        themePreference = themePreference,
                        onThemePreferenceChange = onThemePreferenceChange,
                        languagePreference = languagePreference,
                        onLanguagePreferenceChange = onLanguagePreferenceChange,
                        languageChangeEnabled = languageChangeEnabled,
                        recreate = recreate,
                        saveInt = ::saveInt,
                        saveString = ::saveString,
                        personalization = personalization,
                        onPersonalizationChange = onPersonalizationChange,
                    )
                }
                5 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_backup),
                    onBack = { selectedCategory = -1 },
                ) {
                    BackupSettingsContent(
                        onRestoreDefaults = onRestoreDefaults,
                        onExportConfig = onExportConfig,
                        onImportConfig = onImportConfig,
                        context = context,
                        onShowRestoreConfirm = { showRestoreConfirm = true },
                    )
                }
                6 -> if (isBuiltinClvk) {
                    SettingsSubPage(
                        title = stringResource(R.string.settings_cat_opencl),
                        onBack = { selectedCategory = -1 },
                    ) {
                        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("内置完整驱动", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "当前版本已内置完整 Vulkan 驱动 (libOpenCL.so)，无需手动下载或导入。",
                                    fontSize = 12.sp,
                                    color = FluentTheme.colors.text.text.secondary,
                                )
                            }
                        }
                    }
                } else {
                    SettingsSubPage(
                        title = stringResource(R.string.settings_cat_opencl),
                        onBack = { selectedCategory = -1 },
                    ) {
                        OpenClSettingsContent(
                            clvkInstalled = clvkInstalled,
                            openClImportStatus = openClImportStatus,
                            onOpenClSetup = onOpenClSetup,
                            onShowReinstallConfirm = { showReinstallConfirm = true },
                        )
                    }
                }
                7 -> SettingsSubPage(
                    title = stringResource(R.string.settings_cat_about),
                    onBack = { selectedCategory = -1 },
                ) {
                    AboutContent()
                }
            }
        }

        FluentDialog(
            visible = showReinstallConfirm,
            onDismiss = { showReinstallConfirm = false },
            title = stringResource(R.string.opencl_reinstall_title),
        ) {
            Text(stringResource(R.string.opencl_reinstall_message))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { showReinstallConfirm = false }) {
                    Text(stringResource(R.string.opencl_reinstall_exit))
                }
                AccentButton(onClick = {
                    showReinstallConfirm = false
                    onOpenClSetup()
                }) {
                    Text(stringResource(R.string.opencl_reinstall_continue))
                }
            }
        }

        FluentDialog(
            visible = showRestoreConfirm,
            onDismiss = { showRestoreConfirm = false },
            title = stringResource(R.string.restore_defaults_title),
        ) {
            Text(stringResource(R.string.restore_defaults_confirm))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { showRestoreConfirm = false }) { Text(stringResource(R.string.cancel)) }
                AccentButton(onClick = {
                    showRestoreConfirm = false
                    onRestoreDefaults()
                }) { Text(stringResource(R.string.restore_defaults_label)) }
            }
        }
    }
}

private enum class SettingCategory(
    val titleRes: Int,
    val hintRes: Int,
    val icon: @Composable () -> Unit,
) {
    ENGINE(R.string.settings_cat_engine, R.string.settings_cat_engine_hint, { Icon(Icons.Filled.Flash, null) }),
    AI(R.string.settings_cat_ai, R.string.settings_cat_ai_hint, { Icon(Icons.Filled.Search, null) }),
    ANALYSIS(R.string.settings_cat_analysis, R.string.settings_cat_analysis_hint, { Icon(Icons.Filled.Document, null) }),
    GAME(R.string.settings_cat_game, R.string.settings_cat_game_hint, { Icon(Icons.Filled.Flag, null) }),
    UI(R.string.settings_cat_ui, R.string.settings_cat_ui_hint, { Icon(Icons.Filled.Settings, null) }),
    BACKUP(R.string.settings_cat_backup, R.string.settings_cat_backup_hint, { Icon(Icons.Filled.Copy, null) }),
    OPENCL(R.string.settings_cat_opencl, R.string.settings_cat_opencl_hint, { Icon(Icons.Filled.Flash, null) }),
    ABOUT(R.string.settings_cat_about, R.string.settings_cat_about_hint, { Icon(Icons.Filled.Info, null) }),
}

@Composable
private fun SettingsMainPage(isBuiltinClvk: Boolean, onSelectCategory: (Int) -> Unit) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .overscroll(rememberOverscrollEffect())
            .verticalScroll(scrollState)
            .padding(bottom = LocalBottomBarHeight.current)
            .padding(16.dp)
    ) {
        Text(stringResource(R.string.settings_title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        SettingCategory.entries.forEachIndexed { index, category ->
            if (isBuiltinClvk && category == SettingCategory.OPENCL) return@forEachIndexed
            CategoryCard(
                title = stringResource(category.titleRes),
                hint = stringResource(category.hintRes),
                icon = category.icon,
                onClick = { onSelectCategory(index) },
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CategoryCard(
    title: String,
    hint: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier
                .heightIn(min = 60.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .defaultMinSize(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    Text(hint, fontSize = 12.sp)
                }
            }
            Icon(
                Icons.Filled.ChevronRight,
                null,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(16.dp),
                tint = FluentTheme.colors.text.text.secondary,
            )
        }
    }
}

@Composable
private fun SettingsSubPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .overscroll(rememberOverscrollEffect())
            .verticalScroll(scrollState)
            .padding(bottom = LocalBottomBarHeight.current)
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBack,
                )
                .padding(vertical = 4.dp),
        ) {
            Icon(
                Icons.Filled.ChevronRight,
                null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
private fun EngineSettingsContent(
    enginePreference: Int,
    onEnginePreferenceChange: (Int) -> Unit,
    forceGpu: Boolean,
    onForceGpuChange: (Boolean) -> Unit,
    gpuDisabled: Boolean,
    onResetGpuCrash: () -> Unit,
    showStartupLogs: Boolean,
    onShowStartupLogsChange: (Boolean) -> Unit,
    clvkInstalled: Boolean,
    autoCopyTuneFiles: Boolean,
    onAutoCopyTuneFilesChange: (Boolean) -> Unit,
    forceGpuFp16: Boolean,
    onForceGpuFp16Change: (Boolean) -> Unit,
    customTuningParams: Boolean,
    onCustomTuningParamsChange: (Boolean) -> Unit,
    customTuningFileExists: Boolean,
    onImportCustomTuning: (Uri) -> Unit,
    saveInt: (String, Int) -> Unit,
    saveBool: (String, Boolean) -> Unit,
) {
    val tuningPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportCustomTuning(uri)
    }
    val tuningPath = "${CustomParamsStore.DIR_NAME}/${CustomParamsStore.TUNING_FILE}"
    Text(stringResource(R.string.engine_label), fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    val engineNames = listOf(
        stringResource(R.string.engine_auto),
        stringResource(R.string.engine_gpu),
        stringResource(R.string.engine_cpu),
    )
    ComboBox(
        items = engineNames,
        selected = enginePreference,
        disabled = forceGpu,
        onSelectionChange = { index, _ ->
            if (index == 1 && (!clvkInstalled || (gpuDisabled && !forceGpu))) return@ComboBox
            onEnginePreferenceChange(index)
            saveInt("engine", index)
        },
    )
    Spacer(Modifier.height(4.dp))
    if (!clvkInstalled && !forceGpu) {
        Text(
            stringResource(R.string.engine_hint_gpu_requires_clvk),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(4.dp))
    }
    if (gpuDisabled && !forceGpu) {
        Text(
            stringResource(R.string.engine_hint_gpu_disabled),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(4.dp))
    }
    if (gpuDisabled) {
        var confirmReset by remember { mutableStateOf(false) }
        SubtleButton(onClick = { confirmReset = true }) {
            Text(stringResource(R.string.gpu_crash_reset))
        }
        if (confirmReset) {
            FluentModalDialog(
                onDismiss = { confirmReset = false },
                title = stringResource(R.string.gpu_crash_reset),
            ) {
                Text(stringResource(R.string.gpu_crash_reset_message))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    SubtleButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
                    AccentButton(onClick = {
                        confirmReset = false
                        onResetGpuCrash()
                    }) { Text(stringResource(R.string.confirm)) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    if (enginePreference != 1) {
        Text(
            stringResource(
                when (enginePreference) {
                    2 -> R.string.engine_hint_cpu
                    else -> R.string.engine_hint_auto
                }
            ),
            fontSize = 12.sp,
        )
    }
    Spacer(Modifier.height(8.dp))
    SwitchSettingCard(
        heading = { Text(stringResource(R.string.force_gpu_label)) },
        caption = { Text(stringResource(R.string.force_gpu_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Flash, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = forceGpu,
                    onCheckStateChange = { on ->
                        if (on && !clvkInstalled) return@Switcher
                        onForceGpuChange(on)
                        if (on) { onEnginePreferenceChange(1); saveInt("engine", 1) }
                        saveBool("force_gpu", on)
                    },
                )
            }
        },
    )
    Spacer(Modifier.height(16.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.auto_copy_tune_label)) },
        caption = { Text(stringResource(R.string.auto_copy_tune_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Copy, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = autoCopyTuneFiles,
                    onCheckStateChange = { on ->
                        onAutoCopyTuneFilesChange(on)
                        saveBool("auto_copy_tune", on)
                    },
                )
            }
        },
    )
    Spacer(Modifier.height(16.dp))
    SwitchSettingCard(
        heading = { Text(stringResource(R.string.force_gpu_fp16_label)) },
        caption = { Text(stringResource(R.string.force_gpu_fp16_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Flash, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = forceGpuFp16,
                    onCheckStateChange = { on ->
                        onForceGpuFp16Change(on)
                        saveBool(GpuFp16Setting.PREF_KEY, on)
                    },
                )
            }
        },
    )
    Spacer(Modifier.height(16.dp))
    SwitchSettingCard(
        heading = { Text(stringResource(R.string.custom_tuning_params_label)) },
        caption = {
            Text(stringResource(R.string.custom_tuning_params_hint, tuningPath), fontSize = 12.sp)
        },
        icon = { Icon(Icons.Filled.Settings, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = customTuningParams,
                    onCheckStateChange = { on ->
                        onCustomTuningParamsChange(on)
                        saveBool(CustomParamsStore.PREF_CUSTOM_TUNING, on)
                    },
                )
            }
        },
    )
    if (customTuningParams) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(
                if (customTuningFileExists) R.string.custom_tuning_ready else R.string.custom_tuning_missing,
                tuningPath,
            ),
            fontSize = 12.sp,
            color = if (customTuningFileExists) FluentTheme.colors.text.text.secondary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(8.dp))
        SubtleButton(onClick = { tuningPicker.launch(arrayOf("*/*")) }) {
            Text(stringResource(R.string.custom_tuning_import))
        }
    }
    Spacer(Modifier.height(16.dp))
    SettingsToggle(
        title = stringResource(R.string.show_startup_logs),
        hint = stringResource(R.string.show_startup_logs_hint),
        icon = { Icon(Icons.Filled.Document, null) },
        checked = showStartupLogs,
        onChange = {
            onShowStartupLogsChange(it)
            saveBool("show_startup_logs", it)
        },
    )
}

@Composable
private fun AiSettingsContent(
    aiAssistantEnabled: Boolean,
    onAiAssistantEnabledChange: (Boolean) -> Unit,
    aiSettings: AiSettingsUiState,
    onAiGlobalChange: (com.chuishui.katago.ai.config.AiGlobalSettings) -> Unit,
    aiConfigOf: (String) -> com.chuishui.katago.ai.config.AiProviderConfig,
    onAiSaveProvider: (com.chuishui.katago.ai.config.AiProviderConfig) -> Unit,
    onAiDeleteProvider: (String) -> Unit,
    onAiTestProvider: (String) -> Unit,
    onAiTestDraft: (com.chuishui.katago.ai.config.AiProviderConfig) -> Unit,
) {
    SettingsToggle(
        title = stringResource(R.string.ai_assistant_enabled),
        hint = stringResource(R.string.ai_assistant_enabled_hint),
        icon = { Icon(Icons.Filled.Search, null) },
        checked = aiAssistantEnabled,
        onChange = onAiAssistantEnabledChange,
    )
    if (!aiAssistantEnabled) return
    Spacer(Modifier.height(16.dp))
    AiSettingsSection(
        state = aiSettings,
        onGlobalChange = onAiGlobalChange,
        configOf = aiConfigOf,
        onSaveProvider = onAiSaveProvider,
        onDeleteProvider = onAiDeleteProvider,
        onTestProvider = onAiTestProvider,
        onTestDraft = onAiTestDraft,
    )
}

@Composable
private fun AnalysisSettingsContent(
    enginePreference: Int,
    customAnalysisParams: Boolean,
    onCustomAnalysisParamsChange: (Boolean) -> Unit,
    maxVisits: Int,
    onMaxVisitsChange: (Int) -> Unit,
    maxTimeSec: Float,
    onMaxTimeSecChange: (Float) -> Unit,
    numThreads: Int,
    onNumThreadsChange: (Int) -> Unit,
    analysisPVLen: Int,
    onAnalysisPVLenChange: (Int) -> Unit,
    nnMaxBatchSize: Int,
    onNnMaxBatchSizeChange: (Int) -> Unit,
    visitCapContempt: Int,
    onVisitCapContemptChange: (Int) -> Unit,
    settingsRefreshTick: Int,
    onSettingsRefreshTickChange: () -> Unit,
    saveInt: (String, Int) -> Unit,
    saveFloat: (String, Float) -> Unit,
    saveBool: (String, Boolean) -> Unit,
) {
    val fieldPositions = remember { mutableMapOf<String, Int>() }
    var lastEditedField by remember { mutableStateOf<String?>(null) }
    var scrollTarget by remember { mutableStateOf(0) }
    val scrollState = rememberScrollState()
    val controlsEnabled = !customAnalysisParams
    val analysisPath = "${CustomParamsStore.DIR_NAME}/${CustomParamsStore.ANALYSIS_FILE}"

    val visitsInput = rememberSaveable { mutableStateOf("") }
    val maxTimeInput = rememberSaveable { mutableStateOf("") }
    val threadsInput = rememberSaveable { mutableStateOf("") }
    val pvLenInput = rememberSaveable { mutableStateOf("") }
    val nnBatchInput = rememberSaveable { mutableStateOf("") }
    val visitCapInput = rememberSaveable { mutableStateOf("") }
    var editingField by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(customAnalysisParams) {
        if (customAnalysisParams) editingField = null
    }

    fun openField(field: String) {
        if (!controlsEnabled) return
        editingField = field
        when (field) {
            "visits" -> visitsInput.value = "$maxVisits"
            "max_time" -> maxTimeInput.value = String.format("%.1f", maxTimeSec)
            "threads" -> threadsInput.value = "$numThreads"
            "pv_len" -> pvLenInput.value = "$analysisPVLen"
            "nn_batch" -> nnBatchInput.value = "$nnMaxBatchSize"
            "visit_cap" -> visitCapInput.value = "$visitCapContempt"
        }
    }

    fun applyField(field: String) {
        when (field) {
            "visits" -> visitsInput.value.toIntOrNull()?.coerceIn(10, 2000)?.let { onMaxVisitsChange(it); saveInt("visits", it) }
            "max_time" -> maxTimeInput.value.toFloatOrNull()?.let { val v = ((it.coerceIn(0.5f, 30f)) * 2).roundToInt() / 2f; onMaxTimeSecChange(v); saveFloat("max_time", v) }
            "threads" -> threadsInput.value.toIntOrNull()?.coerceIn(1, 8)?.let { onNumThreadsChange(it); saveInt("num_threads", it) }
            "pv_len" -> pvLenInput.value.toIntOrNull()?.coerceIn(0, 30)?.let { onAnalysisPVLenChange(it); saveInt("analysis_pv_len", it) }
            "nn_batch" -> nnBatchInput.value.toIntOrNull()?.coerceIn(0, 32)?.let { onNnMaxBatchSizeChange(it); saveInt("nn_max_batch", it) }
            "visit_cap" -> visitCapInput.value.toIntOrNull()?.let {
                val normalized = OpponentVisitCap.normalize(it)
                onVisitCapContemptChange(normalized)
                saveInt(OpponentVisitCap.PREF_KEY, normalized)
            }
        }
        editingField = null
        lastEditedField = field
        scrollTarget = fieldPositions[field] ?: scrollState.value
        onSettingsRefreshTickChange()
    }

    @Composable
    fun EditDialog(title: String, value: String, onValueChange: (String) -> Unit, onConfirm: () -> Unit) {
        if (editingField == null) return
        FluentModalDialog(
            onDismiss = { editingField = null },
            title = title,
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(title) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { editingField = null }) { Text(stringResource(R.string.back)) }
                AccentButton(onClick = onConfirm) { Text(stringResource(R.string.confirm)) }
            }
        }
    }

    key(settingsRefreshTick) {
    Column {
        Text(stringResource(R.string.visits_label), fontWeight = FontWeight.SemiBold)
        Slider(
            value = maxVisits.toFloat(),
            onValueChange = { onMaxVisitsChange(it.toInt()) },
            onValueChangeFinished = { saveInt("visits", maxVisits) },
            valueRange = 10f..2000f,
            enabled = controlsEnabled,
        )
        EditableValueText(
            value = "$maxVisits",
            onClick = { openField("visits") },
            enabled = controlsEnabled,
            modifier = Modifier.onGloballyPositioned { fieldPositions["visits"] = it.positionInParent().y.toInt() },
        )
        Spacer(Modifier.height(16.dp))

        Text(stringResource(R.string.max_time_label), fontWeight = FontWeight.SemiBold)
        Slider(
            value = maxTimeSec,
            onValueChange = { onMaxTimeSecChange(((it.coerceIn(0.5f, 30f)) * 2).roundToInt() / 2f) },
            onValueChangeFinished = { saveFloat("max_time", maxTimeSec) },
            valueRange = 0.5f..30f,
            enabled = controlsEnabled,
        )
        EditableValueText(
            value = String.format("%.1f", maxTimeSec),
            onClick = { openField("max_time") },
            suffix = " s",
            enabled = controlsEnabled,
            modifier = Modifier.onGloballyPositioned { fieldPositions["max_time"] = it.positionInParent().y.toInt() },
        )
        Spacer(Modifier.height(16.dp))

        Text(stringResource(R.string.threads_label), fontWeight = FontWeight.SemiBold)
        Slider(
            value = numThreads.toFloat(),
            onValueChange = { onNumThreadsChange(it.toInt().coerceIn(1, 8)) },
            onValueChangeFinished = { saveInt("num_threads", numThreads) },
            valueRange = 1f..8f,
            steps = 6,
            enabled = controlsEnabled,
        )
        EditableValueText(
            value = "$numThreads",
            onClick = { openField("threads") },
            enabled = controlsEnabled,
            modifier = Modifier.onGloballyPositioned { fieldPositions["threads"] = it.positionInParent().y.toInt() },
        )
        Spacer(Modifier.height(16.dp))

        Text(stringResource(R.string.pv_len_label), fontWeight = FontWeight.SemiBold)
        Slider(
            value = analysisPVLen.toFloat(),
            onValueChange = { onAnalysisPVLenChange(it.toInt().coerceIn(0, 30)) },
            onValueChangeFinished = { saveInt("analysis_pv_len", analysisPVLen) },
            valueRange = 0f..30f,
            steps = 29,
            enabled = controlsEnabled,
        )
        EditableValueText(
            value = if (analysisPVLen == 0) "0 (off)" else "$analysisPVLen",
            onClick = { openField("pv_len") },
            enabled = controlsEnabled,
            modifier = Modifier.onGloballyPositioned { fieldPositions["pv_len"] = it.positionInParent().y.toInt() },
        )
        Spacer(Modifier.height(16.dp))

        if (enginePreference != 2) {
            Text(stringResource(R.string.nn_batch_label), fontWeight = FontWeight.SemiBold)
            Slider(
                value = nnMaxBatchSize.toFloat(),
                onValueChange = { onNnMaxBatchSizeChange(it.toInt().coerceIn(0, 32)) },
                onValueChangeFinished = { saveInt("nn_max_batch", nnMaxBatchSize) },
                valueRange = 0f..32f,
                steps = 31,
                enabled = controlsEnabled,
            )
            EditableValueText(
                value = if (nnMaxBatchSize == 0) "0 (auto)" else "$nnMaxBatchSize",
                onClick = { openField("nn_batch") },
                enabled = controlsEnabled,
                modifier = Modifier.onGloballyPositioned { fieldPositions["nn_batch"] = it.positionInParent().y.toInt() },
            )
            Text(stringResource(R.string.nn_batch_hint), fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
        }

        Text(stringResource(R.string.visit_cap_label), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.visit_cap_hint), fontSize = 12.sp)
        Slider(
            value = visitCapContempt.coerceIn(OpponentVisitCap.DISABLED, OpponentVisitCap.SLIDER_MAX).toFloat(),
            onValueChange = { onVisitCapContemptChange(OpponentVisitCap.normalize(it.roundToInt())) },
            onValueChangeFinished = { saveInt(OpponentVisitCap.PREF_KEY, OpponentVisitCap.normalize(visitCapContempt)) },
            valueRange = 0f..OpponentVisitCap.SLIDER_MAX.toFloat(),
            enabled = controlsEnabled,
        )
        EditableValueText(
            value = if (visitCapContempt == OpponentVisitCap.DISABLED) stringResource(R.string.visit_cap_off) else "$visitCapContempt",
            onClick = { openField("visit_cap") },
            enabled = controlsEnabled,
            modifier = Modifier.onGloballyPositioned { fieldPositions["visit_cap"] = it.positionInParent().y.toInt() },
        )
        if (OpponentVisitCap.isTooCloseToThreads(visitCapContempt, numThreads)) {
            Text(
                stringResource(R.string.visit_cap_thread_warning, numThreads),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(16.dp))

        SwitchSettingCard(
            heading = { Text(stringResource(R.string.custom_analysis_params_label)) },
            caption = {
                Text(stringResource(R.string.custom_analysis_params_hint, analysisPath), fontSize = 12.sp)
            },
            icon = { Icon(Icons.Filled.Document, null) },
            trailing = {
                Box(
                    Modifier
                        .width(64.dp)
                        .padding(start = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Switcher(
                        checked = customAnalysisParams,
                        onCheckStateChange = { on ->
                            editingField = null
                            onCustomAnalysisParamsChange(on)
                            saveBool(CustomParamsStore.PREF_CUSTOM_ANALYSIS, on)
                        },
                    )
                }
            },
        )
    }
    }

    when (val field = editingField) {
        "visits" -> EditDialog(stringResource(R.string.visits_label), visitsInput.value, { visitsInput.value = it }) { applyField(field) }
        "max_time" -> EditDialog(stringResource(R.string.max_time_label), maxTimeInput.value, { maxTimeInput.value = it }) { applyField(field) }
        "threads" -> EditDialog(stringResource(R.string.threads_label), threadsInput.value, { threadsInput.value = it }) { applyField(field) }
        "pv_len" -> EditDialog(stringResource(R.string.pv_len_label), pvLenInput.value, { pvLenInput.value = it }) { applyField(field) }
        "nn_batch" -> EditDialog(stringResource(R.string.nn_batch_label), nnBatchInput.value, { nnBatchInput.value = it }) { applyField(field) }
        "visit_cap" -> EditDialog(stringResource(R.string.visit_cap_label), visitCapInput.value, { visitCapInput.value = it }) { applyField(field) }
    }

    LaunchedEffect(settingsRefreshTick) {
        if (settingsRefreshTick > 0 && lastEditedField != null) {
            val target = scrollTarget
            withFrameNanos { }
            withFrameNanos { }
            scrollState.animateScrollTo(target.coerceIn(0, scrollState.maxValue))
        }
    }
}

@Composable
private fun GameSettingsContent(
    allowResignation: Boolean,
    onAllowResignationChange: (Boolean) -> Unit,
    ponderingEnabled: Boolean,
    onPonderingEnabledChange: (Boolean) -> Unit,
    stoneSoundEnabled: Boolean,
    onStoneSoundEnabledChange: (Boolean) -> Unit,
    animationsEnabled: Boolean,
    onAnimationsEnabledChange: (Boolean) -> Unit,
    hideBoardButtonsDuringPlay: Boolean,
    onHideBoardButtonsDuringPlayChange: (Boolean) -> Unit,
    autoSaveEnabled: Boolean,
    onAutoSaveEnabledChange: (Boolean) -> Unit,
    autoSaveInterval: Int,
    onAutoSaveIntervalChange: (Int) -> Unit,
    showAiPlan: Boolean,
    onShowAiPlanChange: (Boolean) -> Unit,
    saveBool: (String, Boolean) -> Unit,
    saveInt: (String, Int) -> Unit,
) {
    var editingAutoSaveInterval by remember { mutableStateOf(false) }
    val autoSaveIntervalInput = rememberSaveable { mutableStateOf("") }

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.resign_label)) },
        caption = { Text(stringResource(R.string.resign_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Flag, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = allowResignation,
                    onCheckStateChange = { onAllowResignationChange(it); saveBool("allow_resignation", it) },
                )
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.pondering_label)) },
        caption = { Text(stringResource(R.string.pondering_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Search, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = ponderingEnabled,
                    onCheckStateChange = { onPonderingEnabledChange(it); saveBool("pondering", it) },
                )
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.stone_sound)) },
        caption = { Text(stringResource(R.string.stone_sound_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Settings, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = stoneSoundEnabled,
                    onCheckStateChange = { onStoneSoundEnabledChange(it); saveBool("stone_sound", it) },
                )
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.board_animations_label)) },
        caption = { Text(stringResource(R.string.board_animations_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Play, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = animationsEnabled,
                    onCheckStateChange = { onAnimationsEnabledChange(it); saveBool("board_animations", it) },
                )
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.board_hide_other_buttons_label)) },
        caption = { Text(stringResource(R.string.board_hide_other_buttons_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Settings, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = hideBoardButtonsDuringPlay,
                    onCheckStateChange = {
                        onHideBoardButtonsDuringPlayChange(it)
                        saveBool(PREF_HIDE_BOARD_BUTTONS, it)
                    },
                )
            }
        },
    )
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.auto_save_label)) },
        caption = { Text(stringResource(R.string.auto_save_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Save, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = autoSaveEnabled,
                    onCheckStateChange = { onAutoSaveEnabledChange(it); saveBool("auto_save", it) },
                )
            }
        },
    )
    if (autoSaveEnabled) {
        Spacer(Modifier.height(12.dp))
        AutoSaveIntervalCard(
            interval = autoSaveInterval,
            onClick = {
                autoSaveIntervalInput.value = "$autoSaveInterval"
                editingAutoSaveInterval = true
            },
        )
    }
    Spacer(Modifier.height(12.dp))

    SwitchSettingCard(
        heading = { Text(stringResource(R.string.ai_show_ai_plan)) },
        caption = { Text(stringResource(R.string.ai_show_ai_plan_hint), fontSize = 12.sp) },
        icon = { Icon(Icons.Filled.Document, null) },
        trailing = {
            Box(
                Modifier
                    .width(64.dp)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Switcher(
                    checked = showAiPlan,
                    onCheckStateChange = { onShowAiPlanChange(it) },
                )
            }
        },
    )

    if (editingAutoSaveInterval) {
        FluentModalDialog(
            onDismiss = { editingAutoSaveInterval = false },
            title = stringResource(R.string.auto_save_interval_label),
        ) {
            Text(stringResource(R.string.auto_save_interval_hint), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            TextField(
                value = autoSaveIntervalInput.value,
                onValueChange = { autoSaveIntervalInput.value = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.auto_save_interval_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { editingAutoSaveInterval = false }) { Text(stringResource(R.string.back)) }
                AccentButton(onClick = {
                    autoSaveIntervalInput.value.trim().toIntOrNull()?.let { requested ->
                        val interval = AutoSavePolicy.normalizeInterval(requested)
                        onAutoSaveIntervalChange(interval)
                        saveInt(AutoSavePolicy.PREF_AUTO_SAVE_INTERVAL, interval)
                    }
                    editingAutoSaveInterval = false
                }) { Text(stringResource(R.string.confirm)) }
            }
        }
    }
}

@Composable
private fun UiSettingsContent(
    themePreference: Int,
    onThemePreferenceChange: (Int) -> Unit,
    languagePreference: String,
    onLanguagePreferenceChange: (String) -> Unit,
    languageChangeEnabled: Boolean,
    recreate: () -> Unit,
    saveInt: (String, Int) -> Unit,
    saveString: (String, String) -> Unit,
    personalization: com.chuishui.katago.config.PersonalizationSettings,
    onPersonalizationChange: (com.chuishui.katago.config.PersonalizationSettings) -> Unit,
) {
    val themeNames = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )
    val languageCodes = listOf("system", "en", "zh", "zh-rTW", "ja", "ko", "de")
    val languageNames = listOf(
        stringResource(R.string.language_system),
        "English",
        "\u7b80\u4f53\u4e2d\u6587",
        "\u7e41\u9ad4\u4e2d\u6587",
        "\u65e5\u672c\u8a9e",
        "\ud55c\uad6d\uc5b4",
        "Deutsch",
    )
    Text(stringResource(R.string.theme_label), fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    ComboBox(
        items = themeNames,
        selected = themePreference,
        onSelectionChange = { index, _ ->
            onThemePreferenceChange(index)
            saveInt("theme", index)
        },
    )
    Spacer(Modifier.height(4.dp))
    Text(
        stringResource(
            when (themePreference) {
                2 -> R.string.theme_hint_dark
                1 -> R.string.theme_hint_light
                else -> R.string.theme_hint_system
            }
        ),
        fontSize = 12.sp,
    )
    Spacer(Modifier.height(16.dp))
    ComboBox(
        header = stringResource(R.string.language_label),
        placeholder = stringResource(R.string.language_system),
        items = languageNames,
        selected = languageCodes.indexOf(languagePreference).takeIf { it >= 0 },
        disabled = !languageChangeEnabled,
        onSelectionChange = { index, _ ->
            onLanguagePreferenceChange(languageCodes[index])
            saveString("language", languageCodes[index])
            recreate()
        },
    )
    Spacer(Modifier.height(24.dp))
    PersonalizationSection(
        settings = personalization,
        onSettingsChange = onPersonalizationChange,
    )
    Spacer(Modifier.height(24.dp))
    ReviewCoachSettings()
    Spacer(Modifier.height(24.dp))
    PlayerProfileSettings()
}

@Composable
private fun BackupSettingsContent(
    onRestoreDefaults: () -> Unit,
    onExportConfig: (Context, Uri) -> Unit,
    onImportConfig: (Context, Uri) -> Unit,
    context: Context,
    onShowRestoreConfirm: () -> Unit,
) {
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportConfig(context, uri)
    }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportConfig(context, uri)
    }

    Text(stringResource(R.string.restore_defaults_label), fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onShowRestoreConfirm() }) {
            Text(stringResource(R.string.restore_defaults_label))
        }
    }
    Text(stringResource(R.string.restore_defaults_hint), fontSize = 12.sp)
    Spacer(Modifier.height(24.dp))

    Text(stringResource(R.string.config_backup_title), fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentButton(onClick = { exportPicker.launch("katago-config.zip") }) {
            Text(stringResource(R.string.config_export_button))
        }
        SubtleButton(onClick = { importPicker.launch(arrayOf("*/*")) }) {
            Text(stringResource(R.string.config_import_button))
        }
    }
    Text(stringResource(R.string.config_backup_hint), fontSize = 12.sp)
}

@Composable
private fun OpenClSettingsContent(
    clvkInstalled: Boolean,
    openClImportStatus: Pair<Boolean, String>?,
    onOpenClSetup: () -> Unit,
    onShowReinstallConfirm: () -> Unit,
) {
    Text(stringResource(R.string.opencl_import_label), fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.opencl_import_hint), fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentButton(onClick = {
            if (clvkInstalled) {
                onShowReinstallConfirm()
            } else {
                onOpenClSetup()
            }
        }) { Text(stringResource(R.string.opencl_import_button)) }
    }
    openClImportStatus?.let { (ok, msg) ->
        Spacer(Modifier.height(8.dp))
        Text(
            msg,
            fontSize = 12.sp,
            color = if (ok) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    hint: String,
    icon: @Composable () -> Unit,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SwitchSettingCard(
        heading = { Text(title) },
        caption = { Text(hint, fontSize = 12.sp) },
        icon = icon,
        trailing = {
            Box(Modifier.width(64.dp).padding(start = 8.dp), contentAlignment = Alignment.CenterEnd) {
                Switcher(checked = checked, onCheckStateChange = onChange)
            }
        },
    )
}

@Composable
private fun SwitchSettingCard(
    heading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = {},
    caption: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    Card(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier
                .heightIn(min = 62.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .defaultMinSize(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    icon()
                }
            } else {
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f).padding(vertical = 13.dp)) {
                heading()
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    caption()
                }
            }
            Row(
                Modifier.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                trailing()
            }
        }
    }
}

@Composable
private fun AutoSaveIntervalCard(
    interval: Int,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier
                .heightIn(min = 62.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .defaultMinSize(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Save, null)
            }
            Column(Modifier.weight(1f).padding(vertical = 13.dp)) {
                Text(stringResource(R.string.auto_save_interval_label))
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    Text(stringResource(R.string.auto_save_interval_hint), fontSize = 12.sp)
                }
            }
            Row(
                Modifier.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.auto_save_interval_value, interval, interval),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                )
                Icon(
                    Icons.Filled.ChevronRight,
                    null,
                    modifier = Modifier.size(16.dp),
                    tint = FluentTheme.colors.text.text.secondary,
                )
            }
        }
    }
}

private const val QQ_GROUP_NUMBER = "1056789610"
private const val QQ_GROUP_URL =
    "https://qun.qq.com/universal-share/share?ac=1&authKey=087ZrMlGHlGyIqSOn47FvibO8e9J1SlN0AcVEo6%2F1zwxqvsVsic%2BZtNiaGEEcfng&busi_data=eyJncm91cENvZGUiOiIxMDU2Nzg5NjEwIiwidG9rZW4iOiJRc2xRNjIrUmJEM3lLQkdTM2srbVVuU1BrWHZYQVZxWXlyeFIyZGZzakF2dW1UMFJFSHdKa2JSQldJRWViaDlLIiwidWluIjoiMzQ0MjY4MTU4OCJ9&data=jwdeSiJ5cABwX88gwcLVU1HSXy2bVdxTwt3qUfY57yW8VBtk_ToUpP5h-s7WTXmn1u3lfwy7v8URlPYr67lZkw&svctype=4&tempid=h5_group_info"

@Composable
private fun AboutContent() {
    val context = LocalContext.current
    val pm = context.packageManager
    val pkgInfo = remember {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
        } catch (_: Exception) { null }
    }
    val versionName = pkgInfo?.versionName ?: com.chuishui.katago.BuildConfig.VERSION_NAME
    val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        pkgInfo?.longVersionCode ?: com.chuishui.katago.BuildConfig.VERSION_CODE.toLong()
    } else {
        @Suppress("DEPRECATION")
        pkgInfo?.versionCode?.toLong() ?: com.chuishui.katago.BuildConfig.VERSION_CODE.toLong()
    }
    fun openUrl(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        } catch (_: Exception) {
            Toast.makeText(context, url, Toast.LENGTH_SHORT).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.about_app_logo),
                    contentDescription = "KataGO",
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(12.dp))
                Text("KataGO", fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    Text(stringResource(R.string.about_subtitle), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Card(onClick = {}, shape = RoundedCornerShape(20.dp)) {
                        Text(
                            stringResource(R.string.about_version, versionName, versionCode.toInt()),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    Text(
                        stringResource(R.string.about_package, context.packageName),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.about_build, "$versionCode"),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.github_logo),
                        contentDescription = "GitHub",
                        modifier = Modifier.size(36.dp),
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(FluentTheme.colors.text.text.primary),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.about_github_card_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(stringResource(R.string.about_github_card_hint), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
                        Text(stringResource(R.string.about_github_follow_hint), fontSize = 11.sp, color = FluentTheme.colors.text.text.secondary.copy(alpha = 0.8f))
                    }
                }
                Text(stringResource(R.string.about_github_star_text), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccentButton(onClick = { openUrl("https://github.com/ChuiShui233/KataGO_Android") }) {
                        Text(stringResource(R.string.about_github_visit), fontSize = 12.sp)
                    }
                }
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Filled.Heart,
                        null,
                        modifier = Modifier.size(18.dp),
                        tint = FluentTheme.colors.text.accent.primary,
                    )
                    Text(stringResource(R.string.about_support_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Text(
                    stringResource(R.string.about_support_hint),
                    fontSize = 12.sp,
                    color = FluentTheme.colors.text.text.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Image(
                    painter = painterResource(id = R.drawable.reward_qr),
                    contentDescription = stringResource(R.string.about_support_title),
                    modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)),
                )
                Text(
                    stringResource(R.string.about_support_note),
                    fontSize = 11.sp,
                    color = FluentTheme.colors.text.text.secondary.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.ChatMultiple, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.about_qq_title), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Text(
                    stringResource(R.string.about_qq_group, QQ_GROUP_NUMBER),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.about_qq_hint),
                    fontSize = 12.sp,
                    color = FluentTheme.colors.text.text.secondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccentButton(onClick = { openUrl(QQ_GROUP_URL) }) {
                        Text(stringResource(R.string.about_qq_join), fontSize = 12.sp)
                    }
                    Button(onClick = {
                        runCatching {
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("QQ", QQ_GROUP_NUMBER))
                        }
                        Toast.makeText(context, R.string.about_qq_copied, Toast.LENGTH_SHORT).show()
                    }) {
                        Text(stringResource(R.string.about_qq_copy), fontSize = 12.sp)
                    }
                }
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Flash, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.about_engine_title), fontWeight = FontWeight.SemiBold)
                }
                Text(stringResource(R.string.about_engine_desc), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Settings, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.about_stack_title), fontWeight = FontWeight.SemiBold)
                }
                Text(stringResource(R.string.about_stack_desc), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Document, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.about_model_path), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Text(stringResource(R.string.about_model_path_value), fontSize = 11.sp, color = FluentTheme.colors.text.text.secondary)
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.about_links_title), fontWeight = FontWeight.SemiBold)
                AboutLinkRow(label = stringResource(R.string.about_link_github), url = "https://github.com/ChuiShui233/KataGO_Android", onOpen = ::openUrl)
                AboutLinkRow(label = stringResource(R.string.about_link_katago), url = "https://github.com/lightvector/KataGo", onOpen = ::openUrl)
                AboutLinkRow(label = stringResource(R.string.about_link_clvk), url = "https://github.com/kpet/clvk", onOpen = ::openUrl)
            }
        }

        Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.about_license_title), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.about_license_desc), fontSize = 12.sp, color = FluentTheme.colors.text.text.secondary)
                Spacer(Modifier.height(4.dp))
                ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary)) {
                    Text("KataGo © lightvector · clvk © kpet", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        ProvideTextStyle(FluentTheme.typography.caption.copy(FluentTheme.colors.text.text.secondary.copy(alpha = 0.7f))) {
            Text(
                stringResource(R.string.about_text),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AboutLinkRow(label: String, url: String, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(url, fontSize = 11.sp, color = FluentTheme.colors.text.text.secondary)
        }
        AccentButton(onClick = { onOpen(url) }) { Text(stringResource(R.string.about_open), fontSize = 11.sp) }
    }
}

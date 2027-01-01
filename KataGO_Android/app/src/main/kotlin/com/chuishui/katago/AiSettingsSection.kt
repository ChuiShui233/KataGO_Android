package com.chuishui.katago

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.ai.config.AiGlobalSettings
import com.chuishui.katago.ai.config.AiCustomPrompt
import com.chuishui.katago.ai.config.AiProviderConfig
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.ContentDialog
import io.github.composefluent.component.ContentDialogButton
import io.github.composefluent.component.DialogSize
import io.github.composefluent.component.Slider
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.surface.Card

/**
 * AI settings block embedded at the bottom of the settings screen: automatic
 * analysis policy, preferred provider, fallback behavior, and the list of
 * providers with their live status.
 */
@Composable
fun AiSettingsSection(
    state: AiSettingsUiState,
    onGlobalChange: (AiGlobalSettings) -> Unit,
    configOf: (String) -> AiProviderConfig,
    onSaveProvider: (AiProviderConfig) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onTestProvider: (String) -> Unit,
    onTestDraft: (AiProviderConfig) -> Unit,
) {
    val global = state.global
    var editingProvider by remember { mutableStateOf<String?>(null) }
    var addingProvider by remember { mutableStateOf(false) }
    var pendingDeleteProvider by remember { mutableStateOf<AiProviderUi?>(null) }
    var customPrompt by remember { mutableStateOf(global.customPrompt) }
    var customPromptEnabled by remember { mutableStateOf(global.customPromptEnabled) }
    var customPromptSaved by remember { mutableStateOf(false) }

    Text(stringResource(R.string.ai_section_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Text(
        stringResource(R.string.ai_section_subtitle),
        fontSize = 12.sp,
    )
    Spacer(Modifier.height(16.dp))

    Text(stringResource(R.string.ai_auto_analysis), fontWeight = FontWeight.SemiBold)
    val modeNames = listOf(
        stringResource(R.string.ai_auto_mode_off),
        stringResource(R.string.ai_auto_mode_major),
        stringResource(R.string.ai_auto_mode_important),
        stringResource(R.string.ai_auto_mode_active),
    )
    ComboBox(
        items = modeNames,
        selected = global.autoAnalysisMode.ordinal,
        onSelectionChange = { index, _ ->
            onGlobalChange(
                global.copy(
                    autoAnalysisMode = AiGlobalSettings.AutoAnalysisMode.values()
                        .getOrElse(index) { AiGlobalSettings.AutoAnalysisMode.MAJOR_MISTAKES }
                )
            )
        },
    )
    Spacer(Modifier.height(4.dp))
    Text(
        stringResource(
            R.string.ai_auto_threshold,
            String.format("%.0f", global.autoThresholdLow),
            String.format("%.0f", global.autoThresholdHigh),
        ),
        fontSize = 12.sp,
    )
    Spacer(Modifier.height(16.dp))

    Text(stringResource(R.string.ai_preferred_provider), fontWeight = FontWeight.SemiBold)
    val available = state.providers.filter { it.configured }
    val prefItems = listOf(stringResource(R.string.ai_preferred_auto)) + available.map { it.name }
    val prefIndex = available.indexOfFirst { it.id == global.preferredProviderId }.let { if (it < 0) 0 else it + 1 }
    ComboBox(
        items = prefItems,
        selected = prefIndex,
        onSelectionChange = { index, _ ->
            val id = if (index <= 0) "auto" else available[index - 1].id
            onGlobalChange(global.copy(preferredProviderId = id))
        },
    )
    Spacer(Modifier.height(8.dp))

    Switcher(
        checked = global.allowFallback,
        onCheckStateChange = { onGlobalChange(global.copy(allowFallback = it)) },
        text = stringResource(R.string.ai_allow_fallback),
    )
    Spacer(Modifier.height(4.dp))
    Switcher(
        checked = global.showCommentary,
        onCheckStateChange = { onGlobalChange(global.copy(showCommentary = it)) },
        text = stringResource(R.string.ai_show_commentary),
    )
    Spacer(Modifier.height(4.dp))
    Switcher(
        checked = global.disableReasoning,
        onCheckStateChange = { onGlobalChange(global.copy(disableReasoning = it)) },
        text = stringResource(R.string.ai_disable_reasoning),
    )
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.ai_disable_reasoning_hint), fontSize = 12.sp)
    Spacer(Modifier.height(16.dp))

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_custom_prompt_title), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.ai_custom_prompt_hint),
                fontSize = 12.sp,
                color = FluentTheme.colors.text.text.secondary,
            )
            Text(
                stringResource(R.string.ai_custom_prompt_privacy),
                fontSize = 12.sp,
                color = FluentTheme.colors.text.text.secondary,
            )
            Switcher(
                checked = customPromptEnabled,
                onCheckStateChange = {
                    customPromptEnabled = it
                    customPromptSaved = false
                },
                text = stringResource(R.string.ai_custom_prompt_enable),
            )
            TextField(
                value = customPrompt,
                onValueChange = {
                    customPrompt = AiCustomPrompt.limit(it)
                    customPromptSaved = false
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                placeholder = { Text(stringResource(R.string.ai_custom_prompt_placeholder)) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val status = when {
                    customPromptSaved -> stringResource(R.string.ai_custom_prompt_saved)
                    customPromptEnabled && customPrompt.isBlank() -> stringResource(R.string.ai_custom_prompt_empty)
                    customPromptEnabled -> stringResource(R.string.ai_custom_prompt_active)
                    else -> ""
                }
                Text(
                    status,
                    modifier = Modifier.weight(1f),
                    fontSize = 12.sp,
                    color = if (customPromptSaved) FluentTheme.colors.text.accent.primary else FluentTheme.colors.text.text.secondary,
                )
                Text(
                    stringResource(R.string.ai_custom_prompt_count, customPrompt.length, AiCustomPrompt.MAX_LENGTH),
                    fontSize = 12.sp,
                    color = FluentTheme.colors.text.text.secondary,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SubtleButton(
                    onClick = {
                        customPrompt = ""
                        customPromptEnabled = false
                        customPromptSaved = false
                        onGlobalChange(global.copy(customPrompt = "", customPromptEnabled = false))
                    },
                    disabled = !(customPrompt.isNotEmpty() || customPromptEnabled || global.customPrompt.isNotEmpty() || global.customPromptEnabled),
                ) { Text(stringResource(R.string.ai_custom_prompt_reset)) }
                Spacer(Modifier.weight(1f))
                AccentButton(
                    onClick = {
                        val cleaned = AiCustomPrompt.normalize(customPrompt)
                        customPrompt = cleaned
                        onGlobalChange(global.copy(customPrompt = cleaned, customPromptEnabled = customPromptEnabled))
                        customPromptSaved = true
                    },
                    disabled = (customPrompt.trim() == global.customPrompt && customPromptEnabled == global.customPromptEnabled) ||
                        (customPromptEnabled && customPrompt.isBlank()),
                ) { Text(stringResource(R.string.ai_custom_prompt_save)) }
            }
        }
    }
    Spacer(Modifier.height(16.dp))

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.ai_provider_list),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        AccentButton(onClick = { addingProvider = true }) {
            Text(stringResource(R.string.ai_add_provider))
        }
    }
    Spacer(Modifier.height(4.dp))
    if (state.providers.isEmpty()) {
        Text(
            stringResource(R.string.ai_no_providers),
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    state.providers.forEach { provider ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(provider.name, fontWeight = FontWeight.SemiBold)
                Text(provider.statusLabel, fontSize = 12.sp)
            }
            SubtleButton(onClick = { onTestProvider(provider.id) }, disabled = !provider.configured) {
                Text(stringResource(R.string.test))
            }
            SubtleButton(onClick = { pendingDeleteProvider = provider }) {
                Text(stringResource(R.string.ai_remove_provider))
            }
            SubtleButton(onClick = { editingProvider = provider.id }) { Text(stringResource(R.string.config)) }
        }
    }

    if (addingProvider) {
        AiProviderConfigDialog(
            providerId = "",
            initial = AiProviderConfig(id = "", enabled = true),
            onDismiss = { addingProvider = false },
            onSave = { cfg ->
                onSaveProvider(cfg)
                addingProvider = false
            },
            onTest = { cfg -> onTestDraft(cfg) },
        )
    }
    AiProviderConfigDialog(
        providerId = editingProvider,
        initial = editingProvider?.let { configOf(it) } ?: AiProviderConfig(id = editingProvider ?: ""),
        onDismiss = { editingProvider = null },
        onSave = { cfg ->
            onSaveProvider(cfg)
            editingProvider = null
        },
        onTest = { cfg ->
            onTestDraft(cfg)
        },
    )
    pendingDeleteProvider?.let { provider ->
        ContentDialog(
            title = stringResource(R.string.ai_delete_provider_confirm_title),
            visible = true,
            size = DialogSize.Max,
            primaryButtonText = stringResource(R.string.ai_delete_provider_confirm_primary),
            closeButtonText = stringResource(R.string.ai_delete_provider_confirm_close),
            onButtonClick = { button ->
                val target = pendingDeleteProvider
                pendingDeleteProvider = null
                when (button) {
                    ContentDialogButton.Primary -> target?.let { onDeleteProvider(it.id) }
                    else -> {}
                }
            },
            content = {
                Text(
                    stringResource(
                        R.string.ai_delete_provider_confirm_message,
                        provider.name,
                    ),
                )
            },
        )
    }
    Spacer(Modifier.height(8.dp))
}

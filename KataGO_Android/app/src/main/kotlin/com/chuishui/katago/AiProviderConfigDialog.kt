package com.chuishui.katago

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chuishui.katago.ai.config.AiProviderConfig
import com.chuishui.katago.ai.provider.openai.CloudflareProvider
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField

/**
 * Editor for a user-added provider. A blank [providerId]/initial id means a
 * new entry: there are no built-in vendors, endpoints or model defaults.
 */
@Composable
fun AiProviderConfigDialog(
    providerId: String?,
    initial: AiProviderConfig,
    onDismiss: () -> Unit,
    onSave: (AiProviderConfig) -> Unit,
    onTest: (AiProviderConfig) -> Unit,
) {
    if (providerId == null) return
    val isNew = initial.id.isBlank()
    var displayName by remember(providerId) { mutableStateOf(initial.displayName) }
    var protocol by remember(providerId) { mutableStateOf(initial.protocol) }
    var apiKey by remember(providerId) { mutableStateOf(initial.apiKey) }
    var baseUrl by remember(providerId) { mutableStateOf(initial.baseUrl) }
    var model by remember(providerId) { mutableStateOf(initial.model) }
    var maxTokens by remember(providerId) { mutableIntStateOf(initial.maxTokens) }
    var temperature by remember(providerId) { mutableDoubleStateOf(initial.temperature) }
    var priority by remember(providerId) { mutableIntStateOf(initial.priority) }
    var enabled by remember(providerId) { mutableStateOf(initial.enabled) }
    var autoAnalysis by remember(providerId) { mutableStateOf(initial.enabledForAutoAnalysis) }
    var userChat by remember(providerId) { mutableStateOf(initial.enabledForUserChat) }

    fun draft() = AiProviderConfig(
        id = initial.id,
        displayName = displayName.trim(),
        protocol = protocol,
        enabled = enabled,
        apiKey = apiKey.trim(),
        baseUrl = baseUrl.trim(),
        model = model.trim(),
        maxTokens = maxTokens.takeIf { it > 0 } ?: AiProviderConfig.DEFAULT_MAX_TOKENS,
        temperature = temperature.coerceIn(0.0, 2.0),
        priority = priority,
        enabledForAutoAnalysis = autoAnalysis,
        enabledForUserChat = userChat,
    )

    val formValid = displayName.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
    val canTest = formValid && apiKey.isNotBlank()
    val cloudflare = protocol == AiProviderConfig.PROTOCOL_CLOUDFLARE
    val protocolNames = listOf(
        stringResource(R.string.ai_protocol_openai),
        stringResource(R.string.ai_protocol_anthropic),
        stringResource(R.string.ai_protocol_gemini),
        stringResource(R.string.ai_protocol_cloudflare),
    )
    val protocolIndex = AiProviderConfig.PROTOCOLS.indexOf(protocol).takeIf { it >= 0 } ?: 0

    FluentModalDialog(
        onDismiss = onDismiss,
        title = stringResource(if (isNew) R.string.ai_add_provider_title else R.string.ai_config_title),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Switcher(
                checked = enabled,
                onCheckStateChange = { enabled = it },
                text = stringResource(R.string.ai_enable_provider),
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_name_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = displayName,
                onValueChange = { displayName = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_name_placeholder)) },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_protocol_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            ComboBox(
                items = protocolNames,
                selected = protocolIndex,
                onSelectionChange = { index, _ ->
                    protocol = AiProviderConfig.PROTOCOLS.getOrElse(index) { AiProviderConfig.PROTOCOL_OPENAI }
                    if (protocol == AiProviderConfig.PROTOCOL_CLOUDFLARE) {
                        if (displayName.isBlank()) displayName = CloudflareProvider.NAME
                        if (model.isBlank()) model = CloudflareProvider.DEFAULT_MODEL
                    }
                },
            )
            if (cloudflare) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.ai_cf_hint),
                    fontSize = 12.sp,
                    color = io.github.composefluent.FluentTheme.colors.text.text.secondary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_apikey_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_apikey_placeholder)) },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_model_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = model,
                onValueChange = { model = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(stringResource(if (cloudflare) R.string.ai_cf_model_placeholder else R.string.ai_model_placeholder))
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(if (cloudflare) R.string.ai_cf_account_label else R.string.ai_baseurl_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(stringResource(if (cloudflare) R.string.ai_cf_account_placeholder else R.string.ai_baseurl_placeholder))
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_max_tokens_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = if (maxTokens == 0) "" else "$maxTokens",
                onValueChange = { maxTokens = it.toIntOrNull() ?: 0 },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_max_tokens_placeholder)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_temperature_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = String.format("%.1f", temperature),
                onValueChange = { temperature = it.toDoubleOrNull() ?: 0.2 },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_temperature_placeholder)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ai_priority_label), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            TextField(
                value = "$priority",
                onValueChange = { priority = it.toIntOrNull() ?: 100 },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_priority_placeholder)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(8.dp))
            Switcher(
                checked = autoAnalysis,
                onCheckStateChange = { autoAnalysis = it },
                text = stringResource(R.string.ai_allow_auto_analysis),
            )
            Spacer(Modifier.height(4.dp))
            Switcher(
                checked = userChat,
                onCheckStateChange = { userChat = it },
                text = stringResource(R.string.ai_allow_user_chat),
            )
            if (!formValid) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ai_required_fields), fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                SubtleButton(
                    onClick = { onTest(draft()) },
                    disabled = !canTest,
                ) { Text(stringResource(R.string.ai_test_connection)) }
                AccentButton(
                    onClick = { onSave(draft()) },
                    disabled = !formValid,
                ) { Text(stringResource(R.string.save)) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.ai_key_security_note),
                fontSize = 12.sp,
            )
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.RateAlertRule
import com.example.domain.model.SyncSourcePreference
import com.example.domain.model.ThemeMode
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.components.rememberMorphingToggleShape
import com.example.ui.theme.palettePreviewSwatches
import com.example.ui.viewmodel.SettingsUiState
import com.example.util.Formatters
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private enum class ApiKeyFeedback { NONE, SAVED, DELETED }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    hazeState: HazeState,
    onSetPrimaryCurrency: (String) -> Unit,
    onSetSyncInterval: (Int) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPalette: (AppAccentPalette) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetRateAlertsEnabled: (Boolean) -> Unit,
    onUpdateRateAlertRule: (String, Boolean, Double?) -> Unit,
    onSetSyncSourcePreference: (SyncSourcePreference) -> Unit,
    onSetIncludeBccOfficial: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = uiState.preferences
    // Nunca precargar ni exponer el secreto en texto claro en la interfaz.
    var apiKeyDraft by remember { mutableStateOf("") }
    var apiKeyFeedback by remember { mutableStateOf(ApiKeyFeedback.NONE) }
    var notificationPermissionDenied by remember { mutableStateOf(false) }
    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionDenied = !granted
        if (granted) {
            onSetRateAlertsEnabled(true)
        } else {
            onSetRateAlertsEnabled(false)
        }
    }

    LaunchedEffect(apiKeyFeedback) {
        if (apiKeyFeedback != ApiKeyFeedback.NONE) {
            kotlinx.coroutines.delay(2500)
            apiKeyFeedback = ApiKeyFeedback.NONE
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = topHeaderHazeState)
                .hazeSource(state = hazeState)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeightDp,
                    bottom = 14.dp
                )
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

        // Sección Moneda principal & frecuencia
        SettingsCard(
            icon = Icons.Rounded.Schedule,
            title = stringResource(R.string.settings_section_general)
        ) {
            Text(
                text = stringResource(R.string.settings_primary_currency),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.availableCurrencies.forEach { code ->
                    val selected = prefs.primaryCurrency == code
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetPrimaryCurrency(code)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        label = { Text(Formatters.currencyBadgeLabel(code)) },
                        modifier = Modifier.testTag("settings_currency_$code")
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_sync_frequency),
                style = MaterialTheme.typography.labelLarge
            )
            val intervals = listOf(
                15 to stringResource(R.string.settings_freq_15),
                30 to stringResource(R.string.settings_freq_30),
                60 to stringResource(R.string.settings_freq_60),
                0 to stringResource(R.string.settings_freq_manual)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                intervals.forEach { (minutes, label) ->
                    FilterChip(
                        selected = prefs.syncIntervalMinutes == minutes,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetSyncInterval(minutes)
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("settings_freq_$minutes")
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_sync_respect_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Sección Alertas locales de tasa (USD, EUR, Clásica, MLC)
        SettingsCard(
            icon = Icons.Rounded.NotificationsActive,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_section_alerts)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_alerts_master),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.settings_alerts_master_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = prefs.rateAlertsEnabled,
                    onCheckedChange = { enable ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                notificationPermissionDenied = false
                                onSetRateAlertsEnabled(true)
                            } else {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            notificationPermissionDenied = false
                            onSetRateAlertsEnabled(enable)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("settings_alerts_master_switch")
                )
            }

            AnimatedVisibility(visible = notificationPermissionDenied) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_alerts_permission_denied),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(visible = prefs.rateAlertsEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlertCurrencies.SUPPORTED.forEach { code ->
                        val rule = prefs.rateAlertRules[code] ?: RateAlertRule(code = code)
                        RateAlertRuleRow(
                            code = code,
                            rule = rule,
                            currentRateCup = uiState.currentRatesByCode[code],
                            onUpdateRule = { enabled, threshold ->
                                onUpdateRateAlertRule(code, enabled, threshold)
                            }
                        )
                    }
                }
            }
        }

        // Sección Apariencia
        SettingsCard(
            icon = Icons.Rounded.ColorLens,
            title = stringResource(R.string.settings_section_appearance)
        ) {
            Text(
                text = stringResource(R.string.settings_theme_mode),
                style = MaterialTheme.typography.labelLarge
            )
            val themes = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                ThemeMode.DARK to stringResource(R.string.settings_theme_dark)
            )
            ButtonGroup(
                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                expandedRatio = 1f,
                modifier = Modifier.fillMaxWidth()
            ) {
                themes.forEachIndexed { idx, (mode, label) ->
                    customItem(
                        buttonGroupContent = {
                            val checked = prefs.themeMode == mode
                            val themeInteraction = remember { MutableInteractionSource() }
                            val themeShape = rememberMorphingToggleShape(
                                checked = checked,
                                isFirst = idx == 0,
                                isLast = idx == themes.lastIndex,
                                interactionSource = themeInteraction
                            )
                            ToggleButton(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetThemeMode(mode)
                                    }
                                },
                                interactionSource = themeInteraction,
                                shapes = ToggleButtonShapes(
                                    shape = themeShape,
                                    pressedShape = themeShape,
                                    checkedShape = themeShape
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .glassTopHighlight(shape = themeShape, fadeDistance = 18.dp)
                                    .testTag("settings_theme_${mode.id}")
                            ) {
                                Text(label, maxLines = 1)
                            }
                        },
                        menuContent = { menuState ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    onSetThemeMode(mode)
                                    menuState.dismiss()
                                }
                            )
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_accent_palette),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = stringResource(R.string.settings_accent_palette_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val palettes = listOf(
                AppAccentPalette.CARIBE_TEAL to stringResource(R.string.settings_palette_caribe_teal),
                AppAccentPalette.VERDE_BILLETE to stringResource(R.string.settings_palette_verde_billete),
                AppAccentPalette.JADE_DIVISA to stringResource(R.string.settings_palette_jade_divisa),
                AppAccentPalette.AZUL_BOVEDA to stringResource(R.string.settings_palette_azul_boveda)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                palettes.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (palette, label) ->
                            val isSelected = prefs.accentPalette == palette && !prefs.useDynamicColor
                            val (swatchPrimary, swatchAccent) = palettePreviewSwatches(palette)
                            val paletteShape = RoundedCornerShape(18.dp)
                            Surface(
                                shape = paletteShape,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(paletteShape)
                                    .glassTopHighlight(shape = paletteShape, fadeDistance = 18.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (prefs.useDynamicColor) {
                                            onSetDynamicColor(false)
                                        }
                                        onSetAccentPalette(palette)
                                    }
                                    .testTag("settings_palette_${palette.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(swatchPrimary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchAccent)
                                            )
                                        }
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_dynamic_color),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = prefs.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetDynamicColor(it)
                    },
                    modifier = Modifier.testTag("settings_dynamic_color_switch")
                )
            }
        }

        // Sección Fuente de datos & Clave API protegida
        SettingsCard(
            icon = Icons.Rounded.CloudSync,
            title = stringResource(R.string.settings_section_source)
        ) {
            val sources = listOf(
                SyncSourcePreference.AUTO_WEB_FIRST to stringResource(R.string.settings_source_auto),
                SyncSourcePreference.ELTOQUE_WEB to stringResource(R.string.settings_source_eltoque_web),
                SyncSourcePreference.CUBADIVISAS to stringResource(R.string.settings_source_cubadivisas),
                SyncSourcePreference.TELEGRAM_ONLY to stringResource(R.string.settings_source_telegram),
                SyncSourcePreference.API_KEY to stringResource(R.string.settings_source_api)
            )
            val preferredLabel = sources.firstOrNull { it.first == prefs.syncSourcePreference }?.second
                ?: stringResource(R.string.settings_source_auto)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_preferred_source, preferredLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val lastSource = uiState.lastReadSource
                    val lastTs = uiState.lastReadTimestamp
                    Text(
                        text = if (lastSource != null && lastTs != null) {
                            stringResource(
                                R.string.settings_last_read_source,
                                Formatters.sourceLabel(context, lastSource),
                                Formatters.formatDateTime(lastTs)
                            )
                        } else {
                            stringResource(R.string.settings_last_read_none)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_last_read_label")
                    )
                    uiState.lastFormalTimestamp?.let { formalTs ->
                        Text(
                            text = stringResource(
                                R.string.settings_last_formal_source,
                                Formatters.formatDateTime(formalTs)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("settings_last_formal_label")
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_source_mode),
                style = MaterialTheme.typography.labelLarge
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sources.forEach { (pref, label) ->
                    FilterChip(
                        selected = prefs.syncSourcePreference == pref,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetSyncSourcePreference(pref)
                        },
                        label = { Text(label) },
                        leadingIcon = if (prefs.syncSourcePreference == pref) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_source_${pref.id}")
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_bcc_toggle),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.settings_bcc_toggle_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = prefs.includeBccOfficial,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetIncludeBccOfficial(it)
                    },
                    modifier = Modifier.testTag("settings_include_bcc_switch")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (prefs.hasApiKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(
                        if (prefs.hasApiKey) R.string.settings_api_key_configured
                        else R.string.settings_api_key_not_configured
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (prefs.hasApiKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("settings_api_key_status")
                )
            }

            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = { apiKeyDraft = it },
                label = { Text(stringResource(R.string.settings_api_key_label)) },
                placeholder = { Text(stringResource(R.string.settings_api_key_placeholder)) },
                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_api_key_input")
            )

            Text(
                text = stringResource(R.string.settings_api_key_security_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (apiKeyFeedback != ApiKeyFeedback.NONE) {
                Text(
                    text = stringResource(
                        if (apiKeyFeedback == ApiKeyFeedback.SAVED) R.string.settings_api_key_saved
                        else R.string.settings_api_key_deleted
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("settings_api_key_feedback")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (prefs.hasApiKey) {
                    val deleteInteraction = remember { MutableInteractionSource() }
                    val pillBtnShape = rememberMorphingPillShape(interactionSource = deleteInteraction)
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            apiKeyDraft = ""
                            onClearApiKey()
                            apiKeyFeedback = ApiKeyFeedback.DELETED
                        },
                        interactionSource = deleteInteraction,
                        shape = pillBtnShape,
                        modifier = Modifier
                            .height(48.dp)
                            .glassTopHighlight(shape = pillBtnShape, fadeDistance = 18.dp)
                            .testTag("settings_delete_api_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.settings_api_key_delete))
                    }
                }
                val saveInteraction = remember { MutableInteractionSource() }
                val saveBtnShape = rememberMorphingPillShape(interactionSource = saveInteraction)
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val trimmed = apiKeyDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveApiKey(trimmed)
                            apiKeyDraft = ""
                            apiKeyFeedback = ApiKeyFeedback.SAVED
                        }
                    },
                    enabled = apiKeyDraft.isNotBlank(),
                    interactionSource = saveInteraction,
                    shape = saveBtnShape,
                    modifier = Modifier
                        .height(48.dp)
                        .glassTopHighlight(shape = saveBtnShape, fadeDistance = 18.dp)
                        .testTag("settings_save_api_key_button")
                ) {
                    Text(stringResource(R.string.settings_api_key_save))
                }
            }
        }

            Spacer(Modifier.height(100.dp))
        }

        TopFixedBlurredHeader(
            hazeState = topHeaderHazeState,
            title = stringResource(R.string.settings_title),
            subtitle = stringResource(R.string.settings_subtitle),
            onMeasuredHeight = { headerHeightDp = it },
            maxContentWidth = 840.dp,
            testTag = "settings_fixed_header",
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun RateAlertRuleRow(
    code: String,
    rule: RateAlertRule,
    currentRateCup: Double?,
    onUpdateRule: (Boolean, Double?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var draftText by remember(rule.thresholdCup) {
        mutableStateOf(
            rule.thresholdCup?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else Formatters.formatCup(it)
            }.orEmpty()
        )
    }
    var savedPulse by remember { mutableStateOf(false) }

    LaunchedEffect(savedPulse) {
        if (savedPulse) {
            kotlinx.coroutines.delay(1800)
            savedPulse = false
        }
    }

    val parsedDraft = draftText.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }
    val shortCode = Formatters.currencyShortCode(code)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (rule.enabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_alert_row_$code")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CurrencyMorphAvatar(
                    code = code,
                    selected = rule.enabled,
                    size = 34.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shortCode,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (currentRateCup != null) {
                            stringResource(R.string.settings_alerts_current_rate, Formatters.formatCup(currentRateCup))
                        } else if (rule.enabled && rule.thresholdCup != null) {
                            stringResource(R.string.settings_alerts_active_badge, Formatters.formatCup(rule.thresholdCup))
                        } else {
                            stringResource(R.string.settings_alerts_inactive_badge)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = { checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val effectiveThreshold = parsedDraft ?: rule.thresholdCup ?: currentRateCup?.let {
                            kotlin.math.ceil(it + 5.0)
                        }
                        if (checked && draftText.isBlank() && effectiveThreshold != null) {
                            draftText = effectiveThreshold.toLong().toString()
                        }
                        onUpdateRule(checked, effectiveThreshold)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("settings_alert_switch_$code")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { raw ->
                        if (raw.length <= 10 && raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            draftText = raw
                        }
                    },
                    label = { Text(stringResource(R.string.settings_alerts_threshold_label)) },
                    placeholder = { Text(stringResource(R.string.settings_alerts_threshold_placeholder)) },
                    suffix = { Text("$ CUP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_alert_input_$code")
                )
                val alertInteraction = remember { MutableInteractionSource() }
                val alertSaveShape = rememberMorphingPillShape(interactionSource = alertInteraction)
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (parsedDraft != null) {
                            onUpdateRule(true, parsedDraft)
                            savedPulse = true
                        }
                    },
                    enabled = parsedDraft != null,
                    interactionSource = alertInteraction,
                    shape = alertSaveShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .glassTopHighlight(shape = alertSaveShape, fadeDistance = 18.dp)
                        .testTag("settings_alert_save_$code")
                ) {
                    Text(
                        text = if (savedPulse) {
                            stringResource(R.string.settings_alerts_saved)
                        } else {
                            stringResource(R.string.settings_alerts_save)
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(26.dp)
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = cardShape)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

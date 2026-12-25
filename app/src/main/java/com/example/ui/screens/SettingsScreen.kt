package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.remote.source.WorkerNetworkDiagnostics
import com.example.notifications.SpecialHoliday
import com.example.notifications.SpecialHolidayWorker
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.AppUpdateState
import com.example.domain.model.RateAlertRule
import com.example.domain.model.ThemeMode
import com.example.ui.components.AppUpdateContent
import com.example.ui.components.ConfirmPrimaryCurrencyDialog
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.CurrencySymbolIcon
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.currencyIconResFor
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.components.rememberMorphingToggleShape
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.palettePreviewSwatches
import com.example.ui.viewmodel.SettingsUiState
import com.example.util.Formatters
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSetPrimaryCurrency: (String) -> Unit,
    onSetSecondaryAlertCurrency: (String) -> Unit,
    onSetSyncInterval: (Int) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPalette: (AppAccentPalette) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetSnowfallEnabled: (Boolean) -> Unit = {},
    onSetRateAlertsEnabled: (Boolean) -> Unit,
    onUpdateRateAlertConfig: (
        code: String,
        targetEnabled: Boolean,
        thresholdCup: Double?,
        inclusiveThreshold: Boolean,
        riseEnabled: Boolean,
        riseAmountCup: Double?,
        baselineCup: Double?
    ) -> Unit,
    onSetIncludeBccOfficial: (Boolean) -> Unit,
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onInstallUpdate: (File) -> Unit = {},
    onOpenInstallPermissionSettings: () -> Unit = {},
    onRefreshInstallPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
    updateChannel: com.example.domain.model.UpdateChannel = com.example.domain.model.UpdateChannel.STABLE,
    automaticUpdates: Boolean = true,
    lastUpdateCheck: Long = 0L,
    onUpdateChannel: (com.example.domain.model.UpdateChannel) -> Unit = {},
    onAutomaticUpdates: (Boolean) -> Unit = {},
    developerToolsEnabled: Boolean = false,
    isSimulatingUpdate: Boolean = false,
    nextSimulatedVersionName: String = "",
    onToggleSimulateUpdate: (Boolean) -> Unit = {},
    onOpenSimulatedUpdateModal: () -> Unit = {},
    onDisableDeveloperTools: () -> Unit = {}
) {
    val context = LocalContext.current
    val logScope = rememberCoroutineScope()
    var exportingLog by remember { mutableStateOf(false) }
    var selectedHoliday by remember { mutableStateOf(SpecialHoliday.CHRISTMAS_EVE) }
    var holidayMenuExpanded by remember { mutableStateOf(false) }
    var pendingHolidayTest by remember { mutableStateOf(false) }
    val holidayTestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingHolidayTest) {
            pendingHolidayTest = false
            val messageRes = if (granted && SpecialHolidayWorker.sendTestNotification(context, selectedHoliday)) {
                R.string.dev_tools_holiday_sent
            } else {
                R.string.dev_tools_holiday_blocked
            }
            android.widget.Toast.makeText(context, messageRes, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val haptic = LocalHapticFeedback.current
    val prefs = uiState.preferences

    var notificationPermissionDenied by remember { mutableStateOf(false) }
    var pendingPrimaryCurrency by rememberSaveable { mutableStateOf<String?>(null) }

    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionDenied = !granted
        onSetRateAlertsEnabled(granted)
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
            // 1. Moneda principal (con confirmación previa al cambiar)
            SettingsCard(
                icon = Icons.Rounded.Star,
                title = stringResource(R.string.settings_section_general)
            ) {
                val primaryCode = AlertCurrencies.normalizeCode(prefs.primaryCurrency)
                val primaryRate = uiState.currentRatesByCode[primaryCode]
                val activeCurrencyShape = RoundedCornerShape(18.dp)
                Surface(
                    shape = activeCurrencyShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(activeCurrencyShape)
                        .glassTopHighlight(shape = activeCurrencyShape, fadeDistance = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CurrencyMorphAvatar(
                            code = primaryCode,
                            selected = true,
                            size = 40.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Formatters.currencyShortCode(primaryCode),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (primaryRate != null) {
                                    stringResource(
                                        R.string.settings_primary_currency_rate,
                                        Formatters.currencyShortCode(primaryCode),
                                        Formatters.formatCup(primaryRate)
                                    )
                                } else {
                                    stringResource(R.string.settings_primary_currency)
                                },
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = stringResource(R.string.settings_primary_currency_active_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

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
                        val normalized = AlertCurrencies.normalizeCode(code)
                        val selected = primaryCode == normalized
                        val chipIconRes = currencyIconResFor(code)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!selected) {
                                    pendingPrimaryCurrency = code
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            leadingIcon = chipIconRes?.let {
                                {
                                    CurrencySymbolIcon(
                                        code = code,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        boxSize = 15.dp
                                    )
                                }
                            },
                            label = {
                                Text(
                                    if (chipIconRes != null) Formatters.currencyShortCode(code)
                                    else Formatters.currencyBadgeLabel(code)
                                )
                            },
                            modifier = Modifier.testTag("settings_currency_$code")
                        )
                    }
                }
            }

            // 2. Alertas de tasa (local) — Moneda actual y Otra moneda X (cuando suba +X o llegue a X)
            SettingsCard(
                icon = Icons.Rounded.NotificationsActive,
                iconTint = MaterialTheme.colorScheme.primary,
                title = stringResource(R.string.settings_section_alerts)
            ) {
                val masterContainerColor by animateColorAsState(
                    targetValue = if (prefs.rateAlertsEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    label = "alertsMasterBg"
                )
                val masterShape = RoundedCornerShape(20.dp)
                Surface(
                    shape = masterShape,
                    color = masterContainerColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassTopHighlight(shape = masterShape, fadeDistance = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_alerts_master),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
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
                }

                AnimatedVisibility(visible = notificationPermissionDenied) {
                    val permShape = RoundedCornerShape(14.dp)
                    Surface(
                        shape = permShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(permShape)
                            .glassTopHighlight(shape = permShape, fadeDistance = 12.dp)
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
                    val primaryCode = AlertCurrencies.normalizeCode(prefs.primaryCurrency)
                    val secondaryOptions = uiState.availableCurrencies
                        .map(AlertCurrencies::normalizeCode)
                        .distinct()
                        .filter { it != primaryCode }
                        .ifEmpty { listOf(if (primaryCode == "EUR") "USD" else "EUR") }
                    val storedSecondary = AlertCurrencies.normalizeCode(prefs.secondaryAlertCurrency)
                    val secondaryCode = if (storedSecondary in secondaryOptions) {
                        storedSecondary
                    } else {
                        secondaryOptions.first()
                    }

                    val primaryRule = prefs.rateAlertRules[primaryCode] ?: RateAlertRule(code = primaryCode)
                    val secondaryRule = prefs.rateAlertRules[secondaryCode] ?: RateAlertRule(code = secondaryCode)

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Moneda actual
                        MonitoredCurrencyAlertCard(
                            code = primaryCode,
                            slotLabel = stringResource(R.string.settings_alerts_current_slot_badge),
                            isPrimarySlot = true,
                            rule = primaryRule,
                            currentRateCup = uiState.currentRatesByCode[primaryCode],
                            onSaveConfig = { targetEnabled, threshold, riseEnabled, riseAmount, baseline ->
                                onUpdateRateAlertConfig(
                                    primaryCode,
                                    targetEnabled,
                                    threshold,
                                    true,
                                    riseEnabled,
                                    riseAmount,
                                    baseline
                                )
                            }
                        )

                        // Selector de otra moneda X + tarjeta de monitoreo
                        val secondaryPickerShape = RoundedCornerShape(22.dp)
                        Surface(
                            shape = secondaryPickerShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(secondaryPickerShape)
                                .glassTopHighlight(shape = secondaryPickerShape, fadeDistance = 18.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_alerts_pick_secondary),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    secondaryOptions.forEach { optionCode ->
                                        val isChosen = optionCode == secondaryCode
                                        val optionIconRes = currencyIconResFor(optionCode)
                                        FilterChip(
                                            selected = isChosen,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSetSecondaryAlertCurrency(optionCode)
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            leadingIcon = optionIconRes?.let {
                                                {
                                                    CurrencySymbolIcon(
                                                        code = optionCode,
                                                        tint = if (isChosen) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        boxSize = 14.dp
                                                    )
                                                }
                                            },
                                            label = { Text(Formatters.currencyShortCode(optionCode)) },
                                            modifier = Modifier.testTag("settings_alert_secondary_picker_$optionCode")
                                        )
                                    }
                                }

                                MonitoredCurrencyAlertCard(
                                    code = secondaryCode,
                                    slotLabel = stringResource(R.string.settings_alerts_secondary_slot_badge),
                                    isPrimarySlot = false,
                                    rule = secondaryRule,
                                    currentRateCup = uiState.currentRatesByCode[secondaryCode],
                                    onSaveConfig = { targetEnabled, threshold, riseEnabled, riseAmount, baseline ->
                                        onUpdateRateAlertConfig(
                                            secondaryCode,
                                            targetEnabled,
                                            threshold,
                                            true,
                                            riseEnabled,
                                            riseAmount,
                                            baseline
                                        )
                                    }
                                )
                            }
                        }

                        // Mostrar accesos rápidos si existen otras divisas con reglas activas configuradas previamente
                        val extraActiveCodes = prefs.rateAlertRules.values
                            .filter { (it.enabled || it.riseEnabled) && it.code != primaryCode && it.code != secondaryCode }
                            .map { it.code }
                        if (extraActiveCodes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_alerts_extra_active),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    extraActiveCodes.forEach { extraCode ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onSetSecondaryAlertCurrency(extraCode) },
                                            label = { Text(Formatters.currencyShortCode(extraCode)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Datos y sincronización
            SettingsCard(
                icon = Icons.Rounded.CloudSync,
                title = stringResource(R.string.settings_section_source)
            ) {
                // Estado de lecturas
                val statusCardShape = RoundedCornerShape(20.dp)
                Surface(
                    shape = statusCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(statusCardShape)
                        .glassTopHighlight(shape = statusCardShape, fadeDistance = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_source_status_title),
                            style = MaterialTheme.typography.titleSmall,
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Frecuencia de sincronización en segundo plano (ButtonGroup M3 Expressive)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_sync_frequency),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                val intervals = listOf(
                    15 to stringResource(R.string.settings_freq_15),
                    30 to stringResource(R.string.settings_freq_30),
                    60 to stringResource(R.string.settings_freq_60),
                    0 to stringResource(R.string.settings_freq_manual)
                )
                ButtonGroup(
                    overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                    expandedRatio = 1f,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    intervals.forEachIndexed { idx, (minutes, label) ->
                        customItem(
                            buttonGroupContent = {
                                val checked = prefs.syncIntervalMinutes == minutes
                                val freqInteraction = remember { MutableInteractionSource() }
                                val freqShape = rememberMorphingToggleShape(
                                    checked = checked,
                                    isFirst = idx == 0,
                                    isLast = idx == intervals.lastIndex,
                                    interactionSource = freqInteraction
                                )
                                ToggleButton(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetSyncInterval(minutes)
                                        }
                                    },
                                    interactionSource = freqInteraction,
                                    shapes = ToggleButtonShapes(
                                        shape = freqShape,
                                        pressedShape = freqShape,
                                        checkedShape = freqShape
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .glassTopHighlight(shape = freqShape, fadeDistance = 16.dp)
                                        .testTag("settings_freq_$minutes")
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            menuContent = { menuState ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        onSetSyncInterval(minutes)
                                        menuState.dismiss()
                                    }
                                )
                            }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_sync_respect_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Incluir tasas oficiales del BCC
                val bccToggleShape = RoundedCornerShape(18.dp)
                Surface(
                    shape = bccToggleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bccToggleShape)
                        .glassTopHighlight(shape = bccToggleShape, fadeDistance = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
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
                }
            }

            // 4. Apariencia Material 3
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
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                                        .heightIn(min = 48.dp)
                                        .glassTopHighlight(shape = themeShape, fadeDistance = 18.dp)
                                        .testTag("settings_theme_${mode.id}")
                                ) {
                                    Text(label, maxLines = 1)
                                }
                            },
                            menuContent = { menuState ->
                                DropdownMenuItem(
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
                    AppAccentPalette.AZUL_BOVEDA to stringResource(R.string.settings_palette_azul_boveda),
                    AppAccentPalette.EURO_CLASICO to stringResource(R.string.settings_palette_euro_clasico)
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
                                            maxLines = 1,
                                            modifier = if (palette == AppAccentPalette.EURO_CLASICO) {
                                                Modifier.weight(1f)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        if (palette == AppAccentPalette.EURO_CLASICO) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                                },
                                                modifier = Modifier.testTag("settings_palette_granate_chip")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Favorite,
                                                        contentDescription = null,
                                                        tint = if (isSelected) {
                                                            MaterialTheme.colorScheme.onSecondary
                                                        } else {
                                                            swatchPrimary
                                                        },
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.settings_palette_granate_dedication_chip),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.onSecondary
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

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_snowfall_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_snowfall_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = prefs.snowfallEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetSnowfallEnabled(it)
                        },
                        modifier = Modifier.testTag("settings_snowfall_switch")
                    )
                }
            }

            // Actualizaciones desde GitHub Releases
            SettingsCard(
                icon = Icons.Rounded.SystemUpdate,
                title = stringResource(R.string.settings_section_updates)
            ) {
                com.example.ui.components.UpdatePreferences(
                    channel = updateChannel,
                    automatic = automaticUpdates,
                    lastCheck = lastUpdateCheck,
                    busy = updateState is AppUpdateState.Checking || updateState is AppUpdateState.Downloading,
                    onChannel = onUpdateChannel,
                    onAutomatic = onAutomaticUpdates
                )
                AppUpdateContent(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onCancelDownload = onCancelUpdateDownload,
                    onInstallApk = onInstallUpdate,
                    onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                    onRefreshInstallPermission = onRefreshInstallPermission
                )
            }

            AnimatedVisibility(visible = developerToolsEnabled) {
                SettingsCard(
                    icon = Icons.Rounded.DeveloperMode,
                    title = stringResource(R.string.dev_tools_title),
                    iconTint = MaterialTheme.colorScheme.tertiary
                ) {
                    Text(
                        text = stringResource(R.string.dev_tools_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.dev_tools_network_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val noReport = stringResource(R.string.dev_tools_network_empty)
                    val reportTitle = stringResource(R.string.dev_tools_network_export)
                    FilledTonalButton(
                        onClick = {
                            if (!exportingLog) {
                                exportingLog = true
                                logScope.launch {
                                    try {
                                        val report = WorkerNetworkDiagnostics.report().ifBlank { noReport }
                                        val file = withContext(Dispatchers.IO) {
                                            val dir = File(context.cacheDir, "shared_diagnostics").apply { mkdirs() }
                                            File(dir, "elCAMBIO-network.log").apply {
                                                writeText("elCAMBIO ${com.example.BuildConfig.VERSION_NAME} · R07.1\n" + report)
                                            }
                                        }
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            clipData = android.content.ClipData.newRawUri(reportTitle, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, reportTitle))
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (_: Exception) {
                                        android.widget.Toast.makeText(context, R.string.dev_tools_network_export_error, android.widget.Toast.LENGTH_SHORT).show()
                                    } finally {
                                        exportingLog = false
                                    }
                                }
                            }
                        },
                        enabled = !exportingLog,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(reportTitle)
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Text(
                        text = stringResource(R.string.dev_tools_holiday_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.dev_tools_holiday_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { holidayMenuExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("dev_tools_holiday_picker")
                        ) {
                            Text(
                                text = "${selectedHoliday.windowLabel()} — ${stringResource(selectedHoliday.title)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null
                            )
                        }
                        DropdownMenu(
                            expanded = holidayMenuExpanded,
                            onDismissRequest = { holidayMenuExpanded = false }
                        ) {
                            SpecialHoliday.entries.forEach { holiday ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${holiday.windowLabel()} — ${stringResource(holiday.title)}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    onClick = {
                                        selectedHoliday = holiday
                                        holidayMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                pendingHolidayTest = true
                                holidayTestLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val messageRes = if (SpecialHolidayWorker.sendTestNotification(context, selectedHoliday)) {
                                    R.string.dev_tools_holiday_sent
                                } else {
                                    R.string.dev_tools_holiday_blocked
                                }
                                android.widget.Toast.makeText(context, messageRes, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dev_tools_holiday_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.dev_tools_holiday_send))
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_tools_simulate_update_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(
                                    R.string.dev_tools_simulate_update_desc,
                                    nextSimulatedVersionName.ifBlank { "x.x.x" }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = isSimulatingUpdate,
                            onCheckedChange = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSimulateUpdate(enabled)
                            },
                            modifier = Modifier.testTag("dev_tools_simulate_update_switch")
                        )
                    }

                    AnimatedVisibility(visible = isSimulatingUpdate) {
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSimulatedUpdateModal()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("dev_tools_open_modal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.dev_tools_open_simulated_modal))
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDisableDeveloperTools()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dev_tools_disable_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.dev_tools_disable_button))
                    }
                }
            }

            Spacer(Modifier.height(100.dp))
        }

        TopFixedBlurredHeader(
            hazeState = topHeaderHazeState,
            title = stringResource(R.string.settings_title),
            subtitle = "",
            onMeasuredHeight = { headerHeightDp = it },
            maxContentWidth = 840.dp,
            testTag = "settings_fixed_header",
            modifier = Modifier.align(Alignment.TopCenter)
        )

        pendingPrimaryCurrency?.let { candidateCode ->
            ConfirmPrimaryCurrencyDialog(
                targetCode = candidateCode,
                onConfirm = {
                    pendingPrimaryCurrency = null
                    onSetPrimaryCurrency(candidateCode)
                },
                onDismiss = { pendingPrimaryCurrency = null }
            )
        }
    }
}

@Composable
private fun MonitoredCurrencyAlertCard(
    code: String,
    slotLabel: String,
    isPrimarySlot: Boolean,
    rule: RateAlertRule,
    currentRateCup: Double?,
    onSaveConfig: (
        targetEnabled: Boolean,
        thresholdCup: Double?,
        riseEnabled: Boolean,
        riseAmountCup: Double?,
        baselineCup: Double?
    ) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val initialTargetText = remember(code, rule.thresholdCup) {
        rule.thresholdCup?.let {
            if (it % 1.0 == 0.0) it.toLong().toString() else Formatters.formatCup(it)
        }.orEmpty()
    }
    val initialRiseText = remember(code, rule.riseAmountCup) {
        rule.riseAmountCup?.let {
            if (it % 1.0 == 0.0) it.toLong().toString() else Formatters.formatCup(it)
        }.orEmpty()
    }
    var targetDraft by remember(code, rule.thresholdCup) { mutableStateOf(initialTargetText) }
    var riseDraft by remember(code, rule.riseAmountCup) { mutableStateOf(initialRiseText) }
    var savedPulse by remember(code) { mutableStateOf(false) }

    LaunchedEffect(savedPulse) {
        if (savedPulse) {
            kotlinx.coroutines.delay(1800)
            savedPulse = false
        }
    }

    val parsedTarget = targetDraft.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }
    val parsedRise = riseDraft.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }
    val shortCode = Formatters.currencyShortCode(code)
    val anyActive = rule.enabled || rule.riseEnabled

    val cardBg by animateColorAsState(
        targetValue = when {
            anyActive && isPrimarySlot -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            anyActive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "alertCurrencyBg_$code"
    )
    val cardShape = RoundedCornerShape(20.dp)

    Surface(
        shape = cardShape,
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .glassTopHighlight(shape = cardShape, fadeDistance = 16.dp)
            .testTag("settings_alert_row_$code")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CurrencyMorphAvatar(
                    code = code,
                    selected = anyActive,
                    size = 38.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = shortCode,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isPrimarySlot) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = slotLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPrimarySlot) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (currentRateCup != null) {
                            stringResource(R.string.settings_alerts_current_rate, Formatters.formatCup(currentRateCup))
                        } else {
                            stringResource(R.string.settings_alerts_inactive_badge)
                        },
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Opción 1: Cuando llegue a una cantidad X (CUP)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timeline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_alerts_target_toggle),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val effectiveTarget = parsedTarget ?: rule.thresholdCup ?: currentRateCup?.let {
                                ceil(it + 5.0)
                            }
                            if (checked && targetDraft.isBlank() && effectiveTarget != null) {
                                targetDraft = effectiveTarget.toLong().toString()
                            }
                            onSaveConfig(
                                checked && effectiveTarget != null,
                                effectiveTarget,
                                rule.riseEnabled,
                                parsedRise ?: rule.riseAmountCup,
                                rule.baselineCup ?: currentRateCup
                            )
                        },
                        modifier = Modifier.testTag("settings_alert_switch_$code")
                    )
                }

                OutlinedTextField(
                    value = targetDraft,
                    onValueChange = { raw ->
                        if (raw.length <= 10 && raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            targetDraft = raw
                        }
                    },
                    label = { Text(stringResource(R.string.settings_alerts_threshold_label)) },
                    placeholder = { Text(stringResource(R.string.settings_alerts_threshold_placeholder)) },
                    suffix = { Text("CUP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_alert_input_$code")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Opción 2: Cuando suba una cantidad X (+CUP)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_alerts_rise_toggle),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Switch(
                        checked = rule.riseEnabled,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val effectiveRise = parsedRise ?: rule.riseAmountCup ?: 10.0
                            if (checked && riseDraft.isBlank()) {
                                riseDraft = effectiveRise.toLong().toString()
                            }
                            onSaveConfig(
                                rule.enabled,
                                parsedTarget ?: rule.thresholdCup,
                                checked,
                                effectiveRise,
                                currentRateCup ?: rule.baselineCup
                            )
                        },
                        modifier = Modifier.testTag("settings_alert_rise_switch_$code")
                    )
                }

                OutlinedTextField(
                    value = riseDraft,
                    onValueChange = { raw ->
                        if (raw.length <= 10 && raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            riseDraft = raw
                        }
                    },
                    label = { Text(stringResource(R.string.settings_alerts_rise_label)) },
                    placeholder = { Text(stringResource(R.string.settings_alerts_rise_placeholder)) },
                    suffix = { Text("+CUP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_alert_rise_input_$code")
                )

                val previewRise = parsedRise ?: rule.riseAmountCup
                val previewBase = currentRateCup ?: rule.baselineCup
                if (previewRise != null && previewRise > 0.0) {
                    Text(
                        text = if (previewBase != null && previewBase > 0.0) {
                            stringResource(
                                R.string.settings_alerts_rise_baseline_hint,
                                Formatters.formatCup(previewBase),
                                Formatters.formatCup(previewBase + previewRise)
                            )
                        } else {
                            stringResource(R.string.settings_alerts_rise_baseline_pending)
                        },
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Botón guardar / actualizar reglas
            val alertInteraction = remember { MutableInteractionSource() }
            val alertSaveShape = rememberMorphingPillShape(interactionSource = alertInteraction)
            val canSave = parsedTarget != null || parsedRise != null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val targetEdited = targetDraft != initialTargetText
                        val riseEdited = riseDraft != initialRiseText
                        val bothOff = !rule.enabled && !rule.riseEnabled
                        val nextTargetEnabled = parsedTarget != null &&
                            (rule.enabled || targetEdited || bothOff)
                        val nextRiseEnabled = parsedRise != null &&
                            (rule.riseEnabled || riseEdited || bothOff)
                        onSaveConfig(
                            nextTargetEnabled,
                            parsedTarget,
                            nextRiseEnabled,
                            parsedRise,
                            currentRateCup ?: rule.baselineCup
                        )
                        savedPulse = true
                    },
                    enabled = canSave,
                    interactionSource = alertInteraction,
                    shape = alertSaveShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .glassTopHighlight(shape = alertSaveShape, fadeDistance = 16.dp)
                        .testTag("settings_alert_save_$code")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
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

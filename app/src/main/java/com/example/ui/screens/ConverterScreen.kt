package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.CurrencySymbolIcon
import com.example.ui.components.ExpressiveMorphSurface
import com.example.ui.components.RollingNumberText
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.currencyIconResFor
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.viewmodel.ConverterLimitAlert
import com.example.ui.viewmodel.ConverterUiState
import com.example.util.Formatters
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs

@Composable
fun ConverterScreen(
    uiState: ConverterUiState,
    widthSizeClass: WindowWidthSizeClass,
    onSelectCurrency: (String) -> Unit,
    onToggleDirection: () -> Unit,
    onAdjustRateOffset: (Double) -> Unit,
    onSetRateOffsetText: (String) -> Unit,
    onResetRateOffset: () -> Unit,
    onAppendDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onQuickAmount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isWide = widthSizeClass != WindowWidthSizeClass.Compact
    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(uiState.limitAlert) {
        if (uiState.limitAlert != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeightDp,
                    bottom = 14.dp
                )
                .widthIn(max = 960.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

        if (uiState.availableRates.isEmpty()) {
            val noticeShape = RoundedCornerShape(24.dp)
            Surface(
                shape = noticeShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTopHighlight(shape = noticeShape)
                    .testTag("converter_empty_notice")
            ) {
                Text(
                    text = stringResource(R.string.converter_no_rate),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                ConverterDisplayPanel(
                    uiState = uiState,
                    onToggleDirection = onToggleDirection,
                    onAdjustRateOffset = onAdjustRateOffset,
                    onSetRateOffsetText = onSetRateOffsetText,
                    onResetRateOffset = onResetRateOffset,
                    onQuickAmount = onQuickAmount,
                    modifier = Modifier.weight(1f)
                )
                ExpressiveNumericKeypad(
                    onDigit = onAppendDigit,
                    onBackspace = onBackspace,
                    onClear = onClear,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            ConverterDisplayPanel(
                uiState = uiState,
                onToggleDirection = onToggleDirection,
                onAdjustRateOffset = onAdjustRateOffset,
                onSetRateOffsetText = onSetRateOffsetText,
                onResetRateOffset = onResetRateOffset,
                onQuickAmount = onQuickAmount,
                modifier = Modifier.fillMaxWidth()
            )
            ExpressiveNumericKeypad(
                onDigit = onAppendDigit,
                onBackspace = onBackspace,
                onClear = onClear,
                modifier = Modifier.fillMaxWidth()
            )
        }

            Spacer(Modifier.height(92.dp))
        }

        TopFixedBlurredHeader(
            hazeState = topHeaderHazeState,
            title = stringResource(R.string.converter_title),
            subtitle = "",
            onMeasuredHeight = { headerHeightDp = it },
            maxContentWidth = 960.dp,
            testTag = "converter_fixed_header",
            trailingContent = if (uiState.availableRates.isNotEmpty()) {
                {
                    ConverterHeaderCurrencySelector(
                        uiState = uiState,
                        onSelectCurrency = onSelectCurrency
                    )
                }
            } else {
                null
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConverterHeaderCurrencySelector(
    uiState: ConverterUiState,
    onSelectCurrency: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    val arrowMenuRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "splitArrow"
    )
    val selectCurrencyCd = stringResource(R.string.converter_select_currency_cd)
    val menuExpandedState = stringResource(R.string.converter_menu_expanded)
    val menuCollapsedState = stringResource(R.string.converter_menu_collapsed)

    Box {
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.TonalLeadingButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("converter_currency_split")
                ) {
                    AnimatedContent(
                        targetState = uiState.selectedCurrency,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "headerCurrencyChip"
                    ) { code ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CurrencyMorphAvatar(
                                code = code,
                                selected = true,
                                size = 20.dp
                            )
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(
                                text = Formatters.currencyShortCode(code),
                                maxLines = 1
                            )
                        }
                    }
                }
            },
            trailingButton = {
                SplitButtonDefaults.TonalTrailingButton(
                    checked = menuExpanded,
                    onCheckedChange = { menuExpanded = it },
                    modifier = Modifier.semantics {
                        stateDescription = if (menuExpanded) menuExpandedState else menuCollapsedState
                        contentDescription = selectCurrencyCd
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier
                            .size(SplitButtonDefaults.TrailingIconSize)
                            .graphicsLayer { rotationZ = arrowMenuRotation }
                    )
                }
            }
        )

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            uiState.availableRates.forEach { rate ->
                val dropdownBadgeLabel = if (currencyIconResFor(rate.code) != null) {
                    Formatters.currencyShortCode(rate.code)
                } else {
                    Formatters.currencyBadgeLabel(rate.code)
                }
                DropdownMenuItem(
                    text = {
                        Text("$dropdownBadgeLabel · ${Formatters.formatCup(rate.cup)} CUP")
                    },
                    leadingIcon = {
                        CurrencyMorphAvatar(
                            code = rate.code,
                            selected = rate.code == uiState.selectedCurrency,
                            size = 22.dp
                        )
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCurrency(rate.code)
                        menuExpanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ConverterDisplayPanel(
    uiState: ConverterUiState,
    onToggleDirection: () -> Unit,
    onAdjustRateOffset: (Double) -> Unit,
    onSetRateOffsetText: (String) -> Unit,
    onResetRateOffset: () -> Unit,
    onQuickAmount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    val swapRotation by animateFloatAsState(
        targetValue = if (uiState.foreignToCup) 0f else 180f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swapRotation"
    )

    val fromCode = if (uiState.foreignToCup) uiState.selectedCurrency else "CUP"
    val toCode = if (uiState.foreignToCup) "CUP" else uiState.selectedCurrency
    val fromLabel = Formatters.currencyBadgeLabel(fromCode)
    val toLabel = Formatters.currencyBadgeLabel(toCode)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Etiqueta compacta con la tasa aplicada animada al cambiar divisa o ajuste
        val hasBaseRateHeader = uiState.baseRateCup != null &&
            uiState.baseRateCup.isFinite() &&
            uiState.baseRateCup > 0.0
        val rateCup = uiState.currentRateCup
        val baseCup = uiState.baseRateCup
        val hasOffset = abs(uiState.rateOffsetCup) >= 0.005
        val rateStatusText = when {
            rateCup != null && baseCup != null && uiState.isRateAvailable && hasOffset -> {
                stringResource(
                    R.string.converter_rate_used_with_offset,
                    Formatters.currencyShortCode(uiState.selectedCurrency),
                    Formatters.formatCup(rateCup),
                    Formatters.formatCup(baseCup)
                )
            }
            rateCup != null && uiState.isRateAvailable -> {
                stringResource(
                    R.string.converter_rate_used,
                    Formatters.currencyShortCode(uiState.selectedCurrency),
                    Formatters.formatCup(rateCup)
                )
            }
            hasBaseRateHeader && !uiState.isOffsetValid -> {
                stringResource(R.string.converter_offset_invalid)
            }
            else -> {
                stringResource(R.string.converter_rate_unavailable)
            }
        }
        AnimatedContent(
            targetState = rateStatusText,
            transitionSpec = {
                if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            },
            label = "converterRateLabelAnim"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (uiState.isRateAvailable) {
                    if (hasOffset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .testTag("converter_rate_label")
            )
        }

        val sourceForMeta = uiState.informalSource
        val tsForMeta = uiState.informalTimestamp
        if (sourceForMeta != null && tsForMeta != null) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val sourceLabel = Formatters.sourceShortLabel(context, sourceForMeta)
            val tsText = Formatters.formatCompactDateTime(tsForMeta)
            if (uiState.isStale) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("converter_stale_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.converter_stale_banner, sourceLabel, tsText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.converter_source_meta, sourceLabel, tsText),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .testTag("converter_source_meta")
                )
            }
        }

        // Barra compacta para ajuste callejero (± CUP) sobre la tasa base
        if (uiState.baseRateCup != null && uiState.baseRateCup > 0.0) {
            ConverterOffsetBar(
                offsetText = uiState.rateOffsetText,
                offsetCup = uiState.rateOffsetCup,
                isOffsetValid = uiState.isOffsetValid,
                onAdjustOffset = { delta ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAdjustRateOffset(delta)
                },
                onSetOffsetText = onSetRateOffsetText,
                onResetOffset = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onResetRateOffset()
                }
            )
        }

        val hasBaseRate = uiState.baseRateCup != null && uiState.baseRateCup > 0.0
        if (!hasBaseRate) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_rate_unavailable_banner")
            ) {
                Text(
                    text = stringResource(
                        R.string.converter_rate_unavailable_hint,
                        Formatters.currencyShortCode(uiState.selectedCurrency)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        } else if (!uiState.isOffsetValid) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_offset_invalid_banner")
            ) {
                Text(
                    text = stringResource(R.string.converter_offset_invalid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.limitAlert != null,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(140)) + shrinkVertically(tween(160))
        ) {
            val alertText = when (uiState.limitAlert) {
                ConverterLimitAlert.INPUT_MAX -> stringResource(
                    R.string.converter_limit_amount_alert,
                    Formatters.formatCup(com.example.ui.viewmodel.ConverterViewModel.MAX_INPUT_AMOUNT),
                    Formatters.currencyShortCode(fromCode)
                )
                ConverterLimitAlert.RESULT_MAX -> stringResource(R.string.converter_limit_result_alert)
                null -> ""
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_limit_alert_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = alertText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        // Tarjeta de entrada y resultado compacta con botón de intercambio destacado
        val displayCardShape = RoundedCornerShape(24.dp)
        Card(
            shape = displayCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .glassTopHighlight(shape = displayCardShape)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = fromCode,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                        },
                        label = "converterFromCode"
                    ) { code ->
                        val fromIconRes = currencyIconResFor(code)
                        if (fromIconRes != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CurrencySymbolIcon(
                                    code = code,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    boxSize = 16.dp
                                )
                                Text(
                                    text = Formatters.currencyShortCode(code),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        } else {
                            Text(
                                text = Formatters.currencyBadgeLabel(code),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    RollingNumberText(
                        text = if (uiState.isInputEmpty) {
                            stringResource(R.string.converter_result_placeholder)
                        } else {
                            "${Formatters.currencySymbol(fromCode)}${uiState.inputText}"
                        },
                        style = MaterialTheme.typography.headlineMedium.merge(TabularNumericStyle),
                        color = if (uiState.isInputValid) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.testTag("converter_input_value")
                    )
                }

                if (!uiState.isInputValid) {
                    Text(
                        text = stringResource(R.string.converter_invalid_input),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("converter_invalid_input_error")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleDirection()
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .glassTopHighlight(shape = CircleShape, fadeDistance = 18.dp)
                            .graphicsLayer { rotationZ = swapRotation }
                            .testTag("converter_swap_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = stringResource(R.string.converter_swap_cd),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                val resultShape = RoundedCornerShape(18.dp)
                Surface(
                    shape = resultShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassTopHighlight(shape = resultShape, fadeDistance = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.converter_unit_output, toCode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AnimatedContent(
                                targetState = toCode,
                                transitionSpec = {
                                    if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                                    else fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                                },
                                label = "converterToCode"
                            ) { code ->
                                val toIconRes = currencyIconResFor(code)
                                if (toIconRes != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        CurrencySymbolIcon(
                                            code = code,
                                            tint = MaterialTheme.colorScheme.primary,
                                            boxSize = 15.dp
                                        )
                                        Text(
                                            text = Formatters.currencyShortCode(code),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    Text(
                                        text = Formatters.currencyBadgeLabel(code),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        val result = uiState.convertedResult
                        if (!uiState.isRateAvailable) {
                            Text(
                                text = stringResource(R.string.converter_rate_unavailable),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("converter_result_value")
                            )
                        } else if (result == null || uiState.isInputEmpty || !uiState.isInputValid) {
                            Text(
                                text = stringResource(R.string.converter_result_placeholder),
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("converter_result_value")
                            )
                        } else {
                            RollingNumberText(
                                text = "${Formatters.currencySymbol(toCode)}${Formatters.formatCup(result)}",
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("converter_result_value")
                            )
                        }
                    }
                }
            }
        }

        // Chips de montos rápidos compactos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val quickSymbol = Formatters.currencySymbol(fromCode)
            listOf("10", "20", "50", "100", "500", "1000").forEach { preset ->
                AssistChip(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAmount(preset)
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    label = { Text("$quickSymbol$preset", style = MaterialTheme.typography.labelMedium) }
                )
            }
        }
    }
}

@Composable
private fun ExpressiveNumericKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        listOf(".", "0", "⌫")
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val isAction = key == "⌫"
                    ExpressiveMorphSurface(
                        onClick = {
                            if (isAction) onBackspace() else onDigit(key)
                        },
                        containerColor = if (isAction) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        restingCorner = 18.dp,
                        pressedCorner = 10.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("keypad_$key")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isAction) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = stringResource(R.string.converter_backspace_cd),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        ExpressiveMorphSurface(
            onClick = onClear,
            containerColor = MaterialTheme.colorScheme.primary,
            restingCorner = 18.dp,
            pressedCorner = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("keypad_clear")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.converter_clear),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@Composable
private fun ConverterOffsetBar(
    offsetText: String,
    offsetCup: Double,
    isOffsetValid: Boolean,
    onAdjustOffset: (Double) -> Unit,
    onSetOffsetText: (String) -> Unit,
    onResetOffset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barShape = RoundedCornerShape(18.dp)
    val hasOffset = offsetText.isNotEmpty() || abs(offsetCup) >= 0.005
    val inputCd = stringResource(R.string.converter_offset_input_cd)
    val inputShape = RoundedCornerShape(12.dp)

    Surface(
        shape = barShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (!isOffsetValid) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(barShape)
            .glassTopHighlight(shape = barShape, fadeDistance = 14.dp)
            .testTag("converter_offset_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.converter_offset_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            ExpressiveMorphSurface(
                onClick = { onAdjustOffset(-10.0) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                restingCorner = 14.dp,
                pressedCorner = 8.dp,
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .height(48.dp)
                    .testTag("converter_offset_minus_10")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.converter_offset_minus_10),
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            Surface(
                shape = inputShape,
                color = if (!isOffsetValid) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (!isOffsetValid) {
                        MaterialTheme.colorScheme.error
                    } else if (hasOffset) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier
                    .widthIn(min = 64.dp, max = 82.dp)
                    .heightIn(min = 48.dp)
                    .clip(inputShape)
                    .glassTopHighlight(shape = inputShape, fadeDistance = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    if (offsetText.isEmpty()) {
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
                            textAlign = TextAlign.Center
                        )
                    }
                    BasicTextField(
                        value = offsetText,
                        onValueChange = { raw ->
                            if (raw.length <= 10 && raw.all { it.isDigit() || it == '+' || it == '-' || it == '.' || it == ',' }) {
                                onSetOffsetText(raw)
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle).copy(
                            color = if (isOffsetValid) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = inputCd }
                            .testTag("converter_offset_input")
                    )
                }
            }

            ExpressiveMorphSurface(
                onClick = { onAdjustOffset(10.0) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                restingCorner = 14.dp,
                pressedCorner = 8.dp,
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .height(48.dp)
                    .testTag("converter_offset_plus_10")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.converter_offset_plus_10),
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            if (hasOffset) {
                IconButton(
                    onClick = onResetOffset,
                    modifier = Modifier.testTag("converter_offset_reset")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.converter_offset_reset_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

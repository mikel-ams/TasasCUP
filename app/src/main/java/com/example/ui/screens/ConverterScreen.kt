package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SwapVert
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
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.ExpressiveMorphSurface
import com.example.ui.components.RollingNumberText
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.viewmodel.ConverterUiState
import com.example.util.Formatters
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun ConverterScreen(
    uiState: ConverterUiState,
    widthSizeClass: WindowWidthSizeClass,
    hazeState: HazeState,
    onSelectCurrency: (String) -> Unit,
    onToggleDirection: () -> Unit,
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
                    onSelectCurrency = onSelectCurrency,
                    onToggleDirection = onToggleDirection,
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
                onSelectCurrency = onSelectCurrency,
                onToggleDirection = onToggleDirection,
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
            subtitle = stringResource(R.string.converter_subtitle),
            onMeasuredHeight = { headerHeightDp = it },
            maxContentWidth = 960.dp,
            testTag = "converter_fixed_header",
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConverterDisplayPanel(
    uiState: ConverterUiState,
    onSelectCurrency: (String) -> Unit,
    onToggleDirection: () -> Unit,
    onQuickAmount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    val swapRotation by animateFloatAsState(
        targetValue = if (uiState.foreignToCup) 0f else 180f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swapRotation"
    )
    val arrowMenuRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "splitArrow"
    )

    val fromCode = if (uiState.foreignToCup) uiState.selectedCurrency else "CUP"
    val toCode = if (uiState.foreignToCup) "CUP" else uiState.selectedCurrency
    val fromLabel = Formatters.currencyBadgeLabel(fromCode)
    val toLabel = Formatters.currencyBadgeLabel(toCode)
    val selectCurrencyCd = stringResource(R.string.converter_select_currency_cd)
    val menuExpandedState = stringResource(R.string.converter_menu_expanded)
    val menuCollapsedState = stringResource(R.string.converter_menu_collapsed)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // SplitButton expresivo para elegir divisa con símbolo monetario
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("converter_currency_split")
                        ) {
                            CurrencyMorphAvatar(
                                code = uiState.selectedCurrency,
                                selected = true,
                                size = 22.dp
                            )
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(Formatters.currencyShortCode(uiState.selectedCurrency))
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
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${Formatters.currencyBadgeLabel(rate.code)} · ${Formatters.formatCup(rate.cup)} $ CUP"
                                )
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

            val rateCup = uiState.currentRateCup
            Text(
                text = if (rateCup != null && uiState.isRateAvailable) {
                    stringResource(
                        R.string.converter_rate_used,
                        Formatters.currencyShortCode(uiState.selectedCurrency),
                        Formatters.formatCup(rateCup)
                    )
                } else {
                    stringResource(R.string.converter_rate_unavailable)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (uiState.isRateAvailable) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .testTag("converter_rate_label")
            )
        }

        if (!uiState.isRateAvailable) {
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
                    Column {
                        Text(
                            text = stringResource(R.string.converter_unit_input, fromCode),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                        Text(
                            text = fromLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                            Text(
                                text = toLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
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

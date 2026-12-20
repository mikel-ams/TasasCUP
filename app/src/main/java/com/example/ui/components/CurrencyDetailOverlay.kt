package com.example.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.RateEntry
import com.example.domain.model.RateHistoryPoint
import com.example.ui.theme.CondensedHeroBadgeFontFamily
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.heroDetailRateFontFamily
import com.example.util.Formatters
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CurrencyDetailOverlay(
    entry: RateEntry,
    history7d: List<RateHistoryPoint>,
    isPrimary: Boolean,
    backdropHazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onSetPrimary: () -> Unit,
    onOpenConverter: () -> Unit,
    onOpenHistory: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val sharedBoundsTransform = remember(reduceMotion) {
        BoundsTransform { _, _ ->
            if (reduceMotion) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            }
        }
    }

    val backdropTint = lerp(
        MaterialTheme.colorScheme.background,
        MaterialTheme.colorScheme.primaryContainer,
        0.30f
    )
    val detailHazeStyle = HazeStyle(
        backgroundColor = backdropTint,
        blurRadius = with(density) { 32f.toDp() },
        noiseFactor = 0.0f,
        tint = HazeTint(backdropTint.copy(alpha = 0.80f)),
        fallbackTint = HazeTint(backdropTint.copy(alpha = 0.80f))
    )

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer
        )
    )
    val cardContainerColor = if (isPrimary) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val primaryContentColor = if (isPrimary) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryContentColor = if (isPrimary) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val chartAccentColor = MaterialTheme.colorScheme.primary
    val closeCd = stringResource(R.string.home_detail_close)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .hazeEffect(state = backdropHazeState, style = detailHazeStyle)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = closeCd,
                onClick = onClose
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
            .testTag("detail_overlay_backdrop"),
        contentAlignment = Alignment.Center
    ) {
        with(sharedTransitionScope) {
            val detailShape = RoundedCornerShape(32.dp)
            Card(
                shape = detailShape,
                colors = CardDefaults.cardColors(
                    containerColor = cardContainerColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "card_${entry.code}"),
                        animatedVisibilityScope = animatedVisibilityScope,
                        boundsTransform = sharedBoundsTransform,
                        resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
                    )
                    .glassTopHighlight(shape = detailShape)
                    .testTag("detail_card_${entry.code}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isPrimary) Modifier.background(heroGradient)
                            else Modifier.background(cardContainerColor)
                        )
                        .padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                CurrencyMorphAvatar(
                                    code = entry.code,
                                    selected = true,
                                    size = 52.dp,
                                    modifier = Modifier.sharedElement(
                                        sharedContentState = rememberSharedContentState(key = "avatar_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        boundsTransform = sharedBoundsTransform
                                    )
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (isPrimary) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_hero_currency_label),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = CondensedHeroBadgeFontFamily,
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp,
                                                    letterSpacing = 0.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "1 ${Formatters.currencyShortCode(entry.code)} · ${entry.name}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = primaryContentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "title_${entry.code}"),
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            boundsTransform = sharedBoundsTransform
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            AnimatedDeltaBadge(
                                delta = entry.delta24h,
                                referenceCup = entry.cup,
                                modifier = Modifier
                                    .align(
                                        if (isPrimary) BiasAlignment.Vertical(-0.92f)
                                        else Alignment.CenterVertically
                                    )
                                    .sharedElement(
                                        sharedContentState = rememberSharedContentState(key = "delta_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        boundsTransform = sharedBoundsTransform
                                    )
                            )
                        }

                        // Valor principal como elemento compartido único bidireccional sin fundido cruzado
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val textMeasurer = rememberTextMeasurer()
                            val numberText = Formatters.formatCup(entry.cup)
                            val unitText = stringResource(R.string.home_cup_unit)

                            val maxWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(80f) }
                            val unitGapPx = with(density) { 8.dp.toPx() }
                            val safetyPx = with(density) { 6.dp.toPx() }
                            val unitStyle = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight(550)
                            )
                            val refStyle = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = heroDetailRateFontFamily(opticalSizeSp = 60f),
                                fontSize = 60.sp,
                                lineHeight = 62.sp,
                                fontWeight = FontWeight(550),
                                letterSpacing = (-0.4).sp,
                                textGeometricTransform = TextGeometricTransform(scaleX = 1f)
                            )

                            val fittedSp = remember(numberText, unitText, maxWidth, refStyle) {
                                val unitW = textMeasurer.measure(
                                    text = unitText,
                                    style = unitStyle,
                                    maxLines = 1,
                                    softWrap = false
                                ).size.width.toFloat()
                                val availableW = (maxWidthPx - unitW - unitGapPx - safetyPx).coerceAtLeast(40f)
                                val numW = textMeasurer.measure(
                                    text = numberText,
                                    style = refStyle,
                                    maxLines = 1,
                                    softWrap = false
                                ).size.width.toFloat()
                                if (numW > 0f) {
                                    (60f * (availableW / numW) * 0.94f).coerceIn(30f, 70f)
                                } else {
                                    56f
                                }
                            }

                            val detailRateStyle = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = heroDetailRateFontFamily(opticalSizeSp = fittedSp),
                                fontSize = fittedSp.sp,
                                lineHeight = (fittedSp * 1.04f).sp,
                                fontWeight = FontWeight(550),
                                letterSpacing = (-0.4).sp,
                                fontFeatureSettings = "tnum",
                                textGeometricTransform = TextGeometricTransform(scaleX = 1f)
                            )

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = numberText,
                                    style = detailRateStyle,
                                    color = primaryContentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .wrapContentSize()
                                        .sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "rate_number_${entry.code}"),
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            enter = EnterTransition.None,
                                            exit = fadeOut(animationSpec = snap()),
                                            boundsTransform = sharedBoundsTransform,
                                            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                                ContentScale.Fit,
                                                Alignment.CenterStart
                                            )
                                        )
                                )
                                Text(
                                    text = unitText,
                                    style = unitStyle,
                                    color = secondaryContentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(bottom = 7.dp)
                                        .wrapContentSize()
                                        .sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "rate_unit_${entry.code}"),
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            enter = EnterTransition.None,
                                            exit = fadeOut(animationSpec = snap()),
                                            boundsTransform = sharedBoundsTransform,
                                            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                                ContentScale.Fit,
                                                Alignment.CenterStart
                                            )
                                        )
                                )
                            }
                        }

                        DetailSevenDayChart(
                            code = entry.code,
                            points = history7d,
                            accentColor = chartAccentColor,
                            primaryTextColor = primaryContentColor,
                            secondaryTextColor = secondaryContentColor,
                            containerColor = if (isPrimary) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val convInteraction = remember { MutableInteractionSource() }
                            val convShape = rememberMorphingPillShape(interactionSource = convInteraction)
                            GlassMorphButton(
                                onClick = onOpenConverter,
                                interactionSource = convInteraction,
                                shape = convShape,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                minHeight = 48.dp,
                                fadeDistance = 18.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_converter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Calculate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.home_open_converter),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val histInteraction = remember { MutableInteractionSource() }
                            val histShape = rememberMorphingPillShape(interactionSource = histInteraction)
                            GlassMorphButton(
                                onClick = onOpenHistory,
                                interactionSource = histInteraction,
                                shape = histShape,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                minHeight = 48.dp,
                                fadeDistance = 18.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.home_detail_history),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isPrimary) {
                            val primaryInteraction = remember { MutableInteractionSource() }
                            val primaryBtnShape = rememberMorphingPillShape(interactionSource = primaryInteraction)
                            GlassMorphButton(
                                onClick = onSetPrimary,
                                interactionSource = primaryInteraction,
                                shape = primaryBtnShape,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                minHeight = 50.dp,
                                fadeDistance = 18.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("detail_set_primary_button")
                            ) {
                                Icon(Icons.Rounded.Star, contentDescription = null)
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = stringResource(R.string.home_set_primary),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSevenDayChart(
    code: String,
    points: List<RateHistoryPoint>,
    accentColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    val chartCd = stringResource(R.string.home_detail_chart_range_cd, Formatters.currencyShortCode(code))
    val chartShape = RoundedCornerShape(20.dp)
    Surface(
        shape = chartShape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartCd }
            .testTag("detail_7d_chart")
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
                Text(
                    text = stringResource(R.string.home_detail_chart_7d_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = primaryTextColor,
                    maxLines = 1,
                    softWrap = false
                )
                if (points.size >= 2) {
                    val minCup = points.minOf { it.cup }
                    val maxCup = points.maxOf { it.cup }
                    Text(
                        text = "${Formatters.formatCup(minCup)} – ${Formatters.formatCup(maxCup)} CUP",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = secondaryTextColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(R.string.home_detail_chart_7d_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                }
            } else {
                val sortedPoints = remember(points) { points.sortedBy { it.timestampEpochMillis } }
                val minCup = sortedPoints.minOf { it.cup }
                val maxCup = sortedPoints.maxOf { it.cup }
                val span = (maxCup - minCup).takeIf { it > 0.01 } ?: (maxCup * 0.03).coerceAtLeast(1.0)
                val yMin = (minCup - span * 0.14).coerceAtLeast(0.0)
                val yMax = maxCup + span * 0.14
                val ySpan = (yMax - yMin).coerceAtLeast(0.5)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    val padH = 6.dp.toPx()
                    val padV = 8.dp.toPx()
                    val drawW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val drawH = (size.height - padV * 2f).coerceAtLeast(1f)

                    val offsets = sortedPoints.mapIndexed { idx, pt ->
                        val x = padH + (idx.toFloat() / (sortedPoints.size - 1).coerceAtLeast(1)) * drawW
                        val normY = ((pt.cup - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                        val y = padV + (1f - normY) * drawH
                        Offset(x, y)
                    }

                    drawLine(
                        color = secondaryTextColor.copy(alpha = 0.22f),
                        start = Offset(padH, size.height - padV),
                        end = Offset(size.width - padH, size.height - padV),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    val linePath = Path().apply {
                        moveTo(offsets.first().x, offsets.first().y)
                        for (i in 0 until offsets.lastIndex) {
                            val p0 = offsets[i]
                            val p1 = offsets[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(offsets.last().x, size.height - padV)
                        lineTo(offsets.first().x, size.height - padV)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startY = padV,
                            endY = size.height - padV
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val lastPt = offsets.last()
                    drawCircle(
                        color = accentColor.copy(alpha = 0.24f),
                        radius = 7.dp.toPx(),
                        center = lastPt
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 3.6.dp.toPx(),
                        center = lastPt
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Formatters.formatAxisDate(sortedPoints.first().timestampEpochMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor
                    )
                    Text(
                        text = Formatters.formatAxisDate(sortedPoints.last().timestampEpochMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor
                    )
                }
            }
        }
    }
}

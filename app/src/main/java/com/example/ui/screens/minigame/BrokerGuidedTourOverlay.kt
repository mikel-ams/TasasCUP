package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassMorphButton
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.roundToInt

internal enum class GuidedTourTarget {
    ASSET_SELECTOR,
    CHART_CONTROLS,
    ORDER_BOOK,
    CHART_PLOT,
    PORTFOLIO_CARD,
    SPEED_PAUSE,
    HAPTICS_RESET,
    NEWS_STRIP,
    ORDER_QTY,
    ORDER_ACTIONS,
    TAB_MISSIONS,
    TAB_SKILLS,
    HEADER_ACTIONS
}

internal data class GuidedTourStep(
    val target: GuidedTourTarget,
    val requiredTab: BrokerTab,
    val icon: ImageVector,
    val titleRes: Int,
    val bodyRes: Int,
    val cornerRadiusDp: Float = 16f
)

internal val GUIDED_TOUR_STEPS: List<GuidedTourStep> = listOf(
    GuidedTourStep(
        target = GuidedTourTarget.ASSET_SELECTOR,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Storefront,
        titleRes = R.string.game_guide_step_assets_title,
        bodyRes = R.string.game_guide_step_assets_body,
        cornerRadiusDp = 16f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.CHART_CONTROLS,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Tune,
        titleRes = R.string.game_guide_step_chart_controls_title,
        bodyRes = R.string.game_guide_step_chart_controls_body,
        cornerRadiusDp = 14f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.ORDER_BOOK,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.AutoMirrored.Rounded.CompareArrows,
        titleRes = R.string.game_guide_step_order_book_title,
        bodyRes = R.string.game_guide_step_order_book_body,
        cornerRadiusDp = 12f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.CHART_PLOT,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.CandlestickChart,
        titleRes = R.string.game_guide_step_chart_plot_title,
        bodyRes = R.string.game_guide_step_chart_plot_body,
        cornerRadiusDp = 18f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.PORTFOLIO_CARD,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.AccountBalanceWallet,
        titleRes = R.string.game_guide_step_portfolio_title,
        bodyRes = R.string.game_guide_step_portfolio_body,
        cornerRadiusDp = 24f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.SPEED_PAUSE,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Speed,
        titleRes = R.string.game_guide_step_speed_pause_title,
        bodyRes = R.string.game_guide_step_speed_pause_body,
        cornerRadiusDp = 22f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.HAPTICS_RESET,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Vibration,
        titleRes = R.string.game_guide_step_haptics_reset_title,
        bodyRes = R.string.game_guide_step_haptics_reset_body,
        cornerRadiusDp = 22f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.NEWS_STRIP,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Bolt,
        titleRes = R.string.game_guide_step_news_title,
        bodyRes = R.string.game_guide_step_news_body,
        cornerRadiusDp = 16f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.ORDER_QTY,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.ViewList,
        titleRes = R.string.game_guide_step_order_qty_title,
        bodyRes = R.string.game_guide_step_order_qty_body,
        cornerRadiusDp = 14f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.ORDER_ACTIONS,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.TouchApp,
        titleRes = R.string.game_guide_step_order_actions_title,
        bodyRes = R.string.game_guide_step_order_actions_body,
        cornerRadiusDp = 20f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.TAB_MISSIONS,
        requiredTab = BrokerTab.MISSIONS,
        icon = Icons.Rounded.EmojiEvents,
        titleRes = R.string.game_guide_step_missions_title,
        bodyRes = R.string.game_guide_step_missions_body,
        cornerRadiusDp = 18f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.TAB_SKILLS,
        requiredTab = BrokerTab.SKILLS,
        icon = Icons.Rounded.AutoAwesome,
        titleRes = R.string.game_guide_step_skills_title,
        bodyRes = R.string.game_guide_step_skills_body,
        cornerRadiusDp = 18f
    ),
    GuidedTourStep(
        target = GuidedTourTarget.HEADER_ACTIONS,
        requiredTab = BrokerTab.MARKET,
        icon = Icons.Rounded.Explore,
        titleRes = R.string.game_guide_step_header_title,
        bodyRes = R.string.game_guide_step_header_body,
        cornerRadiusDp = 20f
    )
)

internal fun Modifier.tourTarget(
    target: GuidedTourTarget,
    onRegister: ((GuidedTourTarget, Rect) -> Unit)?
): Modifier {
    if (onRegister == null) return this
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            onRegister(target, coords.boundsInRoot())
        }
    }
}

@Composable
internal fun BrokerGuidedTourOverlay(
    visible: Boolean,
    stepIndex: Int,
    targetsInRoot: Map<GuidedTourTarget, Rect>,
    overlayOriginInRoot: Offset,
    onStepChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(200)),
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        val safeIndex = stepIndex.coerceIn(0, GUIDED_TOUR_STEPS.lastIndex)
        val step = GUIDED_TOUR_STEPS[safeIndex]
        val isFirst = safeIndex == 0
        val isLast = safeIndex == GUIDED_TOUR_STEPS.lastIndex

        val primaryColor = MaterialTheme.colorScheme.primary
        val scrimColor = Color(0xFF060A0E).copy(alpha = 0.72f)
        val padPx = with(density) { 6.dp.toPx() }
        val cornerPx = with(density) { step.cornerRadiusDp.dp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }

        val pulseTransition = rememberInfiniteTransition(label = "guideSpotlightPulse")
        val pulseFactor by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "guideSpotlightAlpha"
        )
        val ringAlpha = if (reduceMotion) 0.92f else pulseFactor

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("game_guided_tour_overlay")
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val isLandscape = maxWidth >= 560.dp && maxWidth > maxHeight
            val isCompactHeight = maxHeight < 420.dp

            val localRawRect = targetsInRoot[step.target]
                ?.translate(-overlayOriginInRoot)
                ?.let { raw ->
                    val intersects = raw.right > 4f && raw.bottom > 4f &&
                        raw.left < containerWidthPx - 4f && raw.top < containerHeightPx - 4f
                    if (intersects && raw.width > 2f && raw.height > 2f) {
                        val l = (raw.left - padPx).coerceIn(2f, (containerWidthPx - 6f).coerceAtLeast(2f))
                        val t = (raw.top - padPx).coerceIn(2f, (containerHeightPx - 6f).coerceAtLeast(2f))
                        val r = (raw.right + padPx).coerceIn(l + 4f, (containerWidthPx - 2f).coerceAtLeast(l + 4f))
                        val b = (raw.bottom + padPx).coerceIn(t + 4f, (containerHeightPx - 2f).coerceAtLeast(t + 4f))
                        Rect(left = l, top = t, right = r, bottom = b)
                    } else null
                }

            val fallbackCenterRect = Rect(
                left = containerWidthPx * 0.5f,
                top = containerHeightPx * 0.5f,
                right = containerWidthPx * 0.5f,
                bottom = containerHeightPx * 0.5f
            )
            val animatedSpotRect by animateRectAsState(
                targetValue = localRawRect ?: fallbackCenterRect,
                animationSpec = if (reduceMotion) snap() else tween(260),
                label = "guideSpotRect"
            )
            val hasSpotlight = localRawRect != null && animatedSpotRect.width > 4f && animatedSpotRect.height > 4f

            // Oscurecimiento con recorte nítido y borde pulsante sobre el control explicado
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                drawRect(color = scrimColor)
                if (hasSpotlight) {
                    val topLeft = Offset(animatedSpotRect.left, animatedSpotRect.top)
                    val rectSize = Size(animatedSpotRect.width, animatedSpotRect.height)
                    val radius = CornerRadius(cornerPx, cornerPx)
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = radius,
                        blendMode = BlendMode.Clear
                    )
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.28f * ringAlpha),
                        topLeft = Offset(topLeft.x - 4f, topLeft.y - 4f),
                        size = Size(rectSize.width + 8f, rectSize.height + 8f),
                        cornerRadius = CornerRadius(cornerPx + 4f, cornerPx + 4f),
                        style = Stroke(width = 7f)
                    )
                    drawRoundRect(
                        color = primaryColor.copy(alpha = ringAlpha),
                        topLeft = topLeft,
                        size = rectSize,
                        cornerRadius = radius,
                        style = Stroke(width = 3.5f)
                    )
                }
            }

            // Cálculo de posición inteligente de la tarjeta guía en el área segura (sin doble offset por insets)
            var cardWidthPx by remember { mutableIntStateOf(0) }
            var cardHeightPx by remember { mutableIntStateOf(0) }

            val cardShape = RoundedCornerShape(if (isCompactHeight) 22.dp else 26.dp)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
            ) {
                val safeWidthPx = with(density) { maxWidth.toPx() }
                val safeHeightPx = with(density) { maxHeight.toPx() }
                val isSafeLandscape = maxWidth >= 560.dp && maxWidth > maxHeight
                var safeOriginInRoot by remember { mutableIntStateOf(0) }
                var safeOriginOffset by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }

                val availableCardWidthDp = (maxWidth - 24.dp).coerceAtLeast(180.dp)
                val availableCardHeightDp = (maxHeight - 24.dp).coerceAtLeast(160.dp)
                val maxCardWidthDp = minOf(if (isSafeLandscape) 336.dp else 400.dp, availableCardWidthDp)
                val minCardWidthDp = minOf(220.dp, maxCardWidthDp)
                val maxCardHeightDp = minOf(if (isCompactHeight) 270.dp else 420.dp, availableCardHeightDp)

                val targetInSafe = targetsInRoot[step.target]
                    ?.translate(-safeOriginOffset)
                    ?.let { raw ->
                        val intersects = raw.right > 4f && raw.bottom > 4f &&
                            raw.left < safeWidthPx - 4f && raw.top < safeHeightPx - 4f
                        if (intersects && raw.width > 2f && raw.height > 2f) {
                            val l = (raw.left - padPx).coerceIn(2f, (safeWidthPx - 6f).coerceAtLeast(2f))
                            val t = (raw.top - padPx).coerceIn(2f, (safeHeightPx - 6f).coerceAtLeast(2f))
                            val r = (raw.right + padPx).coerceIn(l + 4f, (safeWidthPx - 2f).coerceAtLeast(l + 4f))
                            val b = (raw.bottom + padPx).coerceIn(t + 4f, (safeHeightPx - 2f).coerceAtLeast(t + 4f))
                            Rect(left = l, top = t, right = r, bottom = b)
                        } else null
                    }

                val useSidePlacement = isSafeLandscape && targetInSafe != null && run {
                    val spaceRight = safeWidthPx - targetInSafe.right - gapPx - marginPx
                    val spaceLeft = targetInSafe.left - gapPx - marginPx
                    val minSidePx = with(density) { 230.dp.toPx() }
                    spaceRight >= minSidePx || spaceLeft >= minSidePx
                }

                val isMeasured = cardWidthPx > 0 && cardHeightPx > 0
                val maxX = (safeWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx)
                val maxY = (safeHeightPx - cardHeightPx - marginPx).coerceAtLeast(marginPx)
                val cardOffset = if (!isMeasured || safeOriginInRoot == 0) {
                    IntOffset(marginPx.roundToInt(), marginPx.roundToInt())
                } else if (targetInSafe == null) {
                    IntOffset(
                        x = ((safeWidthPx - cardWidthPx) / 2f).coerceIn(marginPx, maxX).roundToInt(),
                        y = ((safeHeightPx - cardHeightPx) / 2f).coerceIn(marginPx, maxY).roundToInt()
                    )
                } else if (useSidePlacement) {
                    val spaceRight = safeWidthPx - targetInSafe.right - gapPx - marginPx
                    val placeRight = spaceRight >= cardWidthPx.toFloat() ||
                        spaceRight >= (targetInSafe.left - gapPx - marginPx)
                    val x = if (placeRight) {
                        (targetInSafe.right + gapPx).coerceIn(marginPx, maxX)
                    } else {
                        (targetInSafe.left - gapPx - cardWidthPx).coerceIn(marginPx, maxX)
                    }
                    val desiredY = targetInSafe.center.y - cardHeightPx / 2f
                    val y = desiredY.coerceIn(marginPx, maxY)
                    IntOffset(x.roundToInt(), y.roundToInt())
                } else {
                    val desiredX = targetInSafe.center.x - cardWidthPx / 2f
                    val x = desiredX.coerceIn(marginPx, maxX)
                    val spaceBelow = safeHeightPx - targetInSafe.bottom - gapPx - marginPx
                    val spaceAbove = targetInSafe.top - gapPx - marginPx
                    val placeBelow = spaceBelow >= cardHeightPx || spaceBelow >= spaceAbove
                    val y = if (placeBelow) {
                        (targetInSafe.bottom + gapPx).coerceIn(marginPx, maxY)
                    } else {
                        (targetInSafe.top - gapPx - cardHeightPx).coerceIn(marginPx, maxY)
                    }
                    IntOffset(x.roundToInt(), y.roundToInt())
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            val pos = coords.localToRoot(Offset.Zero)
                            safeOriginOffset = pos
                            safeOriginInRoot = 1
                        }
                ) {
                Card(
                    shape = cardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                    modifier = Modifier
                        .offset { cardOffset }
                        .alpha(if (isMeasured) 1f else 0f)
                        .widthIn(min = minCardWidthDp, max = maxCardWidthDp)
                        .heightIn(max = maxCardHeightDp)
                        .onSizeChanged {
                            cardWidthPx = it.width
                            cardHeightPx = it.height
                        }
                        .glassTopHighlight(shape = cardShape)
                        .testTag("game_guided_tour_card")
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = if (isCompactHeight) 14.dp else 18.dp,
                                vertical = if (isCompactHeight) 10.dp else 14.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 10.dp)
                    ) {
                        // Encabezado con progreso y cerrar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Explore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.game_guide_step_count,
                                            safeIndex + 1,
                                            GUIDED_TOUR_STEPS.size
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            val closeCd = stringResource(R.string.game_guide_skip)
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = closeCd }
                                    .testTag("game_guide_skip")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Contenido animado del paso actual
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                                else fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            },
                            label = "guideStepContent"
                        ) { currentStep ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(if (isCompactHeight) 38.dp else 44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = currentStep.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(if (isCompactHeight) 20.dp else 24.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(currentStep.titleRes),
                                        style = if (isCompactHeight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("game_guide_step_title")
                                    )
                                    Text(
                                        text = stringResource(currentStep.bodyRes),
                                        style = if (isCompactHeight) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Indicador visual compacto de progreso
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GUIDED_TOUR_STEPS.forEachIndexed { idx, _ ->
                                val active = idx == safeIndex
                                Box(
                                    modifier = Modifier
                                        .height(5.dp)
                                        .width(if (active) 14.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                )
                            }
                        }

                        // Botones de navegación
                        val navMinHeight = 48.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isFirst) {
                                Surface(
                                    onClick = { onStepChange(safeIndex - 1) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .heightIn(min = navMinHeight)
                                        .testTag("game_guide_prev")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.game_guide_prev),
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            val nextInteraction = remember { MutableInteractionSource() }
                            GlassMorphButton(
                                onClick = {
                                    if (isLast) onFinish() else onStepChange(safeIndex + 1)
                                },
                                interactionSource = nextInteraction,
                                shape = rememberMorphingPillShape(nextInteraction),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                minHeight = navMinHeight,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(if (isLast) "game_guide_finish" else "game_guide_next")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isLast) R.string.game_guide_finish else R.string.game_guide_next
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!isLast) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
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
}

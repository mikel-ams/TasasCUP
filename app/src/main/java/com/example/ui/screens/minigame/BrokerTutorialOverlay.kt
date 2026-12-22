package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassMorphButton
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors

private data class TutorialStep(
    val icon: ImageVector,
    val titleRes: Int,
    val bodyRes: Int,
    val showCandleLegend: Boolean = false
)

private val TUTORIAL_STEPS = listOf(
    TutorialStep(
        icon = Icons.Rounded.Storefront,
        titleRes = R.string.game_tutorial_1_title,
        bodyRes = R.string.game_tutorial_1_body
    ),
    TutorialStep(
        icon = Icons.Rounded.CandlestickChart,
        titleRes = R.string.game_tutorial_2_title,
        bodyRes = R.string.game_tutorial_2_body,
        showCandleLegend = true
    ),
    TutorialStep(
        icon = Icons.Rounded.EmojiEvents,
        titleRes = R.string.game_tutorial_3_title,
        bodyRes = R.string.game_tutorial_3_body
    ),
    TutorialStep(
        icon = Icons.Rounded.Save,
        titleRes = R.string.game_tutorial_4_title,
        bodyRes = R.string.game_tutorial_4_body
    ),
    TutorialStep(
        icon = Icons.Rounded.ScreenRotation,
        titleRes = R.string.game_tutorial_5_title,
        bodyRes = R.string.game_tutorial_5_body
    )
)

@Composable
internal fun BrokerTutorialOverlay(
    visible: Boolean,
    onStart: () -> Unit,
    onStepChanged: () -> Unit = {},
    onLaunchGuidedTour: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    var stepIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (visible) stepIndex = 0
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(220)) + scaleIn(
            initialScale = 0.94f,
            animationSpec = tween(220)
        ),
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(180)) + scaleOut(
            targetScale = 0.95f,
            animationSpec = tween(180)
        ),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.66f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            val tutorialShape = RoundedCornerShape(28.dp)
            Card(
                shape = tutorialShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .glassTopHighlight(shape = tutorialShape)
                    .testTag("game_tutorial_card")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.game_tutorial_step_count,
                                stepIndex + 1,
                                TUTORIAL_STEPS.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = onStart,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("game_tutorial_skip")
                        ) {
                            Text(stringResource(R.string.game_tutorial_skip))
                        }
                    }

                    AnimatedContent(
                        targetState = stepIndex,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                val dir = if (targetState >= initialState) 1 else -1
                                (slideInHorizontally(tween(220)) { dir * it / 4 } + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(180)) { -dir * it / 4 } + fadeOut(tween(160)))
                            }
                        },
                        label = "brokerTutorialStep"
                    ) { idx ->
                        val step = TUTORIAL_STEPS[idx]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(step.titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(step.bodyRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (step.showCandleLegend) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LegendChip(
                                        color = trendColors.upAccent,
                                        label = stringResource(R.string.game_tutorial_legend_bull),
                                        modifier = Modifier.weight(1f)
                                    )
                                    LegendChip(
                                        color = trendColors.downAccent,
                                        label = stringResource(R.string.game_tutorial_legend_bear),
                                        modifier = Modifier.weight(1f)
                                    )
                                    LegendChip(
                                        color = MaterialTheme.colorScheme.tertiary,
                                        label = stringResource(R.string.game_tutorial_legend_sma),
                                        modifier = Modifier.weight(1f)
                                    )
                                    LegendChip(
                                        color = MaterialTheme.colorScheme.outline,
                                        label = stringResource(R.string.game_tutorial_legend_vol),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TUTORIAL_STEPS.forEachIndexed { idx, _ ->
                            val active = idx == stepIndex
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        if (idx != stepIndex) {
                                            stepIndex = idx
                                            onStepChanged()
                                        }
                                    }
                                    .padding(horizontal = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .width(if (active) 24.dp else 8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stepIndex > 0) {
                            Surface(
                                onClick = {
                                    stepIndex -= 1
                                    onStepChanged()
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("game_tutorial_prev")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.game_tutorial_prev),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        val isLast = stepIndex == TUTORIAL_STEPS.lastIndex
                        val actionInteraction = remember { MutableInteractionSource() }
                        GlassMorphButton(
                            onClick = {
                                if (isLast) {
                                    onStart()
                                } else {
                                    stepIndex += 1
                                    onStepChanged()
                                }
                            },
                            interactionSource = actionInteraction,
                            shape = rememberMorphingPillShape(actionInteraction),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag(if (isLast) "game_tutorial_start" else "game_tutorial_next")
                        ) {
                            Text(
                                text = stringResource(
                                    if (isLast) R.string.game_tutorial_start_button else R.string.game_tutorial_next
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (!isLast) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (onLaunchGuidedTour != null) {
                        Surface(
                            onClick = onLaunchGuidedTour,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("game_tutorial_launch_guide")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.game_guided_tour_launch),
                                    style = MaterialTheme.typography.labelLarge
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
private fun LegendChip(
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

package com.example.ui.screens.minigame

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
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
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun BrokerLevelStrip(
    progress: GameProgress,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val animatedXp by animateFloatAsState(
        targetValue = progress.xpFraction,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = 280f, dampingRatio = 0.85f),
        label = "brokerXpProgress"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(R.string.game_level_label, progress.level),
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.game_xp_progress, progress.xp, progress.xpNeeded),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stars,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.game_sp_badge, progress.skillPoints),
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { animatedXp },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

@Composable
internal fun BrokerTabSelector(
    activeTab: BrokerTab,
    skillPoints: Int,
    missionsAlmostDone: Boolean,
    onSelect: (BrokerTab) -> Unit,
    onRegisterTourTarget: ((GuidedTourTarget, Rect) -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    val density = LocalDensity.current
    val tabOffsets = remember { mutableStateMapOf<BrokerTab, Float>() }
    val tabWidths = remember { mutableStateMapOf<BrokerTab, Float>() }
    val activeIndex = BrokerTab.entries.indexOf(activeTab).coerceAtLeast(0)

    val trackPadding = if (compact) 2.dp else 4.dp
    val tabHeight = if (compact) 26.dp else 48.dp
    val outerShape = if (compact) RoundedCornerShape(50) else RoundedCornerShape(20.dp)
    val pillShape = if (compact) RoundedCornerShape(50) else RoundedCornerShape(16.dp)

    val targetX = tabOffsets[activeTab]
    val targetW = tabWidths[activeTab]
    val hasMeasured = targetX != null && targetW != null && targetW > 0f

    val animX by animateFloatAsState(
        targetValue = targetX ?: 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "brokerTabSlideX"
    )
    val animW by animateFloatAsState(
        targetValue = targetW ?: 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "brokerTabSlideW"
    )

    Surface(
        shape = outerShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier.then(if (compact) Modifier else Modifier.fillMaxWidth())
    ) {
        Box(
            modifier = Modifier
                .then(if (compact) Modifier else Modifier.fillMaxWidth())
                .padding(trackPadding)
        ) {
            if (hasMeasured) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(animX.roundToInt(), 0) }
                        .width(with(density) { animW.toDp() })
                        .height(tabHeight)
                        .clip(pillShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Row(
                modifier = Modifier.then(if (compact) Modifier else Modifier.fillMaxWidth()),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrokerTab.entries.forEachIndexed { idx, tab ->
                    val selected = idx == activeIndex
                    val labelRes = when (tab) {
                        BrokerTab.MARKET -> R.string.game_tab_market
                        BrokerTab.MISSIONS -> R.string.game_tab_missions
                        BrokerTab.SKILLS -> R.string.game_tab_skills
                    }
                    val tourModifier = when (tab) {
                        BrokerTab.MISSIONS -> Modifier.tourTarget(GuidedTourTarget.TAB_MISSIONS, onRegisterTourTarget)
                        BrokerTab.SKILLS -> Modifier.tourTarget(GuidedTourTarget.TAB_SKILLS, onRegisterTourTarget)
                        BrokerTab.MARKET -> Modifier
                    }
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = if (reduceMotion) snap() else tween(180),
                        label = "brokerTabText_${tab.name}"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .then(if (compact) Modifier else Modifier.weight(1f))
                            .height(tabHeight)
                            .onGloballyPositioned { coords ->
                                tabOffsets[tab] = coords.positionInParent().x
                                tabWidths[tab] = coords.size.width.toFloat()
                            }
                            .clip(pillShape)
                            .then(
                                // Fallback instant background until first layout measurement completes
                                if (!hasMeasured && selected) Modifier.background(MaterialTheme.colorScheme.primary)
                                else Modifier
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(tab) }
                            )
                            .semantics {
                                this.selected = selected
                                this.role = Role.Tab
                            }
                            .then(tourModifier)
                            .testTag("game_tab_${tab.name.lowercase()}")
                            .padding(horizontal = if (compact) 9.dp else 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tab == BrokerTab.SKILLS && skillPoints > 0 && !selected) {
                                Box(
                                    modifier = Modifier
                                        .size(if (compact) 6.dp else 8.dp)
                                        .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(50))
                                )
                            }
                            if (tab == BrokerTab.MISSIONS && missionsAlmostDone && !selected) {
                                Box(
                                    modifier = Modifier
                                        .size(if (compact) 6.dp else 8.dp)
                                        .background(trendColors.upAccent, RoundedCornerShape(50))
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
internal fun BrokerMissionsView(
    progress: GameProgress,
    winStreak: Int,
    missionStreak: Int,
    missions: List<BrokerMission>,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    val streakBonus = missionStreakBonusPct(missionStreak)

    val pulseTransition = rememberInfiniteTransition(label = "missionPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "missionPulseScale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.68f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "missionPulseAlpha"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrokerStatChip(
                label = stringResource(R.string.game_stats_trades),
                value = progress.totalTrades.toString(),
                modifier = Modifier.weight(1f)
            )
            BrokerStatChip(
                label = stringResource(R.string.game_stats_wins),
                value = progress.winningTrades.toString(),
                modifier = Modifier.weight(1f)
            )
            BrokerStatChip(
                label = stringResource(R.string.game_stats_streak),
                value = winStreak.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        // Tarjeta de racha de misiones y multiplicador activo
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (missionStreak > 0) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                if (missionStreak > 0) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (missionStreak > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(42.dp)
                        .scale(if (!reduceMotion && missionStreak >= 2) pulseScale else 1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (missionStreak > 0) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.game_mission_streak_title, missionStreak),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (streakBonus > 0) {
                            stringResource(R.string.game_mission_streak_bonus, streakBonus)
                        } else {
                            stringResource(R.string.game_mission_streak_hint)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = stringResource(R.string.game_mission_count_done, progress.completedMissions),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        val mainMissions = missions.filterNot { it.isSide }
        val sideMissions = missions.filter { it.isSide }

        if (mainMissions.isNotEmpty()) {
            SkillSectionHeader(
                title = stringResource(R.string.game_mission_section_main),
                count = mainMissions.size,
                icon = Icons.Rounded.EmojiEvents,
                tint = MaterialTheme.colorScheme.primary
            )
            mainMissions.forEach { mission ->
                BrokerMissionCard(
                    mission = mission,
                    streakBonus = streakBonus,
                    reduceMotion = reduceMotion,
                    pulseScale = pulseScale,
                    pulseAlpha = pulseAlpha,
                    upAccent = trendColors.upAccent
                )
            }
        }

        if (sideMissions.isNotEmpty()) {
            SkillSectionHeader(
                title = stringResource(R.string.game_mission_section_side),
                count = sideMissions.size,
                icon = Icons.Rounded.Flag,
                tint = MaterialTheme.colorScheme.secondary
            )
            sideMissions.forEach { mission ->
                BrokerMissionCard(
                    mission = mission,
                    streakBonus = streakBonus,
                    reduceMotion = reduceMotion,
                    pulseScale = pulseScale,
                    pulseAlpha = pulseAlpha,
                    upAccent = trendColors.upAccent
                )
            }
        }
    }
}

@Composable
private fun BrokerMissionCard(
    mission: BrokerMission,
    streakBonus: Int,
    reduceMotion: Boolean,
    pulseScale: Float,
    pulseAlpha: Float,
    upAccent: Color
) {
    val animProgress by animateFloatAsState(
        targetValue = mission.fraction,
        animationSpec = if (reduceMotion) snap() else spring(stiffness = 220f, dampingRatio = 0.8f),
        label = "missionProgress_${mission.id}"
    )
    val (icon, accentBg, accentFg) = missionVisuals(mission.kind, upAccent)
    val boostedXp = mission.xpReward + (mission.xpReward * streakBonus / 100)
    val boostedCash = mission.cashReward + (mission.cashReward * streakBonus / 100)
    val cardShape = RoundedCornerShape(22.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (mission.isSide) {
                MaterialTheme.colorScheme.surfaceContainerLowest
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = when {
            mission.isAlmostDone -> BorderStroke(1.2.dp, upAccent.copy(alpha = if (reduceMotion) 0.7f else pulseAlpha))
            mission.isSide -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            else -> null
        },
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = cardShape)
            .testTag(if (mission.isSide) "game_side_mission_${mission.id}" else "game_main_mission_${mission.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentBg,
                        modifier = Modifier
                            .size(42.dp)
                            .scale(if (!reduceMotion && mission.isAlmostDone) pulseScale else 1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentFg,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = mission.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (mission.isSide) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.game_mission_side_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        if (mission.subtitle.isNotBlank()) {
                            Text(
                                text = mission.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = upAccent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stringResource(R.string.game_mission_reward, boostedXp, boostedCash),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = upAccent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${mission.progress.coerceAtMost(mission.target)} / ${mission.target}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (mission.isAlmostDone) {
                    Text(
                        text = stringResource(R.string.game_mission_almost),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = upAccent,
                        modifier = Modifier.alpha(if (reduceMotion) 1f else pulseAlpha)
                    )
                } else {
                    Text(
                        text = "${(mission.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animProgress },
                color = if (mission.isAlmostDone) upAccent else if (mission.isSide) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

@Composable
private fun missionVisuals(kind: MissionKind, upColor: Color): Triple<ImageVector, Color, Color> = when (kind) {
    MissionKind.EXECUTE_TRADES -> Triple(
        Icons.Rounded.Bolt,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer
    )
    MissionKind.WINNING_SELL -> Triple(
        Icons.AutoMirrored.Rounded.TrendingUp,
        upColor.copy(alpha = 0.16f),
        upColor
    )
    MissionKind.HOLD_TWO_ASSETS -> Triple(
        Icons.Rounded.PieChart,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    MissionKind.PROFIT_TARGET -> Triple(
        Icons.Rounded.Stars,
        Color(0xFFFFB300).copy(alpha = 0.20f),
        Color(0xFFE08A00)
    )
    MissionKind.WIN_STREAK -> Triple(
        Icons.Rounded.LocalFireDepartment,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer
    )
    MissionKind.SECTOR_DIVERSIFY -> Triple(
        Icons.Rounded.GridView,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    MissionKind.HIGH_VOL_TRADE -> Triple(
        Icons.Rounded.Newspaper,
        MaterialTheme.colorScheme.errorContainer,
        MaterialTheme.colorScheme.onErrorContainer
    )
    MissionKind.PORTFOLIO_GOAL -> Triple(
        Icons.Rounded.EmojiEvents,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer
    )
    MissionKind.TRADE_VOLUME -> Triple(
        Icons.Rounded.CurrencyExchange,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer
    )
    MissionKind.USE_ACTIVE_SKILL -> Triple(
        Icons.Rounded.RocketLaunch,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer
    )
    MissionKind.BUY_SHARES_TOTAL -> Triple(
        Icons.Rounded.ShoppingBag,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    MissionKind.MULTI_ASSET_PROFIT -> Triple(
        Icons.Rounded.Payments,
        upColor.copy(alpha = 0.16f),
        upColor
    )
    MissionKind.SELL_SHARES_TOTAL -> Triple(
        Icons.Rounded.Sell,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    MissionKind.REACH_CASH_RESERVE -> Triple(
        Icons.Rounded.AccountBalance,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer
    )
    MissionKind.HOLD_ALL_ASSETS -> Triple(
        Icons.Rounded.GridView,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer
    )
    MissionKind.BIG_SINGLE_PROFIT -> Triple(
        Icons.Rounded.WorkspacePremium,
        upColor.copy(alpha = 0.16f),
        upColor
    )
    MissionKind.LOW_RISK_DIVERSIFY -> Triple(
        Icons.Rounded.Shield,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer
    )
    MissionKind.QUICK_TICK_SURVIVE -> Triple(
        Icons.Rounded.Schedule,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer
    )
}

@Composable
internal fun MissionCelebrationBurst(
    burstKey: Long,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    if (reduceMotion || burstKey == 0L) return

    val progress = remember { Animatable(1f) }
    LaunchedEffect(burstKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
        )
    }
    if (progress.value >= 1f) return

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val gold = Color(0xFFFFB300)
    val palette = listOf(primary, tertiary, gold, trendColors.upAccent)

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = progress.value
        val originX = size.width * 0.5f
        val originY = size.height * 0.16f
        val maxRadius = size.minDimension * 0.42f
        val alpha = (1f - t).coerceIn(0f, 1f)
        val count = 18
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * (Math.PI * 2.0)
            val dist = maxRadius * t * (0.65f + (i % 3) * 0.2f)
            val px = originX + (cos(angle) * dist).toFloat()
            val py = originY + (sin(angle) * dist).toFloat() + t * t * 90f
            drawCircle(
                color = palette[i % palette.size].copy(alpha = alpha),
                radius = (7f - 3f * t).coerceAtLeast(2f),
                center = Offset(px, py)
            )
        }
    }
}

@Composable
internal fun BrokerSkillsView(
    progress: GameProgress,
    turboEnabled: Boolean,
    activeSkillRemainingTicks: Map<String, Int>,
    activeSkillCooldownTicks: Map<String, Int>,
    onUnlockSkill: (BrokerSkill) -> Unit,
    onActivateSkill: (BrokerSkill) -> Unit,
    modifier: Modifier = Modifier
) {
    val passiveSkills = remember { BrokerSkill.entries.filter { it.type == SkillType.PASSIVE } }
    val activeSkills = remember { BrokerSkill.entries.filter { it.type == SkillType.ACTIVE } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.game_skill_locked_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        // Sección: Habilidades activas
        SkillSectionHeader(
            title = stringResource(R.string.game_skill_section_active),
            count = activeSkills.size,
            icon = Icons.Rounded.RocketLaunch,
            tint = MaterialTheme.colorScheme.tertiary
        )
        activeSkills.forEach { skill ->
            BrokerSkillCard(
                skill = skill,
                unlocked = progress.hasSkill(skill),
                canAfford = !progress.hasSkill(skill) && progress.skillPoints >= skill.costSp,
                turboEnabled = turboEnabled,
                remainingTicks = activeSkillRemainingTicks[skill.id] ?: 0,
                cooldownTicks = activeSkillCooldownTicks[skill.id] ?: 0,
                onUnlock = { onUnlockSkill(skill) },
                onActivate = { onActivateSkill(skill) }
            )
        }

        // Sección: Habilidades pasivas
        SkillSectionHeader(
            title = stringResource(R.string.game_skill_section_passive),
            count = passiveSkills.size,
            icon = Icons.Rounded.Shield,
            tint = MaterialTheme.colorScheme.primary
        )
        passiveSkills.forEach { skill ->
            BrokerSkillCard(
                skill = skill,
                unlocked = progress.hasSkill(skill),
                canAfford = !progress.hasSkill(skill) && progress.skillPoints >= skill.costSp,
                turboEnabled = false,
                remainingTicks = 0,
                cooldownTicks = 0,
                onUnlock = { onUnlockSkill(skill) },
                onActivate = {}
            )
        }
    }
}

@Composable
private fun SkillSectionHeader(
    title: String,
    count: Int,
    icon: ImageVector,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = tint.copy(alpha = 0.14f)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                fontWeight = FontWeight.Bold,
                color = tint,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun BrokerSkillCard(
    skill: BrokerSkill,
    unlocked: Boolean,
    canAfford: Boolean,
    turboEnabled: Boolean,
    remainingTicks: Int,
    cooldownTicks: Int,
    onUnlock: () -> Unit,
    onActivate: () -> Unit
) {
    val trendColors = LocalTrendColors.current
    val isActiveSkill = skill.type == SkillType.ACTIVE
    val isRunning = if (skill.isToggle) unlocked && turboEnabled else remainingTicks > 0
    val isCooling = isActiveSkill && !skill.isToggle && !isRunning && cooldownTicks > 0
    val icon: ImageVector = when (skill) {
        BrokerSkill.NEWS_RADAR -> Icons.Rounded.Radar
        BrokerSkill.STOP_LOSS_SHIELD -> Icons.Rounded.Shield
        BrokerSkill.PROFIT_BOOST -> Icons.Rounded.Bolt
        BrokerSkill.SPREAD_DISCOUNT -> Icons.Rounded.CurrencyExchange
        BrokerSkill.CASH_YIELD -> Icons.Rounded.Savings
        BrokerSkill.MISSION_MASTER -> Icons.Rounded.WorkspacePremium
        BrokerSkill.TURBO_15X -> Icons.Rounded.Speed
        BrokerSkill.MARKET_FREEZE -> Icons.Rounded.AcUnit
        BrokerSkill.GOLDEN_RALLY -> Icons.Rounded.RocketLaunch
        BrokerSkill.FLASH_RADAR -> Icons.Rounded.AutoAwesome
    }
    val cardShape = RoundedCornerShape(22.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = when {
                isRunning && isActiveSkill -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                unlocked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = when {
            isRunning && isActiveSkill -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
            unlocked -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
            else -> null
        },
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = cardShape)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        isRunning && isActiveSkill -> MaterialTheme.colorScheme.tertiary
                        unlocked -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = when {
                                isRunning && isActiveSkill -> MaterialTheme.colorScheme.onTertiary
                                unlocked -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(skill.titleRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isActiveSkill) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (isActiveSkill) R.string.game_skill_active_badge
                                    else R.string.game_skill_passive_badge
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isActiveSkill) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(skill.descRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isActiveSkill) {
                        Text(
                            text = when {
                                skill.isToggle -> stringResource(R.string.game_skill_toggle_label)
                                isRunning -> stringResource(R.string.game_skill_running_ticks, remainingTicks)
                                isCooling -> stringResource(R.string.game_skill_cooldown_ticks, cooldownTicks)
                                unlocked -> stringResource(R.string.game_skill_ready)
                                else -> stringResource(R.string.game_skill_duration_cd, skill.durationTicks, skill.cooldownTicks)
                            },
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = when {
                                isRunning -> MaterialTheme.colorScheme.tertiary
                                isCooling -> MaterialTheme.colorScheme.onSurfaceVariant
                                unlocked -> trendColors.upAccent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (unlocked && !isActiveSkill) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = trendColors.upAccent.copy(alpha = 0.16f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = trendColors.upAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.game_skill_active),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = trendColors.upAccent
                            )
                        }
                    }
                }
            }

            if (unlocked && isActiveSkill && !skill.isToggle && (isRunning || isCooling)) {
                val maxTicks = if (isRunning) skill.durationTicks.coerceAtLeast(1) else skill.cooldownTicks.coerceAtLeast(1)
                val fraction = if (isRunning) {
                    remainingTicks.toFloat() / maxTicks
                } else {
                    1f - (cooldownTicks.toFloat() / maxTicks)
                }
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = if (isRunning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            if (!unlocked) {
                val unlockInteraction = remember { MutableInteractionSource() }
                GlassMorphButton(
                    onClick = onUnlock,
                    enabled = canAfford,
                    interactionSource = unlockInteraction,
                    shape = rememberMorphingPillShape(unlockInteraction),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("game_unlock_${skill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.game_skill_unlock, skill.costSp),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else if (isActiveSkill) {
                val activateInteraction = remember { MutableInteractionSource() }
                val canActivate = if (skill.isToggle) true else (!isRunning && !isCooling)
                val buttonLabelRes = when {
                    skill.isToggle && turboEnabled -> R.string.game_skill_deactivate
                    isRunning -> R.string.game_skill_active
                    isCooling -> R.string.game_skill_cooldown_ticks
                    else -> R.string.game_skill_activate
                }
                GlassMorphButton(
                    onClick = onActivate,
                    enabled = canActivate,
                    interactionSource = activateInteraction,
                    shape = rememberMorphingPillShape(activateInteraction),
                    containerColor = when {
                        skill.isToggle && turboEnabled -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.tertiary
                    },
                    contentColor = when {
                        skill.isToggle && turboEnabled -> MaterialTheme.colorScheme.onSecondary
                        else -> MaterialTheme.colorScheme.onTertiary
                    },
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("game_activate_${skill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isCooling) {
                            stringResource(buttonLabelRes, cooldownTicks)
                        } else {
                            stringResource(buttonLabelRes)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
internal fun BrokerStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

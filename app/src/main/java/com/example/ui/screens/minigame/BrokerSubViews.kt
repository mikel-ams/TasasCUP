package com.example.ui.screens.minigame

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stars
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassMorphButton
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.cos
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
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BrokerTab.entries.forEach { tab ->
                val selected = tab == activeTab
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
                Surface(
                    onClick = { onSelect(tab) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .then(tourModifier)
                        .testTag("game_tab_${tab.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tab == BrokerTab.SKILLS && skillPoints > 0 && !selected) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(8.dp)
                                ) {}
                            }
                            if (tab == BrokerTab.MISSIONS && missionsAlmostDone && !selected) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = trendColors.upAccent,
                                    modifier = Modifier.size(8.dp)
                                ) {}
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

        missions.forEach { mission ->
            val animProgress by animateFloatAsState(
                targetValue = mission.fraction,
                animationSpec = if (reduceMotion) snap() else spring(stiffness = 220f, dampingRatio = 0.8f),
                label = "missionProgress_${mission.id}"
            )
            val (icon, accentBg, accentFg) = missionVisuals(mission.kind, trendColors.upAccent)
            val boostedXp = mission.xpReward + (mission.xpReward * streakBonus / 100)
            val boostedCash = mission.cashReward + (mission.cashReward * streakBonus / 100)
            val cardShape = RoundedCornerShape(22.dp)

            Card(
                shape = cardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = if (mission.isAlmostDone) {
                    BorderStroke(1.2.dp, trendColors.upAccent.copy(alpha = if (reduceMotion) 0.7f else pulseAlpha))
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTopHighlight(shape = cardShape)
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
                                Text(
                                    text = mission.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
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
                            color = trendColors.upAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.game_mission_reward, boostedXp, boostedCash),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = trendColors.upAccent,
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
                                color = trendColors.upAccent,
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
                        color = if (mission.isAlmostDone) trendColors.upAccent else MaterialTheme.colorScheme.primary,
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
    onUnlockSkill: (BrokerSkill) -> Unit,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current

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

        BrokerSkill.entries.forEach { skill ->
            val unlocked = progress.hasSkill(skill)
            val canAfford = !unlocked && progress.skillPoints >= skill.costSp
            val icon: ImageVector = when (skill) {
                BrokerSkill.NEWS_RADAR -> Icons.Rounded.Radar
                BrokerSkill.STOP_LOSS_SHIELD -> Icons.Rounded.Shield
                BrokerSkill.PROFIT_BOOST -> Icons.Rounded.Bolt
                BrokerSkill.TURBO_15X -> Icons.Rounded.Speed
            }
            val cardShape = RoundedCornerShape(22.dp)
            Card(
                shape = cardShape,
                colors = CardDefaults.cardColors(
                    containerColor = if (unlocked) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ),
                border = if (unlocked) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTopHighlight(shape = cardShape)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (unlocked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (unlocked) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = stringResource(skill.titleRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(skill.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (unlocked) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = trendColors.upAccent.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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

                    if (!unlocked) {
                        val unlockInteraction = remember { MutableInteractionSource() }
                        GlassMorphButton(
                            onClick = { onUnlockSkill(skill) },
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
                    }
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

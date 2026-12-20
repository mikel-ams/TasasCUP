package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalReduceMotion

@Composable
fun rememberSkeletonBrush(
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    highlightColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest
): Brush {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        return Brush.linearGradient(listOf(baseColor, baseColor))
    }
    val transition = rememberInfiniteTransition(label = "ratesSkeletonShimmer")
    val shimmerOffset by transition.animateFloat(
        initialValue = -320f,
        targetValue = 980f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeletonOffset"
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shimmerOffset - 240f, 0f),
        end = Offset(shimmerOffset + 240f, 180f)
    )
}

@Composable
fun HomeRatesSkeleton(
    columns: Int,
    modifier: Modifier = Modifier
) {
    val skeletonCd = stringResource(R.string.home_skeleton_cd)
    val neutralBrush = rememberSkeletonBrush()
    val heroBrush = rememberSkeletonBrush(
        baseColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
        highlightColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.24f)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = skeletonCd
            }
            .testTag("home_rates_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Chips de fechas simulados
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SkeletonBlock(
                brush = neutralBrush,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .width(140.dp)
                    .height(28.dp)
            )
            SkeletonBlock(
                brush = neutralBrush,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .width(124.dp)
                    .height(28.dp)
            )
        }

        // Tarjeta principal skeleton (misma geometría que HeroRateCard)
        val heroShape = RoundedCornerShape(32.dp)
        Card(
            shape = heroShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .glassTopHighlight(shape = heroShape)
                .testTag("skeleton_hero_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SkeletonBlock(
                            brush = heroBrush,
                            shape = CircleShape,
                            modifier = Modifier.size(52.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonBlock(
                                brush = heroBrush,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(14.dp)
                            )
                            SkeletonBlock(
                                brush = heroBrush,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .width(156.dp)
                                    .height(18.dp)
                            )
                        }
                    }
                    SkeletonBlock(
                        brush = heroBrush,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .width(74.dp)
                            .height(26.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkeletonBlock(
                        brush = heroBrush,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .width(184.dp)
                            .height(54.dp)
                    )
                    SkeletonBlock(
                        brush = heroBrush,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .width(42.dp)
                            .height(20.dp)
                    )
                }

                SkeletonBlock(
                    brush = heroBrush,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .width(220.dp)
                        .height(34.dp)
                )
            }
        }

        // Encabezado "Otras divisas"
        SkeletonBlock(
            brush = neutralBrush,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .padding(top = 4.dp)
                .width(118.dp)
                .height(18.dp)
        )

        // Filas de tarjetas secundarias respetando el número de columnas
        val safeColumns = columns.coerceAtLeast(1)
        val rowsCount = if (safeColumns == 1) 4 else 2
        repeat(rowsCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(safeColumns) {
                    SecondaryCurrencyCardSkeleton(
                        brush = neutralBrush,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SecondaryCurrencyCardSkeleton(
    brush: Brush,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(24.dp)
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier.glassTopHighlight(shape = cardShape)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBlock(
                    brush = brush,
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBlock(
                        brush = brush,
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier
                            .width(72.dp)
                            .height(16.dp)
                    )
                    SkeletonBlock(
                        brush = brush,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .width(116.dp)
                            .height(12.dp)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBlock(
                        brush = brush,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .width(86.dp)
                            .height(22.dp)
                    )
                    SkeletonBlock(
                        brush = brush,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .width(64.dp)
                            .height(20.dp)
                    )
                }
            }

            SkeletonBlock(
                brush = brush,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
            SkeletonBlock(
                brush = brush,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .width(164.dp)
                    .height(11.dp)
            )
        }
    }
}

@Composable
private fun SkeletonBlock(
    brush: Brush,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

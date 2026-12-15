package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.PolygonShape
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import com.example.util.ApkShareHelper
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

private data class AboutSourceLink(
    val titleRes: Int,
    val urlLabelRes: Int,
    val url: String
)

private data class AboutOtherApp(
    val titleRes: Int,
    val descRes: Int,
    @DrawableRes val iconRes: Int,
    val isCircleIcon: Boolean,
    val url: String,
    val testTag: String
)

private val ABOUT_SOURCES = listOf(
    AboutSourceLink(
        titleRes = R.string.about_source_eltoque_title,
        urlLabelRes = R.string.about_source_eltoque_url,
        url = "https://eltoque.com/tasas-de-cambio-cuba"
    ),
    AboutSourceLink(
        titleRes = R.string.about_source_cubadivisas_title,
        urlLabelRes = R.string.about_source_cubadivisas_url,
        url = "https://cubadivisas.com"
    ),
    AboutSourceLink(
        titleRes = R.string.about_source_bcc_title,
        urlLabelRes = R.string.about_source_bcc_url,
        url = "https://www.bc.gob.cu/tasas-de-cambio"
    ),
    AboutSourceLink(
        titleRes = R.string.about_source_telegram_title,
        urlLabelRes = R.string.about_source_telegram_url,
        url = "https://t.me/eltoque_oficial"
    )
)

private val ABOUT_OTHER_APPS = listOf(
    AboutOtherApp(
        titleRes = R.string.about_app_megascu_title,
        descRes = R.string.about_app_megascu_desc,
        iconRes = R.drawable.ic_app_megascu,
        isCircleIcon = true,
        url = "https://github.com/mikel-ams/MegasCU",
        testTag = "about_app_megascu"
    ),
    AboutOtherApp(
        titleRes = R.string.about_app_nautago_title,
        descRes = R.string.about_app_nautago_desc,
        iconRes = R.drawable.ic_app_nautago,
        isCircleIcon = false,
        url = "https://github.com/mikel-ams/NautaGo",
        testTag = "about_app_nautago"
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutScreen(
    hazeState: HazeState,
    liveCurrenciesCount: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()
    var sourcesExpanded by rememberSaveable { mutableStateOf(false) }
    var otherAppsExpanded by rememberSaveable { mutableStateOf(false) }

    val sourcesArrowRotation by animateFloatAsState(
        targetValue = if (sourcesExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "aboutSourcesArrow"
    )
    val otherAppsArrowRotation by animateFloatAsState(
        targetValue = if (otherAppsExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "aboutOtherAppsArrow"
    )

    val cookieSpin by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "aboutCookieSpin")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aboutCookieAxisRotation"
        )
    }

    val appName = stringResource(R.string.app_name)
    val headerTitle = stringResource(R.string.about_header_version, appName, BuildConfig.VERSION_NAME)
    val noBrowserMsg = stringResource(R.string.about_no_browser)
    val shareMessage = stringResource(R.string.about_share_message, appName, BuildConfig.VERSION_NAME)
    val shareTitle = stringResource(R.string.about_share_button)
    val shareApkError = stringResource(R.string.about_share_apk_error)

    val scallopedShape = remember { PolygonShape(MaterialShapes.Cookie9Sided) }
    val cookieBgColor = Color(0xFFEBF3FD)

    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val summaryStripBg = if (isDarkSurface) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.inverseSurface
    }
    val summaryStripFg = if (isDarkSurface) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.inverseOnSurface
    }
    val summaryChipBg = if (isDarkSurface) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f)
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
                    start = 20.dp,
                    end = 20.dp,
                    top = headerHeightDp + 6.dp,
                    bottom = 14.dp
                )
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Galleta giratoria sobre su eje con el mismo color de fondo #EBF3FD y el ícono al 150%
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .testTag("about_app_badge"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { rotationZ = cookieSpin }
                        .clip(scallopedShape)
                        .background(cookieBgColor)
                        .glassTopHighlight(
                            shape = scallopedShape,
                            fadeDistance = 44.dp,
                            strokeWidthPx = 1.5f,
                            highlightColor = Color.White.copy(alpha = 0.90f)
                        )
                )
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_art),
                    contentDescription = stringResource(R.string.about_icon_cd),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(144.dp)
                )
            }

            // Descripción trasladada debajo de la galleta + atribución centrada
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("about_subtitle_text")
                )
                Text(
                    text = stringResource(R.string.about_tagline_primary),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.about_tagline_secondary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.about_tagline_country),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Grupo conectado de 3 botones de acción (elTOQUE Web | BCC | Telegram)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                ConnectedAboutIconButton(
                    icon = Icons.Rounded.Public,
                    contentDescription = stringResource(R.string.about_action_eltoque_cd),
                    startCorner = 28.dp,
                    endCorner = 10.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openExternalUrl(context, "https://eltoque.com/tasas-de-cambio-cuba", noBrowserMsg)
                    },
                    modifier = Modifier.testTag("about_action_web")
                )
                ConnectedAboutIconButton(
                    icon = Icons.Rounded.AccountBalance,
                    contentDescription = stringResource(R.string.about_action_bcc_cd),
                    startCorner = 10.dp,
                    endCorner = 10.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openExternalUrl(context, "https://www.bc.gob.cu/tasas-de-cambio", noBrowserMsg)
                    },
                    modifier = Modifier.testTag("about_action_bcc")
                )
                ConnectedAboutIconButton(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.about_action_telegram_cd),
                    startCorner = 10.dp,
                    endCorner = 28.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openExternalUrl(context, "https://t.me/eltoque_oficial", noBrowserMsg)
                    },
                    modifier = Modifier.testTag("about_action_telegram")
                )
            }

            // Botón píldora centrado "Compartir app" que comparte el archivo APK
            val shareInteraction = remember { MutableInteractionSource() }
            val shareShape = rememberMorphingPillShape(
                interactionSource = shareInteraction,
                restingCorner = 26.dp,
                pressedCorner = 12.dp
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        ApkShareHelper.shareAppApk(
                            context = context,
                            chooserTitle = shareTitle,
                            fallbackMessage = shareMessage,
                            errorMessage = shareApkError
                        )
                    }
                },
                interactionSource = shareInteraction,
                shape = shareShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .glassTopHighlight(shape = shareShape, fadeDistance = 20.dp)
                    .testTag("about_share_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.about_share_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Desplegable "Otras apps" (MegasCU y NautaGo)
            val otherAppsInteraction = remember { MutableInteractionSource() }
            val otherAppsShape = rememberMorphingPillShape(
                interactionSource = otherAppsInteraction,
                restingCorner = 26.dp,
                pressedCorner = 12.dp
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    otherAppsExpanded = !otherAppsExpanded
                },
                interactionSource = otherAppsInteraction,
                shape = otherAppsShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .glassTopHighlight(shape = otherAppsShape, fadeDistance = 20.dp)
                    .testTag("about_other_apps_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.about_other_apps_toggle),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = otherAppsArrowRotation }
                    )
                }
            }

            AnimatedVisibility(
                visible = otherAppsExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val appsCardShape = RoundedCornerShape(24.dp)
                Card(
                    shape = appsCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassTopHighlight(shape = appsCardShape)
                        .testTag("about_other_apps_panel")
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        ABOUT_OTHER_APPS.forEachIndexed { idx, app ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalUrl(context, app.url, noBrowserMsg)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag(app.testTag),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val iconShape = if (app.isCircleIcon) CircleShape else RoundedCornerShape(12.dp)
                                Image(
                                    painter = painterResource(id = app.iconRes),
                                    contentDescription = stringResource(app.titleRes),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(iconShape)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(app.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(app.descRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = stringResource(app.titleRes),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Desplegable "Fuentes consultadas"
            val sourcesInteraction = remember { MutableInteractionSource() }
            val sourcesBtnShape = rememberMorphingPillShape(
                interactionSource = sourcesInteraction,
                restingCorner = 26.dp,
                pressedCorner = 12.dp
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    sourcesExpanded = !sourcesExpanded
                },
                interactionSource = sourcesInteraction,
                shape = sourcesBtnShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .glassTopHighlight(shape = sourcesBtnShape, fadeDistance = 20.dp)
                    .testTag("about_sources_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.about_sources_toggle),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = sourcesArrowRotation }
                    )
                }
            }

            AnimatedVisibility(
                visible = sourcesExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val dropdownCardShape = RoundedCornerShape(24.dp)
                Card(
                    shape = dropdownCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassTopHighlight(shape = dropdownCardShape)
                        .testTag("about_sources_panel")
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        ABOUT_SOURCES.forEachIndexed { idx, source ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalUrl(context, source.url, noBrowserMsg)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(source.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(source.urlLabelRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = stringResource(source.titleRes),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Franja oscura de resumen con métricas reales
            val stripShape = RoundedCornerShape(50)
            Surface(
                shape = stripShape,
                color = summaryStripBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTopHighlight(shape = stripShape, fadeDistance = 20.dp)
                    .testTag("about_summary_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "$appName v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelLarge,
                            color = summaryStripFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SummaryStatChip(
                            icon = Icons.Rounded.CloudDone,
                            label = stringResource(R.string.about_chip_sources),
                            containerColor = summaryChipBg,
                            contentColor = summaryStripFg
                        )
                        SummaryStatChip(
                            icon = Icons.Rounded.Timeline,
                            label = if (liveCurrenciesCount > 0) {
                                stringResource(R.string.about_chip_currencies, liveCurrenciesCount)
                            } else {
                                stringResource(R.string.about_chip_history)
                            },
                            containerColor = summaryChipBg,
                            contentColor = summaryStripFg
                        )
                    }
                }
            }

            // Bloque inferior de transparencia y caché
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_transparency_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                val creditsShape = RoundedCornerShape(24.dp)
                Card(
                    shape = creditsShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassTopHighlight(shape = creditsShape)
                ) {
                    Text(
                        text = stringResource(R.string.about_transparency_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            }

            Spacer(Modifier.height(104.dp))
        }

        TopFixedBlurredHeader(
            hazeState = topHeaderHazeState,
            title = headerTitle,
            subtitle = "",
            onMeasuredHeight = { headerHeightDp = it },
            maxContentWidth = 560.dp,
            centerTitle = true,
            testTag = "about_fixed_header",
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun ConnectedAboutIconButton(
    icon: ImageVector,
    contentDescription: String,
    startCorner: Dp,
    endCorner: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (reduceMotion) snap() else spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val animatedStart by animateDpAsState(
        targetValue = if (pressed) 6.dp else startCorner,
        animationSpec = cornerSpec,
        label = "connectedStartCorner"
    )
    val animatedEnd by animateDpAsState(
        targetValue = if (pressed) 6.dp else endCorner,
        animationSpec = cornerSpec,
        label = "connectedEndCorner"
    )
    val morphShape: Shape = RoundedCornerShape(
        topStart = animatedStart,
        bottomStart = animatedStart,
        topEnd = animatedEnd,
        bottomEnd = animatedEnd
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = morphShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .width(76.dp)
            .height(54.dp)
            .glassTopHighlight(shape = morphShape, fadeDistance = 20.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SummaryStatChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

private fun openExternalUrl(
    context: Context,
    url: String,
    fallbackMessage: String
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, fallbackMessage, Toast.LENGTH_SHORT).show()
    }
}

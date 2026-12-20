package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.example.domain.model.AppUpdateState
import com.example.ui.components.AppUpdateCard
import com.example.ui.components.PolygonShape
import com.example.ui.components.RotatedPolygonShape
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalUseGranateIcon
import com.example.util.ApkShareHelper
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.io.File

private data class AboutOtherApp(
    val titleRes: Int,
    val descRes: Int,
    @DrawableRes val iconRes: Int,
    val isCircleIcon: Boolean,
    val url: String,
    val testTag: String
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AboutScreen(
    liveCurrenciesCount: Int,
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onInstallUpdate: (File) -> Unit = {},
    onOpenInstallPermissionSettings: () -> Unit = {},
    onRefreshInstallPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()
    var otherAppsExpanded by rememberSaveable { mutableStateOf(false) }

    var isCookieHeld by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var cookieSpin by remember { mutableFloatStateOf(0f) }
    var showStockGame by rememberSaveable { mutableStateOf(false) }

    val currentHeld by androidx.compose.runtime.rememberUpdatedState(isCookieHeld)
    val currentReduceMotion by androidx.compose.runtime.rememberUpdatedState(reduceMotion)

    val vibrator = remember(context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    DisposableEffect(vibrator) {
        onDispose {
            runCatching { vibrator?.cancel() }
        }
    }

    fun triggerProgressivePulse(progress: Float) {
        val eased = (progress * progress).coerceIn(0f, 1f)
        val durationMs = (18L + (eased * 32f).toLong()).coerceIn(16L, 52L)
        val amplitude = (40 + (eased * 215f).toInt()).coerceIn(40, 255)
        val vibrated = runCatching {
            if (vibrator != null && vibrator.hasVibrator()) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createOneShot(durationMs, amplitude)
                } else {
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!vibrated) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun triggerUnlockClimax() {
        val vibrated = runCatching {
            if (vibrator != null && vibrator.hasVibrator()) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 45L, 35L, 95L),
                        intArrayOf(0, 200, 0, 255),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(110L, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!vibrated) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(showStockGame) {
        if (showStockGame) {
            isCookieHeld = false
            holdProgress = 0f
            runCatching { vibrator?.cancel() }
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        var vibrationAccumulator = 0f
        var angularVelocity = 20f // 360° / 18s en reposo
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs == 0L) {
                    lastFrameNs = frameNs
                    return@withFrameNanos
                }
                val dt = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNs = frameNs

                if (currentHeld) {
                    holdProgress = (holdProgress + dt / 7.0f).coerceIn(0f, 1f)
                    if (holdProgress >= 1f) {
                        triggerUnlockClimax()
                        isCookieHeld = false
                        holdProgress = 0f
                        vibrationAccumulator = 0f
                        showStockGame = true
                    } else {
                        // La vibración se intensifica y acelera de forma progresiva según holdProgress
                        val eased = holdProgress * holdProgress
                        val pulseIntervalSec = (0.36f - eased * 0.305f).coerceAtLeast(0.055f)
                        vibrationAccumulator += dt
                        if (vibrationAccumulator >= pulseIntervalSec) {
                            vibrationAccumulator = 0f
                            triggerProgressivePulse(holdProgress)
                        }
                    }
                } else if (holdProgress > 0f) {
                    holdProgress = (holdProgress - dt * 1.4f).coerceAtLeast(0f)
                    if (holdProgress == 0f) {
                        vibrationAccumulator = 0f
                        runCatching { vibrator?.cancel() }
                    }
                }

                if (!currentReduceMotion) {
                    val easedRamp = holdProgress * holdProgress
                    val targetVelocity = 20f + easedRamp * 760f
                    angularVelocity += (targetVelocity - angularVelocity) * (dt * 4.5f).coerceAtMost(1f)
                    cookieSpin = (cookieSpin + angularVelocity * dt) % 360f
                }
            }
        }
    }

    val cookiePressScale by animateFloatAsState(
        targetValue = if (isCookieHeld && !reduceMotion) 1f + holdProgress * 0.06f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cookieHoldScale"
    )

    val appName = stringResource(R.string.app_name)
    val headerTitle = stringResource(R.string.about_header_version, appName, BuildConfig.VERSION_NAME)
    val noBrowserMsg = stringResource(R.string.about_no_browser)
    val shareMessage = stringResource(R.string.about_share_message, appName, BuildConfig.VERSION_NAME)
    val shareTitle = stringResource(R.string.about_share_button)
    val shareApkError = stringResource(R.string.about_share_apk_error)

    val useGranateIcon = LocalUseGranateIcon.current
    val cookieIconRes = if (useGranateIcon) {
        R.drawable.ic_launcher_foreground_art_granate
    } else {
        R.drawable.ic_launcher_foreground_art
    }
    val scallopedShape = remember { PolygonShape(MaterialShapes.Cookie9Sided) }
    val cookieBgColor = if (useGranateIcon) Color(0xFFFDF2F4) else Color(0xFFEBF3FD)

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
            val rotatingCookieShape = if (reduceMotion) {
                scallopedShape
            } else {
                RotatedPolygonShape(MaterialShapes.Cookie9Sided, cookieSpin)
            }

            // Galleta giratoria (sin anillo de progreso); mantener 7 s acelera y abre Bolsa Express
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(202.dp)
                    .graphicsLayer {
                        scaleX = cookiePressScale
                        scaleY = cookiePressScale
                    }
                    .pointerInput(showStockGame) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            isCookieHeld = true
                            waitForUpOrCancellation()
                            isCookieHeld = false
                        }
                    }
                    .clip(rotatingCookieShape)
                    .background(cookieBgColor)
                    .glassTopHighlight(
                        shape = rotatingCookieShape,
                        fadeDistance = 48.dp,
                        strokeWidthPx = 1.5f,
                        highlightColor = Color.White.copy(alpha = 0.90f)
                    )
                    .testTag("about_app_badge")
            ) {
                Image(
                    painter = painterResource(id = cookieIconRes),
                    contentDescription = stringResource(R.string.about_icon_cd),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize(0.88f)
                        .graphicsLayer {
                            scaleX = 1.20f
                            scaleY = 1.20f
                        }
                )
            }

            // Atribución centrada (sin subtítulo descriptivo bajo la galleta)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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

            // Grupo conectado de botones de acción (elTOQUE Web | BCC)
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                    endCorner = 28.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openExternalUrl(context, "https://www.bc.gob.cu/tasas-de-cambio", noBrowserMsg)
                    },
                    modifier = Modifier.testTag("about_action_bcc")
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

            // Botón "Otras apps" con transición shared content hacia su tarjeta desplegable
            SharedTransitionLayout(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = otherAppsExpanded,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                        }
                    },
                    contentAlignment = Alignment.TopCenter,
                    label = "otherAppsSharedMorph",
                    modifier = Modifier.fillMaxWidth()
                ) { expanded ->
                    if (!expanded) {
                        val otherAppsInteraction = remember { MutableInteractionSource() }
                        val otherAppsShape = rememberMorphingPillShape(
                            interactionSource = otherAppsInteraction,
                            restingCorner = 26.dp,
                            pressedCorner = 12.dp
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    otherAppsExpanded = true
                                },
                                interactionSource = otherAppsInteraction,
                                shape = otherAppsShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "other_apps_container"),
                                        animatedVisibilityScope = this@AnimatedContent,
                                        boundsTransform = { _, _ ->
                                            if (reduceMotion) snap() else spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        },
                                        resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds()
                                    )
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
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "other_apps_title"),
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        val appsCardShape = RoundedCornerShape(24.dp)
                        Card(
                            shape = appsCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .sharedBounds(
                                    sharedContentState = rememberSharedContentState(key = "other_apps_container"),
                                    animatedVisibilityScope = this@AnimatedContent,
                                    boundsTransform = { _, _ ->
                                        if (reduceMotion) snap() else spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    },
                                    resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds()
                                )
                                .glassTopHighlight(shape = appsCardShape)
                                .testTag("about_other_apps_panel")
                        ) {
                            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Apps,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.about_other_apps_toggle),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.sharedBounds(
                                                sharedContentState = rememberSharedContentState(key = "other_apps_title"),
                                                animatedVisibilityScope = this@AnimatedContent
                                            )
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            otherAppsExpanded = false
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("about_other_apps_close")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.about_other_apps_close_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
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

            // Bloque de comprobación manual de actualizaciones desde GitHub Releases
            AppUpdateCard(
                updateState = updateState,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onCancelDownload = onCancelUpdateDownload,
                onInstallApk = onInstallUpdate,
                onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                onRefreshInstallPermission = onRefreshInstallPermission
            )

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

        if (showStockGame) {
            Dialog(
                onDismissRequest = { showStockGame = false },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                CookieZoomRevealContainer(
                    cookieColor = cookieBgColor,
                    iconRes = cookieIconRes,
                    reduceMotion = reduceMotion,
                    onCloseRequested = { showStockGame = false }
                ) { requestClose ->
                    StockMiniGameOverlay(onDismiss = requestClose)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CookieZoomRevealContainer(
    cookieColor: Color,
    @DrawableRes iconRes: Int,
    reduceMotion: Boolean,
    onCloseRequested: () -> Unit,
    content: @Composable (requestClose: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val revealProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val exitAlpha = remember { Animatable(1f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            revealProgress.snapTo(1f)
        } else {
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
            )
        }
    }

    val requestClose: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                if (!reduceMotion) {
                    exitAlpha.animateTo(0f, tween(durationMillis = 200))
                }
                onCloseRequested()
            }
        }
    }

    val p = revealProgress.value
    // Fase 1 (0 -> 0.55): la galleta escala hasta cubrir toda la pantalla
    val zoomFraction = (p / 0.55f).coerceIn(0f, 1f)
    val cookieScale = 1f + zoomFraction * 13f
    val cookieRotation = zoomFraction * 220f
    // Fase 2 (0.40 -> 1.0): fade con blur revelando el juego mientras se desvanece la galleta
    val contentFraction = ((p - 0.40f) / 0.60f).coerceIn(0f, 1f)
    val blurDp = ((1f - contentFraction) * 24f).dp
    val cookieAlpha = (1f - contentFraction).coerceIn(0f, 1f)
    val scallopedShape = remember { PolygonShape(MaterialShapes.Cookie9Sided) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
    ) {
        // Contenido del minijuego con fade y blur dinámico
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentFraction
                    renderEffect = if (!reduceMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.2.dp) {
                        val px = blurDp.toPx()
                        BlurEffect(px, px, TileMode.Decal)
                    } else {
                        null
                    }
                }
        ) {
            content(requestClose)
        }

        // Capa zoom reveal de la galleta a pantalla completa
        if (cookieAlpha > 0.01f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = cookieAlpha }
                    .background(cookieColor.copy(alpha = (zoomFraction * 0.92f).coerceIn(0f, 1f)))
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(202.dp)
                        .graphicsLayer {
                            scaleX = cookieScale
                            scaleY = cookieScale
                            rotationZ = cookieRotation
                        }
                        .clip(scallopedShape)
                        .background(cookieColor)
                ) {
                    Image(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize(0.88f)
                            .graphicsLayer {
                                scaleX = 1.20f
                                scaleY = 1.20f
                                alpha = (1f - zoomFraction * 0.85f).coerceIn(0f, 1f)
                            }
                    )
                }
            }
        }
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

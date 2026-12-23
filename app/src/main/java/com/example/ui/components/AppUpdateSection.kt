package com.example.ui.components

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.domain.model.AppUpdateState
import com.example.ui.theme.TabularNumericStyle
import java.io.File

@Composable
fun AppUpdateCard(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onRefreshInstallPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(26.dp)
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = cardShape)
            .testTag("updates_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.settings_section_updates),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AppUpdateContent(
                updateState = updateState,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onCancelDownload = onCancelDownload,
                onInstallApk = onInstallApk,
                onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                onRefreshInstallPermission = onRefreshInstallPermission
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppUpdateContent(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onRefreshInstallPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val noBrowserMsg = stringResource(R.string.about_no_browser)

    DisposableEffect(lifecycleOwner, onRefreshInstallPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.updates_current_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium.merge(TabularNumericStyle),
            color = MaterialTheme.colorScheme.onSurface
        )

        when (updateState) {
            is AppUpdateState.Idle -> {
                CheckUpdatesButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCheckForUpdates()
                    }
                )
            }

            is AppUpdateState.Checking -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearWavyProgressIndicator(
                        wavelength = WavyProgressIndicatorDefaults.LinearIndeterminateWavelength * 2f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .testTag("updates_checking_progress")
                    )
                    Text(
                        text = stringResource(R.string.updates_checking),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is AppUpdateState.UpToDate -> {
                val upToDateShape = RoundedCornerShape(16.dp)
                Surface(
                    shape = upToDateShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(upToDateShape)
                        .testTag("updates_up_to_date_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.updates_up_to_date, updateState.currentVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                CheckUpdatesButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCheckForUpdates()
                    }
                )
            }

            is AppUpdateState.UpdateAvailable -> {
                val release = updateState.release
                val bannerShape = RoundedCornerShape(18.dp)
                Surface(
                    shape = bannerShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bannerShape)
                        .glassTopHighlight(shape = bannerShape, fadeDistance = 16.dp)
                        .testTag("updates_available_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.updates_available_title, release.tagName),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val asset = release.apkAsset
                        if (asset != null) {
                            val sizeLabel = remember(asset.sizeBytes, context) {
                                if (asset.sizeBytes > 0L) {
                                    Formatter.formatShortFileSize(context, asset.sizeBytes)
                                } else {
                                    "APK"
                                }
                            }
                            Text(
                                text = stringResource(R.string.updates_available_size, asset.name, sizeLabel),
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.updates_no_apk_asset),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }

                        if (release.body.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.updates_release_notes_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            MarkdownText(
                                markdown = release.body,
                                textColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                                baseStyle = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (release.apkAsset != null) {
                        val dlInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val dlShape = rememberMorphingPillShape(interactionSource = dlInteraction)
                        GlassMorphButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDownloadUpdate()
                            },
                            interactionSource = dlInteraction,
                            shape = dlShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            minHeight = 48.dp,
                            fadeDistance = 16.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("updates_download_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            val dlLabel = if (updateState.partialBytes > 0L) {
                                val partialText = remember(updateState.partialBytes, context) {
                                    Formatter.formatShortFileSize(context, updateState.partialBytes)
                                }
                                stringResource(R.string.updates_resume_button, partialText)
                            } else {
                                stringResource(R.string.updates_download_button)
                            }
                            Text(
                                text = dlLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OpenReleaseBrowserButton(
                        url = release.htmlUrl,
                        context = context,
                        noBrowserMsg = noBrowserMsg,
                        modifier = if (release.apkAsset == null) Modifier.fillMaxWidth() else Modifier
                    )
                }
            }

            is AppUpdateState.Downloading -> {
                val total = updateState.totalBytes
                val downloaded = updateState.downloadedBytes
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (updateState.restartedFromZero) {
                        UpdateNoticeBanner(
                            text = stringResource(R.string.updates_restart_notice),
                            isError = false,
                            testTag = "updates_restart_notice_banner"
                        )
                    }
                    if (total != null && total > 0L) {
                        val progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val percent = (progress * 100f).toInt().coerceIn(0, 100)
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .testTag("updates_download_progress")
                        )
                        Text(
                            text = stringResource(R.string.updates_downloading, percent),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val sizeLabel = remember(downloaded, context) {
                            Formatter.formatShortFileSize(context, downloaded)
                        }
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .testTag("updates_download_progress")
                        )
                        Text(
                            text = stringResource(R.string.updates_downloading_indeterminate, sizeLabel),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCancelDownload()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("updates_cancel_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.updates_cancel_download))
                    }
                }
            }

            is AppUpdateState.ReadyToInstall -> {
                val readyShape = RoundedCornerShape(16.dp)
                Surface(
                    shape = readyShape,
                    color = if (updateState.canInstallPackages) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(readyShape)
                        .testTag("updates_ready_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (updateState.canInstallPackages) {
                                    Icons.Rounded.InstallMobile
                                } else {
                                    Icons.Rounded.Security
                                },
                                contentDescription = null,
                                tint = if (updateState.canInstallPackages) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.updates_ready_title, updateState.release.tagName),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (updateState.canInstallPackages) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                }
                            )
                        }
                        if (!updateState.canInstallPackages) {
                            Text(
                                text = stringResource(R.string.updates_permission_needed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updateState.canInstallPackages) {
                        val installInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val installShape = rememberMorphingPillShape(interactionSource = installInteraction)
                        GlassMorphButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onInstallApk(updateState.apkFile)
                            },
                            interactionSource = installInteraction,
                            shape = installShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            minHeight = 48.dp,
                            fadeDistance = 16.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("updates_install_button")
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(
                                text = stringResource(R.string.updates_install_button),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    } else {
                        val permInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val permShape = rememberMorphingPillShape(interactionSource = permInteraction)
                        GlassMorphButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenInstallPermissionSettings()
                            },
                            interactionSource = permInteraction,
                            shape = permShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            minHeight = 48.dp,
                            fadeDistance = 16.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("updates_grant_permission_button")
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(
                                text = stringResource(R.string.updates_grant_permission_button),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }

                    OpenReleaseBrowserButton(
                        url = updateState.release.htmlUrl,
                        context = context,
                        noBrowserMsg = noBrowserMsg
                    )
                }
            }

            is AppUpdateState.Error -> {
                val errShape = RoundedCornerShape(16.dp)
                Surface(
                    shape = errShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(errShape)
                        .testTag("updates_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updateState.isDownloadError && updateState.release?.apkAsset != null) {
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDownloadUpdate()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("updates_retry_download_button")
                        ) {
                            val retryLabel = if (updateState.partialBytes > 0L) {
                                val partialText = remember(updateState.partialBytes, context) {
                                    Formatter.formatShortFileSize(context, updateState.partialBytes)
                                }
                                stringResource(R.string.updates_resume_button, partialText)
                            } else {
                                stringResource(R.string.updates_download_button)
                            }
                            Text(retryLabel, maxLines = 1)
                        }
                    } else {
                        CheckUpdatesButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCheckForUpdates()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OpenReleaseBrowserButton(
                        url = updateState.release?.htmlUrl ?: GitHubReleaseDataSource.RELEASES_PAGE_URL,
                        context = context,
                        noBrowserMsg = noBrowserMsg
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckUpdatesButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val shape = rememberMorphingPillShape(interactionSource = interactionSource)
    GlassMorphButton(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        minHeight = 48.dp,
        fadeDistance = 16.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("updates_check_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(R.string.updates_check_button),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OpenReleaseBrowserButton(
    url: String,
    context: Context,
    noBrowserMsg: String,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = {
            com.example.util.ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg)
        },
        modifier = modifier
            .height(48.dp)
            .testTag("updates_open_release_button")
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(R.string.updates_open_release_button),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

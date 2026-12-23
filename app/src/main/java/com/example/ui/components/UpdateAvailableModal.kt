package com.example.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import com.example.ui.theme.TabularNumericStyle
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateAvailableModal(
    updateState: AppUpdateState,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onDismissLater: () -> Unit
) {
    val release: GitHubReleaseInfo = when (updateState) {
        is AppUpdateState.UpdateAvailable -> updateState.release
        is AppUpdateState.Downloading -> updateState.release
        is AppUpdateState.ReadyToInstall -> updateState.release
        is AppUpdateState.Error -> updateState.release ?: return
        else -> return
    }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = {
            if (updateState !is AppUpdateState.Downloading) {
                onDismissLater()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.updates_available_title, release.tagName),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                release.versionCode?.let { buildCode ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = stringResource(R.string.updates_modal_build, buildCode),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val asset = release.apkAsset
                if (asset != null && asset.sizeBytes > 0L) {
                    val sizeLabel = remember(asset.sizeBytes, context) {
                        Formatter.formatShortFileSize(context, asset.sizeBytes)
                    }
                    Text(
                        text = stringResource(R.string.updates_available_size, asset.name, sizeLabel),
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when (updateState) {
                    is AppUpdateState.Downloading -> {
                        if (updateState.restartedFromZero) {
                            UpdateNoticeBanner(
                                text = stringResource(R.string.updates_restart_notice),
                                isError = false,
                                testTag = "update_modal_restart_notice"
                            )
                        }
                        val total = updateState.totalBytes
                        val downloaded = updateState.downloadedBytes
                        if (total != null && total > 0L) {
                            val progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val percent = (progress * 100f).toInt().coerceIn(0, 100)
                            val dlLabel = remember(downloaded, context) {
                                Formatter.formatShortFileSize(context, downloaded)
                            }
                            val totalLabel = remember(total, context) {
                                Formatter.formatShortFileSize(context, total)
                            }
                            LinearWavyProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag("update_modal_progress")
                            )
                            Text(
                                text = stringResource(R.string.updates_downloading_bytes, dlLabel, totalLabel, percent),
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val dlLabel = remember(downloaded, context) {
                                Formatter.formatShortFileSize(context, downloaded)
                            }
                            LinearWavyProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag("update_modal_progress")
                            )
                            Text(
                                text = stringResource(R.string.updates_downloading_indeterminate, dlLabel),
                                style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        UpdateNoticeBanner(
                            text = stringResource(
                                if (updateState.canInstallPackages) R.string.updates_modal_cached_ready
                                else R.string.updates_permission_needed
                            ),
                            isError = false,
                            testTag = "update_modal_ready_notice"
                        )
                    }

                    is AppUpdateState.Error -> {
                        UpdateNoticeBanner(
                            text = updateState.message,
                            isError = true,
                            testTag = "update_modal_error_notice"
                        )
                    }

                    else -> Unit
                }

                if (release.body.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.updates_release_notes_title),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            MarkdownText(
                                markdown = release.body,
                                baseStyle = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateState.Downloading -> {
                    Button(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("update_modal_cancel_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.updates_cancel_download))
                    }
                }

                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = {
                            if (updateState.canInstallPackages) onInstallApk(updateState.apkFile)
                            else onOpenInstallPermissionSettings()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("update_modal_install_button")
                    ) {
                        Icon(
                            if (updateState.canInstallPackages) Icons.Rounded.InstallMobile else Icons.Rounded.Security,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(
                            stringResource(
                                if (updateState.canInstallPackages) R.string.updates_install_button
                                else R.string.updates_grant_permission_button
                            )
                        )
                    }
                }

                is AppUpdateState.UpdateAvailable -> {
                    if (release.apkAsset != null) {
                        val partial = updateState.partialBytes
                        val label = if (partial > 0L) {
                            val partialLabel = remember(partial, context) {
                                Formatter.formatShortFileSize(context, partial)
                            }
                            stringResource(R.string.updates_resume_button, partialLabel)
                        } else {
                            stringResource(R.string.updates_download_button)
                        }
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("update_modal_download_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(label)
                        }
                    } else {
                        TextButton(
                            onClick = onDismissLater,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(stringResource(android.R.string.ok))
                        }
                    }
                }

                is AppUpdateState.Error -> {
                    if (updateState.isDownloadError && release.apkAsset != null) {
                        val partial = updateState.partialBytes
                        val label = if (partial > 0L) {
                            val partialLabel = remember(partial, context) {
                                Formatter.formatShortFileSize(context, partial)
                            }
                            stringResource(R.string.updates_resume_button, partialLabel)
                        } else {
                            stringResource(R.string.updates_download_button)
                        }
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("update_modal_retry_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(label)
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (updateState !is AppUpdateState.Downloading) {
                TextButton(
                    onClick = onDismissLater,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("update_modal_later_button")
                ) {
                    Text(stringResource(R.string.updates_later_button))
                }
            }
        },
        modifier = Modifier.testTag("update_available_modal")
    )
}

@Composable
internal fun UpdateNoticeBanner(
    text: String,
    isError: Boolean,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.Info,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = content
            )
        }
    }
}

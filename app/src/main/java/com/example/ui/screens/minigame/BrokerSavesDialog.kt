package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.glassTopHighlight
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import java.util.Locale

private enum class ConfirmKind { OVERWRITE, DELETE }

private data class PendingSlotConfirm(val slotId: Int, val kind: ConfirmKind)

@Composable
internal fun BrokerSavesDialog(
    visible: Boolean,
    summaries: List<SaveSlotSummary>,
    landscapeEnabled: Boolean,
    hapticsEnabled: Boolean,
    onToggleLandscape: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onLoadSlot: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    var pendingConfirm by remember(visible) { mutableStateOf<PendingSlotConfirm?>(null) }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(200)) + scaleIn(
            initialScale = 0.95f,
            animationSpec = tween(200)
        ),
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(160)) + scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(160)
        ),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            val shape = RoundedCornerShape(28.dp)
            Card(
                shape = shape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .glassTopHighlight(shape = shape)
                    .testTag("game_saves_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.game_saves_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("game_saves_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.game_close_cd)
                            )
                        }
                    }

                    // Preferencias rápidas: Apaisado Edge-to-Edge y Háptica
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SettingToggleRow(
                                icon = Icons.Rounded.ScreenRotation,
                                title = stringResource(R.string.game_landscape_label),
                                subtitle = stringResource(R.string.game_landscape_desc),
                                checked = landscapeEnabled,
                                onCheckedChange = onToggleLandscape,
                                testTag = "game_setting_landscape"
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Vibration,
                                title = stringResource(R.string.game_haptics_setting_title),
                                subtitle = stringResource(R.string.game_haptics_setting_desc),
                                checked = hapticsEnabled,
                                onCheckedChange = onToggleHaptics,
                                testTag = "game_setting_haptics"
                            )
                        }
                    }

                    // Ranuras (Autoguardado + 3 ranuras manuales)
                    summaries.forEach { summary ->
                        val isAuto = summary.slotId == SAVE_SLOT_AUTO
                        val confirmingThis = pendingConfirm?.takeIf { it.slotId == summary.slotId }
                        SaveSlotCard(
                            summary = summary,
                            isAuto = isAuto,
                            confirmKind = confirmingThis?.kind,
                            onSave = {
                                if (!isAuto && summary.isOccupied && !summary.isCorrupted) {
                                    pendingConfirm = PendingSlotConfirm(summary.slotId, ConfirmKind.OVERWRITE)
                                } else {
                                    onSaveSlot(summary.slotId)
                                }
                            },
                            onLoad = { onLoadSlot(summary.slotId) },
                            onRequestDelete = {
                                pendingConfirm = PendingSlotConfirm(summary.slotId, ConfirmKind.DELETE)
                            },
                            onConfirm = {
                                when (confirmingThis?.kind) {
                                    ConfirmKind.OVERWRITE -> onSaveSlot(summary.slotId)
                                    ConfirmKind.DELETE -> onDeleteSlot(summary.slotId)
                                    null -> Unit
                                }
                                pendingConfirm = null
                            },
                            onCancelConfirm = { pendingConfirm = null }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SaveSlotCard(
    summary: SaveSlotSummary,
    isAuto: Boolean,
    confirmKind: ConfirmKind?,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onRequestDelete: () -> Unit,
    onConfirm: () -> Unit,
    onCancelConfirm: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isAuto) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_save_slot_${summary.slotId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            summary.isCorrupted -> Icons.Rounded.WarningAmber
                            isAuto -> Icons.Rounded.AutoMode
                            else -> Icons.Rounded.FolderOpen
                        },
                        contentDescription = null,
                        tint = when {
                            summary.isCorrupted -> MaterialTheme.colorScheme.error
                            isAuto -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isAuto) {
                            stringResource(R.string.game_saves_autosave_title)
                        } else {
                            stringResource(R.string.game_saves_slot_title, summary.slotId)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (summary.isOccupied && !summary.isCorrupted) {
                    Text(
                        text = summary.formattedTimestamp,
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = when {
                    !summary.isOccupied -> stringResource(R.string.game_saves_empty)
                    summary.isCorrupted -> stringResource(R.string.game_saves_corrupted)
                    else -> stringResource(
                        R.string.game_saves_summary,
                        summary.level,
                        String.format(Locale.US, "%.2f", summary.portfolioValue),
                        summary.selectedTicker,
                        summary.heldAssetsCount
                    )
                },
                style = MaterialTheme.typography.bodySmall.merge(TabularNumericStyle),
                color = if (summary.isCorrupted) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )

            if (confirmKind != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (confirmKind == ConfirmKind.OVERWRITE) {
                                R.string.game_saves_confirm_overwrite
                            } else {
                                R.string.game_saves_confirm_delete
                            },
                            summary.slotId
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onCancelConfirm,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.game_saves_confirm_cancel))
                    }
                    Button(
                        onClick = onConfirm,
                        colors = if (confirmKind == ConfirmKind.DELETE) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.game_saves_confirm_yes))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isAuto) {
                        FilledTonalButton(
                            onClick = onSave,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("game_save_btn_${summary.slotId}")
                        ) {
                            Text(
                                text = stringResource(
                                    if (summary.isOccupied && !summary.isCorrupted) {
                                        R.string.game_saves_overwrite
                                    } else {
                                        R.string.game_saves_save
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = onLoad,
                        enabled = summary.isOccupied && !summary.isCorrupted,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("game_load_btn_${summary.slotId}")
                    ) {
                        Text(
                            text = stringResource(R.string.game_saves_load),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isAuto && summary.isOccupied) {
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("game_delete_slot_${summary.slotId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.game_saves_delete_cd, summary.slotId),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

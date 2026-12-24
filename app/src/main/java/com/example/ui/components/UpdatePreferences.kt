package com.example.ui.components

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.UpdateChannel
import com.example.worker.AppUpdateWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun areUpdateNotificationsEnabled(context: Context): Boolean {
    val hasRuntimePermission = if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    if (!hasRuntimePermission) return false
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    val nm = context.getSystemService(NotificationManager::class.java)
    val channel = nm?.getNotificationChannel(AppUpdateWorker.CHANNEL)
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
fun UpdatePreferences(
    channel: UpdateChannel,
    automatic: Boolean,
    busy: Boolean,
    lastCheck: Long,
    onChannel: (UpdateChannel) -> Unit,
    onAutomatic: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showHistory by remember { mutableStateOf(false) }
    var notificationsEnabled by remember { mutableStateOf(areUpdateNotificationsEnabled(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = areUpdateNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsEnabled = areUpdateNotificationsEnabled(context)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.updates_auto), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = automatic,
                onCheckedChange = onAutomatic,
                modifier = Modifier.testTag("updates_auto_switch")
            )
        }
        if (automatic && !notificationsEnabled) {
            OutlinedButton(
                onClick = {
                    val hasRuntimePermission = if (Build.VERSION.SDK_INT >= 33) {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                    } else {
                        true
                    }
                    if (Build.VERSION.SDK_INT >= 33 && !hasRuntimePermission) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppNotificationSettings(context)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("updates_notification_permission_button")
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.updates_notification_permission))
            }
        }
        if (lastCheck > 0L) {
            val instant = java.time.Instant.ofEpochMilli(lastCheck)
            val time = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(com.example.util.HavanaTime.displayZoneFor(instant)).format(instant)
            Text(stringResource(R.string.updates_last_check, time), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(
            onClick = { showHistory = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("updates_history_button")
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.updates_history))
        }
    }
    if (showHistory) UpdateHistoryDialog(onDismiss = { showHistory = false })
}

@Composable
fun UpdateHistoryDialog(
    onDismiss: () -> Unit,
    latestOnly: Boolean = false,
    versionName: String? = null
) {
    val ctx = LocalContext.current
    var showFull by remember { mutableStateOf(!latestOnly) }
    var markdown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showFull, versionName) {
        markdown = withContext(Dispatchers.IO) {
            try {
                val raw = ctx.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
                if (showFull) raw else extractChangelogSection(raw, versionName = versionName, latestOnly = true)
            } catch (_: java.io.IOException) { "" }
        }
    }
    val sheetTitle = stringResource(
        if (!showFull && !versionName.isNullOrBlank()) R.string.updates_updated_banner_title
        else if (!showFull) R.string.updates_whats_new
        else R.string.updates_history,
        versionName.orEmpty()
    )
    ChangelogBottomSheet(
        title = sheetTitle,
        markdown = markdown,
        showFullHistory = showFull,
        onShowFullHistory = { showFull = true },
        onDismiss = onDismiss
    )
}

@Composable
fun UpdateWhatsNew(
    forceShowFromNotification: Boolean = false,
    onConsumeNotificationFlag: () -> Unit = {}
): Boolean {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(com.example.worker.AppUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE) }
    var show by remember { mutableStateOf(false) }
    var displayVersion by remember { mutableStateOf(BuildConfig.VERSION_NAME) }

    LaunchedEffect(forceShowFromNotification) {
        val code = BuildConfig.VERSION_CODE
        val previous = prefs.getInt(com.example.worker.AppUpdatedReceiver.KEY_SEEN_BUILD, 0)
        val pendingBuild = prefs.getInt(com.example.worker.AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_BUILD, 0)
        val pendingVersion = prefs.getString(com.example.worker.AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_VERSION, null)

        when {
            forceShowFromNotification -> {
                displayVersion = pendingVersion?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
                show = true
                onConsumeNotificationFlag()
            }
            pendingBuild >= code && pendingBuild > previous -> {
                displayVersion = pendingVersion?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
                show = true
            }
            previous == 0 -> {
                prefs.edit().putInt(com.example.worker.AppUpdatedReceiver.KEY_SEEN_BUILD, code).apply()
            }
            code > previous -> {
                displayVersion = BuildConfig.VERSION_NAME
                show = true
            }
        }
    }

    if (show) {
        UpdateHistoryDialog(
            onDismiss = {
                prefs.edit()
                    .putInt(com.example.worker.AppUpdatedReceiver.KEY_SEEN_BUILD, BuildConfig.VERSION_CODE)
                    .remove(com.example.worker.AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_BUILD)
                    .remove(com.example.worker.AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_VERSION)
                    .apply()
                show = false
            },
            latestOnly = true,
            versionName = displayVersion
        )
    }
    return show
}

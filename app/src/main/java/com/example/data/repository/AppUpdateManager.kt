package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.util.ApkShareHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager(
    private val context: Context,
    private val releaseDataSource: GitHubReleaseDataSource,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val installPermissionChecker: () -> Boolean = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        releaseDataSource: GitHubReleaseDataSource
    ) : this(
        context = context,
        releaseDataSource = releaseDataSource,
        currentVersionProvider = { BuildConfig.VERSION_NAME },
        installPermissionChecker = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }
    )

    private val operationMutex = Mutex()
    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val _autoInstallRequests = MutableSharedFlow<File>(extraBufferCapacity = 1)
    val autoInstallRequests: SharedFlow<File> = _autoInstallRequests.asSharedFlow()

    suspend fun checkForUpdates() {
        if (operationMutex.isLocked) return
        operationMutex.withLock {
            _state.value = AppUpdateState.Checking
            try {
                val release = releaseDataSource.fetchLatestRelease()
                val currentVersionStr = currentVersionProvider()
                val currentSemVer = SemVer.parse(currentVersionStr)
                val isNewer = currentSemVer == null || release.version > currentSemVer
                if (!isNewer) {
                    _state.value = AppUpdateState.UpToDate(currentVersionStr)
                    return@withLock
                }

                val existingApk = findCachedApkIfComplete(release)
                if (existingApk != null) {
                    _state.value = AppUpdateState.ReadyToInstall(
                        release = release,
                        apkFile = existingApk,
                        canInstallPackages = canInstallPackages()
                    )
                } else {
                    _state.value = AppUpdateState.UpdateAvailable(release)
                }
            } catch (ce: CancellationException) {
                if (_state.value is AppUpdateState.Checking) {
                    _state.value = AppUpdateState.Idle
                }
                throw ce
            } catch (_: Throwable) {
                _state.value = AppUpdateState.Error(
                    message = context.getString(R.string.updates_error_check),
                    release = null,
                    isDownloadError = false
                )
            }
        }
    }

    suspend fun downloadUpdate() {
        val release = when (val current = _state.value) {
            is AppUpdateState.UpdateAvailable -> current.release
            is AppUpdateState.Error -> current.release
            is AppUpdateState.ReadyToInstall -> current.release
            else -> null
        } ?: return
        val asset = release.apkAsset ?: return
        if (operationMutex.isLocked) return

        operationMutex.withLock {
            val targetFile = targetApkFile(release, asset.name)
            _state.value = AppUpdateState.Downloading(
                release = release,
                downloadedBytes = 0L,
                totalBytes = asset.sizeBytes.takeIf { it > 0L }
            )
            try {
                releaseDataSource.downloadApk(
                    asset = asset,
                    targetFile = targetFile
                ) { downloaded, total ->
                    _state.value = AppUpdateState.Downloading(
                        release = release,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
                val canInstall = canInstallPackages()
                _state.value = AppUpdateState.ReadyToInstall(
                    release = release,
                    apkFile = targetFile,
                    canInstallPackages = canInstall
                )
                if (canInstall) {
                    _autoInstallRequests.tryEmit(targetFile)
                }
            } catch (ce: CancellationException) {
                if (_state.value is AppUpdateState.Downloading) {
                    _state.value = AppUpdateState.UpdateAvailable(release)
                }
                throw ce
            } catch (_: Throwable) {
                _state.value = AppUpdateState.Error(
                    message = context.getString(R.string.updates_error_download),
                    release = release,
                    isDownloadError = true
                )
            }
        }
    }

    fun refreshInstallPermission() {
        val current = _state.value
        if (current is AppUpdateState.ReadyToInstall) {
            val granted = canInstallPackages()
            if (current.canInstallPackages != granted) {
                _state.value = current.copy(canInstallPackages = granted)
            }
        }
    }

    fun canInstallPackages(): Boolean = installPermissionChecker()

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = ApkShareHelper.uriForApkFile(context, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallPermissionIntent(): Intent {
        val packageUri = Uri.parse("package:${context.packageName}")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun targetApkFile(release: GitHubReleaseInfo, rawAssetName: String): File {
        val updatesDir = File(context.cacheDir, APK_UPDATES_DIR).apply { mkdirs() }
        val safeName = rawAssetName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeTag = release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(updatesDir, "${safeTag}_$safeName")
    }

    private fun findCachedApkIfComplete(release: GitHubReleaseInfo): File? {
        val asset = release.apkAsset ?: return null
        val file = targetApkFile(release, asset.name)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        if (asset.sizeBytes > 0L && file.length() != asset.sizeBytes) return null
        return file
    }

    companion object {
        private const val APK_UPDATES_DIR = "apk_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}

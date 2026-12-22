package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.source.AppUpdateException
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.domain.model.UpdateChannel
import com.example.util.ApkShareHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager(
    private val context: Context,
    private val releaseDataSource: GitHubReleaseDataSource,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val currentVersionCodeProvider: () -> Long = { BuildConfig.VERSION_CODE.toLong() },
    private val expectedPackageName: String = context.packageName,
    private val expectedChannel: UpdateChannel = UpdateChannel.STABLE,
    private val apkVerifier: ApkVerifier = AndroidApkVerifier(context),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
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
        currentVersionCodeProvider = { BuildConfig.VERSION_CODE.toLong() },
        expectedPackageName = context.packageName,
        expectedChannel = UpdateChannel.STABLE,
        apkVerifier = AndroidApkVerifier(context),
        ioDispatcher = Dispatchers.IO,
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
                val release = releaseDataSource.fetchLatestRelease(expectedChannel = expectedChannel)
                val manifest = release.manifest
                if (manifest == null || manifest.applicationId != expectedPackageName) {
                    _state.value = AppUpdateState.Error(
                        message = errorMessageFor(AppUpdateErrorKind.COMPATIBILITY),
                        release = null,
                        isDownloadError = false,
                        errorKind = AppUpdateErrorKind.COMPATIBILITY
                    )
                    return@withLock
                }

                val currentVersionStr = currentVersionProvider()
                val installedCode = currentVersionCodeProvider()
                val isNewer = isReleaseNewer(release, currentVersionStr, installedCode)
                if (!isNewer) {
                    cleanupObsoleteFiles(keepFile = null)
                    _state.value = AppUpdateState.UpToDate(currentVersionStr)
                    return@withLock
                }

                val existingApk = findVerifiedCachedApk(release, installedCode)
                if (existingApk != null) {
                    cleanupObsoleteFiles(keepFile = existingApk)
                    _state.value = AppUpdateState.ReadyToInstall(
                        release = release,
                        apkFile = existingApk,
                        canInstallPackages = canInstallPackages()
                    )
                } else {
                    cleanupObsoleteFiles(keepFile = null)
                    _state.value = AppUpdateState.UpdateAvailable(release)
                }
            } catch (ce: CancellationException) {
                if (_state.value is AppUpdateState.Checking) {
                    _state.value = AppUpdateState.Idle
                }
                throw ce
            } catch (aue: AppUpdateException) {
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(aue.kind),
                    release = null,
                    isDownloadError = false,
                    errorKind = aue.kind
                )
            } catch (_: Throwable) {
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(AppUpdateErrorKind.NETWORK),
                    release = null,
                    isDownloadError = false,
                    errorKind = AppUpdateErrorKind.NETWORK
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

                val installedCode = currentVersionCodeProvider()
                val verification = withContext(ioDispatcher) {
                    apkVerifier.verify(
                        apkFile = targetFile,
                        expectedPackageName = expectedPackageName,
                        expectedSizeBytes = asset.sizeBytes,
                        expectedSha256 = asset.sha256,
                        installedVersionCode = installedCode,
                        requireStrictlyNewerVersionCode = true,
                        expectedSigningCertSha256FromManifest = release.manifest?.signingCertificateSha256,
                        expectedVersionCodeFromManifest = release.manifest?.versionCode,
                        expectedVersionNameFromManifest = release.manifest?.versionName
                    )
                }
                if (verification is ApkVerificationResult.Invalid) {
                    withContext(ioDispatcher) { targetFile.delete() }
                    _state.value = AppUpdateState.Error(
                        message = errorMessageFor(verification.kind),
                        release = release,
                        isDownloadError = true,
                        errorKind = verification.kind
                    )
                    return@withLock
                }

                cleanupObsoleteFiles(keepFile = targetFile)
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
            } catch (aue: AppUpdateException) {
                withContext(ioDispatcher) { targetFile.delete() }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(aue.kind),
                    release = release,
                    isDownloadError = true,
                    errorKind = aue.kind
                )
            } catch (_: Throwable) {
                withContext(ioDispatcher) { targetFile.delete() }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(AppUpdateErrorKind.NETWORK),
                    release = release,
                    isDownloadError = true,
                    errorKind = AppUpdateErrorKind.NETWORK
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

    private fun isReleaseNewer(
        release: GitHubReleaseInfo,
        currentVersionStr: String,
        installedVersionCode: Long
    ): Boolean {
        val remoteVersionCode = release.versionCode
        if (remoteVersionCode != null && remoteVersionCode > 0L) {
            return remoteVersionCode > installedVersionCode
        }
        val currentSemVer = SemVer.parse(currentVersionStr)
        return currentSemVer == null || release.version > currentSemVer
    }

    private fun targetApkFile(release: GitHubReleaseInfo, rawAssetName: String): File {
        val updatesDir = File(context.cacheDir, APK_UPDATES_DIR).apply { mkdirs() }
        val safeName = rawAssetName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeTag = release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(updatesDir, "${safeTag}_$safeName")
    }

    private suspend fun findVerifiedCachedApk(
        release: GitHubReleaseInfo,
        installedVersionCode: Long
    ): File? = withContext(ioDispatcher) {
        val asset = release.apkAsset ?: return@withContext null
        val file = targetApkFile(release, asset.name)
        if (!file.exists() || !file.isFile) return@withContext null
        val result = apkVerifier.verify(
            apkFile = file,
            expectedPackageName = expectedPackageName,
            expectedSizeBytes = asset.sizeBytes,
            expectedSha256 = asset.sha256,
            installedVersionCode = installedVersionCode,
            requireStrictlyNewerVersionCode = true,
            expectedSigningCertSha256FromManifest = release.manifest?.signingCertificateSha256,
            expectedVersionCodeFromManifest = release.manifest?.versionCode,
            expectedVersionNameFromManifest = release.manifest?.versionName
        )
        if (result is ApkVerificationResult.Valid) {
            file
        } else {
            file.delete()
            null
        }
    }

    private suspend fun cleanupObsoleteFiles(keepFile: File?) = withContext(ioDispatcher) {
        val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
        if (!updatesDir.exists() || !updatesDir.isDirectory) return@withContext
        val keepPath = keepFile?.canonicalPath
        updatesDir.listFiles().orEmpty().forEach { entry ->
            if (entry.isFile && (entry.name.endsWith(".part") || entry.canonicalPath != keepPath)) {
                runCatching { entry.delete() }
            }
        }
    }

    private fun errorMessageFor(kind: AppUpdateErrorKind): String = when (kind) {
        AppUpdateErrorKind.NO_RELEASES -> context.getString(R.string.updates_error_no_releases)
        AppUpdateErrorKind.INTEGRITY,
        AppUpdateErrorKind.INVALID_APK -> context.getString(R.string.updates_error_integrity)
        AppUpdateErrorKind.SIGNATURE -> context.getString(R.string.updates_error_signature)
        AppUpdateErrorKind.COMPATIBILITY -> context.getString(R.string.updates_error_compatibility)
        AppUpdateErrorKind.STORAGE -> context.getString(R.string.updates_error_storage)
        AppUpdateErrorKind.PERMISSION -> context.getString(R.string.updates_permission_needed)
        AppUpdateErrorKind.NETWORK -> context.getString(R.string.updates_error_download)
    }

    companion object {
        private const val APK_UPDATES_DIR = "apk_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}

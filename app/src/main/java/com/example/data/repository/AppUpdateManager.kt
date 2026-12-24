package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.source.AppUpdateException
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.domain.model.ReleaseVersion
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
    },
    private val onClearObsoleteNotification: () -> Unit = {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_AVAILABLE)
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
    private val preferences = context.getSharedPreferences("app_update_preferences", Context.MODE_PRIVATE)
    private val _channel = MutableStateFlow(UpdateChannel.STABLE)
    val channel = _channel.asStateFlow()
    private val _automatic = MutableStateFlow(preferences.getBoolean("automatic", true))
    val automatic = _automatic.asStateFlow()
    private val _lastCheck = MutableStateFlow(preferences.getLong("last_check", 0L))
    val lastCheck = _lastCheck.asStateFlow()
    fun setAutomatic(enabled: Boolean) {
        preferences.edit().putBoolean("automatic", enabled).apply()
        _automatic.value = enabled
    }
    suspend fun changeChannel(value: UpdateChannel) {
        if (value != UpdateChannel.STABLE || !operationMutex.tryLock()) return
        try {
            preferences.edit().putString("channel", UpdateChannel.STABLE.wireValue).remove("last_check").apply()
            _lastCheck.value = 0L
            _channel.value = UpdateChannel.STABLE
            _state.value = AppUpdateState.Idle
            clearCachedReleaseMeta()
            cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
        } finally { operationMutex.unlock() }
        checkForUpdates()
    }
    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val _autoInstallRequests = MutableSharedFlow<File>(extraBufferCapacity = 1)
    val autoInstallRequests: SharedFlow<File> = _autoInstallRequests.asSharedFlow()

    suspend fun restoreCachedUpdateIfValid() {
        if (operationMutex.isLocked) return
        operationMutex.withLock {
            val installedCode = currentVersionCodeProvider()
            val cached = loadVerifiedCachedUpdate(installedCode)
            if (cached != null) {
                if (_state.value is AppUpdateState.Idle || _state.value is AppUpdateState.Error) {
                    _state.value = AppUpdateState.ReadyToInstall(
                        release = cached.first,
                        apkFile = cached.second,
                        canInstallPackages = canInstallPackages()
                    )
                }
            }
        }
    }

    suspend fun cleanupAfterInstall(installedVersionCode: Long) = withContext(ioDispatcher) {
        val cachedCode = preferences.getLong(KEY_CACHED_VERSION_CODE, 0L)
        if (cachedCode in 1..installedVersionCode) {
            clearCachedReleaseMeta()
            cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
        }
    }

    suspend fun checkForUpdates() {
        if (operationMutex.isLocked) return
        operationMutex.withLock {
            val previousState = _state.value
            _state.value = AppUpdateState.Checking
            try {
                val release = releaseDataSource.fetchLatestRelease(expectedChannel = channel.value)
                val manifest = release.manifest
                if (manifest != null && manifest.applicationId != expectedPackageName) {
                    clearCachedReleaseMeta()
                    cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
                    onClearObsoleteNotification()
                    _state.value = AppUpdateState.Error(
                        message = errorMessageFor(AppUpdateErrorKind.COMPATIBILITY),
                        release = null,
                        isDownloadError = false,
                        errorKind = AppUpdateErrorKind.COMPATIBILITY
                    )
                    return@withLock
                }

                val checkedAt = System.currentTimeMillis()
                preferences.edit().putLong("last_check", checkedAt).apply()
                _lastCheck.value = checkedAt
                val currentVersionStr = currentVersionProvider()
                val installedCode = currentVersionCodeProvider()
                val isNewer = isReleaseNewer(release, currentVersionStr, installedCode)
                if (!isNewer) {
                    clearCachedReleaseMeta()
                    cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
                    onClearObsoleteNotification()
                    _state.value = AppUpdateState.UpToDate(currentVersionStr)
                    return@withLock
                }

                val existingApk = findVerifiedCachedApk(release, installedCode)
                if (existingApk != null) {
                    val verifiedRelease = saveCachedReleaseMeta(release, existingApk)
                    cleanupObsoleteFiles(keepFile = existingApk, keepPartBase = null)
                    _state.value = AppUpdateState.ReadyToInstall(
                        release = verifiedRelease,
                        apkFile = existingApk,
                        canInstallPackages = canInstallPackages()
                    )
                } else {
                    val asset = release.apkAsset
                    val target = asset?.let { targetApkFile(release, it.name) }
                    val partial = if (asset != null && target != null) {
                        withContext(ioDispatcher) { releaseDataSource.partialDownloadBytes(asset, target) }
                    } else 0L
                    clearCachedReleaseMeta()
                    cleanupObsoleteFiles(keepFile = null, keepPartBase = target.takeIf { partial > 0L })
                    _state.value = AppUpdateState.UpdateAvailable(release = release, partialBytes = partial)
                }
            } catch (ce: CancellationException) {
                if (_state.value is AppUpdateState.Checking) {
                    _state.value = previousState
                }
                throw ce
            } catch (aue: AppUpdateException) {
                if (aue.kind == AppUpdateErrorKind.NETWORK) {
                    val cached = loadVerifiedCachedUpdate(currentVersionCodeProvider())
                    if (cached != null) {
                        _state.value = AppUpdateState.ReadyToInstall(
                            release = cached.first,
                            apkFile = cached.second,
                            canInstallPackages = canInstallPackages()
                        )
                        return@withLock
                    }
                } else {
                    clearCachedReleaseMeta()
                    cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
                    onClearObsoleteNotification()
                }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(aue.kind),
                    release = null,
                    isDownloadError = false,
                    errorKind = aue.kind
                )
            } catch (_: java.io.IOException) {
                val cached = loadVerifiedCachedUpdate(currentVersionCodeProvider())
                if (cached != null) {
                    _state.value = AppUpdateState.ReadyToInstall(
                        release = cached.first,
                        apkFile = cached.second,
                        canInstallPackages = canInstallPackages()
                    )
                    return@withLock
                }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(AppUpdateErrorKind.NETWORK),
                    release = null,
                    isDownloadError = false,
                    errorKind = AppUpdateErrorKind.NETWORK
                )
            } catch (_: Exception) {
                clearCachedReleaseMeta()
                cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
                onClearObsoleteNotification()
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(AppUpdateErrorKind.INTEGRITY),
                    errorKind = AppUpdateErrorKind.INTEGRITY
                )
            }
        }
    }

    suspend fun downloadUpdate() {
        if (!operationMutex.tryLock()) return
        try {
            val release = when (val current = _state.value) {
            is AppUpdateState.UpdateAvailable -> current.release
            is AppUpdateState.Error -> current.release
            is AppUpdateState.ReadyToInstall -> current.release
            else -> null
        } ?: return
        val asset = release.apkAsset ?: return
        run {
            val targetFile = targetApkFile(release, asset.name)
            val initialPartial = withContext(ioDispatcher) { releaseDataSource.partialDownloadBytes(asset, targetFile) }
            var restartedFromZero = false
            _state.value = AppUpdateState.Downloading(
                release = release,
                downloadedBytes = initialPartial,
                totalBytes = asset.sizeBytes.takeIf { it > 0L },
                restartedFromZero = false
            )
            try {
                releaseDataSource.downloadApk(
                    asset = asset,
                    targetFile = targetFile,
                    onRestartedFromZero = {
                        restartedFromZero = true
                        _state.value = AppUpdateState.Downloading(
                            release = release,
                            downloadedBytes = 0L,
                            totalBytes = asset.sizeBytes.takeIf { it > 0L },
                            restartedFromZero = true
                        )
                    }
                ) { downloaded, total ->
                    _state.value = AppUpdateState.Downloading(
                        release = release,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        restartedFromZero = restartedFromZero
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
                        expectedVersionCodeFromManifest = release.versionCode,
                        expectedVersionNameFromManifest = release.manifest?.versionName ?: release.tagName.removePrefix("v")
                    )
                }
                if (verification is ApkVerificationResult.Invalid) {
                    withContext(ioDispatcher) {
                        targetFile.delete()
                        releaseDataSource.clearPartialDownload(targetFile)
                    }
                    clearCachedReleaseMeta()
                    _state.value = AppUpdateState.Error(
                        message = errorMessageFor(verification.kind),
                        release = release,
                        isDownloadError = true,
                        errorKind = verification.kind,
                        partialBytes = 0L
                    )
                    return@run
                }

                val verifiedRelease = saveCachedReleaseMeta(release, targetFile)
                cleanupObsoleteFiles(keepFile = targetFile, keepPartBase = null)
                val canInstall = canInstallPackages()
                _state.value = AppUpdateState.ReadyToInstall(
                    release = verifiedRelease,
                    apkFile = targetFile,
                    canInstallPackages = canInstall
                )
                if (canInstall) {
                    _autoInstallRequests.tryEmit(targetFile)
                }
            } catch (ce: CancellationException) {
                if (_state.value is AppUpdateState.Downloading) {
                    val remaining = runCatching { releaseDataSource.partialDownloadBytes(asset, targetFile) }.getOrDefault(0L)
                    _state.value = AppUpdateState.UpdateAvailable(release = release, partialBytes = remaining)
                }
                throw ce
            } catch (aue: AppUpdateException) {
                val isNetwork = aue.kind == AppUpdateErrorKind.NETWORK
                val remaining = if (isNetwork) {
                    withContext(ioDispatcher) { releaseDataSource.partialDownloadBytes(asset, targetFile) }
                } else {
                    withContext(ioDispatcher) {
                        targetFile.delete()
                        releaseDataSource.clearPartialDownload(targetFile)
                    }
                    0L
                }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(aue.kind),
                    release = release,
                    isDownloadError = true,
                    errorKind = aue.kind,
                    partialBytes = remaining
                )
            } catch (_: Exception) {
                val remaining = withContext(ioDispatcher) {
                    releaseDataSource.partialDownloadBytes(asset, targetFile)
                }
                _state.value = AppUpdateState.Error(
                    message = errorMessageFor(AppUpdateErrorKind.NETWORK),
                    release = release,
                    isDownloadError = true,
                    errorKind = AppUpdateErrorKind.NETWORK,
                    partialBytes = remaining
                )
            }
        }
        } finally { operationMutex.unlock() }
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

    suspend fun buildInstallIntent(apkFile: File): Intent = operationMutex.withLock {
        withContext(ioDispatcher) {
        val ready = _state.value as? AppUpdateState.ReadyToInstall
            ?: error("No verified update ready")
        require(ready.apkFile == apkFile && canInstallPackages())
        val release = ready.release
        require(channel.value == UpdateChannel.BETA || !release.isPrerelease)
        require(isReleaseNewer(release, currentVersionProvider(), currentVersionCodeProvider()))
        val asset = requireNotNull(release.apkAsset)
        require(apkVerifier.verify(apkFile, expectedPackageName, asset.sizeBytes, asset.sha256,
            currentVersionCodeProvider(), true, release.manifest?.signingCertificateSha256
                ?: preferences.getString(KEY_CACHED_CERT_SHA256, null),
            release.versionCode, release.manifest?.versionName ?: release.tagName.removePrefix("v")) is ApkVerificationResult.Valid)
        val uri = ApkShareHelper.uriForApkFile(context, apkFile)
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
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
            val remote = ReleaseVersion.parse(release.tagName.removePrefix("v"))
            val local = ReleaseVersion.parse(currentVersionStr)
            return remoteVersionCode > installedVersionCode && (remote == null || local == null || remote >= local)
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
            expectedSha256 = asset.sha256 ?: cachedDigestFor(release, file),
            installedVersionCode = installedVersionCode,
            requireStrictlyNewerVersionCode = true,
            expectedSigningCertSha256FromManifest = release.manifest?.signingCertificateSha256,
            expectedVersionCodeFromManifest = release.versionCode,
            expectedVersionNameFromManifest = release.manifest?.versionName ?: release.tagName.removePrefix("v")
        )
        if (result is ApkVerificationResult.Valid) {
            file
        } else {
            file.delete()
            null
        }
    }

    private fun cachedDigestFor(release: GitHubReleaseInfo, apkFile: File): String? =
        if (preferences.getString(KEY_CACHED_TAG, null) == release.tagName &&
            preferences.getLong(KEY_CACHED_VERSION_CODE, 0L) == release.versionCode &&
            preferences.getString(KEY_CACHED_ASSET_URL, null) == release.apkAsset?.downloadUrl &&
            preferences.getString(KEY_CACHED_APK_PATH, null) == apkFile.absolutePath
        ) preferences.getString(KEY_CACHED_ASSET_SHA256, null) else null

    // A locally computed digest detects subsequent cache corruption; it is not a remote trust anchor.
    private suspend fun saveCachedReleaseMeta(release: GitHubReleaseInfo, apkFile: File): GitHubReleaseInfo =
        withContext(ioDispatcher) {
        val asset = release.apkAsset ?: return@withContext release
        val versionCode = release.versionCode ?: return@withContext release
        val digest = asset.sha256 ?: UpdateDigestUtils.sha256Hex(apkFile)
        preferences.edit()
            .putString(KEY_CACHED_TAG, release.tagName)
            .putString(KEY_CACHED_NAME, release.name)
            .putString(KEY_CACHED_BODY, release.body)
            .putString(KEY_CACHED_HTML_URL, release.htmlUrl)
            .putString(KEY_CACHED_PUBLISHED_AT, release.publishedAt)
            .putString(KEY_CACHED_ASSET_NAME, asset.name)
            .putString(KEY_CACHED_ASSET_URL, asset.downloadUrl)
            .putLong(KEY_CACHED_ASSET_SIZE, asset.sizeBytes)
            .putString(KEY_CACHED_ASSET_SHA256, digest)
            .putString(KEY_CACHED_CERT_SHA256, release.manifest?.signingCertificateSha256)
            .putLong(KEY_CACHED_VERSION_CODE, versionCode)
            .putString(KEY_CACHED_CHANNEL, release.channel.wireValue)
            .putBoolean(KEY_CACHED_PRERELEASE, release.isPrerelease)
            .putString(KEY_CACHED_APK_PATH, apkFile.absolutePath)
            .apply()
        release.copy(apkAsset = asset.copy(sha256 = digest))
    }

    private fun clearCachedReleaseMeta() {
        preferences.edit()
            .remove(KEY_CACHED_TAG)
            .remove(KEY_CACHED_NAME)
            .remove(KEY_CACHED_BODY)
            .remove(KEY_CACHED_HTML_URL)
            .remove(KEY_CACHED_PUBLISHED_AT)
            .remove(KEY_CACHED_ASSET_NAME)
            .remove(KEY_CACHED_ASSET_URL)
            .remove(KEY_CACHED_ASSET_SIZE)
            .remove(KEY_CACHED_ASSET_SHA256)
            .remove(KEY_CACHED_CERT_SHA256)
            .remove(KEY_CACHED_VERSION_CODE)
            .remove(KEY_CACHED_CHANNEL)
            .remove(KEY_CACHED_PRERELEASE)
            .remove(KEY_CACHED_APK_PATH)
            .apply()
    }

    private suspend fun loadVerifiedCachedUpdate(installedVersionCode: Long): Pair<GitHubReleaseInfo, File>? =
        withContext(ioDispatcher) {
            val tag = preferences.getString(KEY_CACHED_TAG, null) ?: return@withContext null
            val parsedVersion = ReleaseVersion.parse(tag.removePrefix("v")) ?: return@withContext null
            if (tag != "v${parsedVersion.name}" || parsedVersion.metadata.isNotEmpty()) return@withContext null
            val semVer = SemVer(parsedVersion.major, parsedVersion.minor, parsedVersion.patch)
            val versionCode = preferences.getLong(KEY_CACHED_VERSION_CODE, 0L)
            val assetName = preferences.getString(KEY_CACHED_ASSET_NAME, null) ?: return@withContext null
            val assetUrl = preferences.getString(KEY_CACHED_ASSET_URL, null) ?: return@withContext null
            val assetSize = preferences.getLong(KEY_CACHED_ASSET_SIZE, 0L)
            val assetSha = preferences.getString(KEY_CACHED_ASSET_SHA256, null)
            val cachedCert = preferences.getString(KEY_CACHED_CERT_SHA256, null)
            val cachedChannel = UpdateChannel.fromWire(preferences.getString(KEY_CACHED_CHANNEL, null))
                ?: UpdateChannel.STABLE
            val isPrerelease = preferences.getBoolean(KEY_CACHED_PRERELEASE, false)
            if (cachedChannel != UpdateChannel.STABLE || isPrerelease || parsedVersion.pre.isNotEmpty()) {
                return@withContext null
            }
            val current = ReleaseVersion.parse(currentVersionProvider())
            val name = preferences.getString(KEY_CACHED_NAME, null).orEmpty()
            val validCanonical = name == "elCAMBIO ${parsedVersion.name} — Build $versionCode" &&
                assetName == "elCAMBIO_${parsedVersion.name}_${versionCode}.apk"
            if (versionCode !in 1..2100000000L || assetSize !in 1..GitHubReleaseDataSource.MAX_APK_DOWNLOAD_BYTES ||
                !releaseDataSource.isAllowedUrl(assetUrl) ||
                (cachedCert == null && (!validCanonical || !releaseDataSource.isCanonicalApkUrl(tag, assetName, assetUrl))) ||
                versionCode <= installedVersionCode || (current != null && parsedVersion < current)) {
                clearCachedReleaseMeta()
                cleanupObsoleteFiles(keepFile = null, keepPartBase = null)
                return@withContext null
            }
            val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
            val storedPath = preferences.getString(KEY_CACHED_APK_PATH, null)
            val file = storedPath?.let(::File) ?: return@withContext null
            val inUpdatesDir = runCatching {
                file.canonicalPath.startsWith(updatesDir.canonicalPath + File.separator)
            }.getOrDefault(false)
            if (!inUpdatesDir || !file.exists() || !file.isFile) {
                clearCachedReleaseMeta()
                return@withContext null
            }
            val verification = apkVerifier.verify(
                apkFile = file,
                expectedPackageName = expectedPackageName,
                expectedSizeBytes = assetSize,
                expectedSha256 = assetSha,
                installedVersionCode = installedVersionCode,
                requireStrictlyNewerVersionCode = true,
                expectedSigningCertSha256FromManifest = cachedCert,
                expectedVersionCodeFromManifest = versionCode,
                expectedVersionNameFromManifest = tag.removePrefix("v")
            )
            if (verification !is ApkVerificationResult.Valid) {
                runCatching { file.delete() }
                clearCachedReleaseMeta()
                return@withContext null
            }
            val verifiedDigest = assetSha ?: UpdateDigestUtils.sha256Hex(file)
            if (assetSha == null) preferences.edit().putString(KEY_CACHED_ASSET_SHA256, verifiedDigest).apply()
            val info = GitHubReleaseInfo(
                tagName = tag,
                version = semVer,
                name = preferences.getString(KEY_CACHED_NAME, null).orEmpty().ifBlank { tag },
                body = preferences.getString(KEY_CACHED_BODY, null).orEmpty(),
                htmlUrl = preferences.getString(KEY_CACHED_HTML_URL, null)
                    .orEmpty()
                    .ifBlank { "${GitHubReleaseDataSource.RELEASES_PAGE_URL}/tag/$tag" },
                publishedAt = preferences.getString(KEY_CACHED_PUBLISHED_AT, null),
                apkAsset = com.example.domain.model.GitHubApkAsset(
                    name = assetName,
                    downloadUrl = assetUrl,
                    sizeBytes = assetSize,
                    sha256 = verifiedDigest
                ),
                versionCode = versionCode,
                channel = cachedChannel,
                isPrerelease = isPrerelease
            )
            if (!isReleaseNewer(info, currentVersionProvider(), installedVersionCode)) {
                clearCachedReleaseMeta()
                file.delete()
                return@withContext null
            }
            info to file
        }

    private suspend fun cleanupObsoleteFiles(keepFile: File?, keepPartBase: File?) = withContext(ioDispatcher) {
        val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
        if (!updatesDir.exists() || !updatesDir.isDirectory) return@withContext
        val keepPath = keepFile?.canonicalPath
        val keepPartPath = keepPartBase?.let { File(updatesDir, "${it.name}.part").canonicalPath }
        val keepMetaPath = keepPartBase?.let { File(updatesDir, "${it.name}.part.meta").canonicalPath }
        updatesDir.listFiles().orEmpty().forEach { entry ->
            if (!entry.isFile) return@forEach
            val path = entry.canonicalPath
            val keepThis = path == keepPath || path == keepPartPath || path == keepMetaPath
            if (!keepThis) {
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
        internal const val NOTIFICATION_ID_AVAILABLE = 905
        private const val APK_UPDATES_DIR = "apk_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val KEY_CACHED_TAG = "cached_release_tag"
        private const val KEY_CACHED_NAME = "cached_release_name"
        private const val KEY_CACHED_BODY = "cached_release_body"
        private const val KEY_CACHED_HTML_URL = "cached_release_html_url"
        private const val KEY_CACHED_PUBLISHED_AT = "cached_release_published_at"
        private const val KEY_CACHED_ASSET_NAME = "cached_release_asset_name"
        private const val KEY_CACHED_ASSET_URL = "cached_release_asset_url"
        private const val KEY_CACHED_ASSET_SIZE = "cached_release_asset_size"
        private const val KEY_CACHED_ASSET_SHA256 = "cached_release_asset_sha256"
        private const val KEY_CACHED_CERT_SHA256 = "cached_release_cert_sha256"
        private const val KEY_CACHED_VERSION_CODE = "cached_release_version_code"
        private const val KEY_CACHED_CHANNEL = "cached_release_channel"
        private const val KEY_CACHED_PRERELEASE = "cached_release_prerelease"
        private const val KEY_CACHED_APK_PATH = "cached_release_apk_path"
    }
}

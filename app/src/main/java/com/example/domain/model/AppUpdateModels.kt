package com.example.domain.model

import kotlinx.serialization.Serializable
import java.io.File

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val SEMVER_REGEX = Regex("^v?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:[-+].*)?$", RegexOption.IGNORE_CASE)

        fun parse(raw: String): SemVer? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            if (major < 0 || minor < 0 || patch < 0) return null
            return SemVer(major = major, minor = minor, patch = patch)
        }
    }
}

enum class UpdateChannel(val wireValue: String) {
    STABLE("stable"),
    BETA("beta"),
    INTERNAL("internal");

    companion object {
        fun fromWire(raw: String?): UpdateChannel? = when (raw?.trim()?.lowercase()) {
            "stable" -> STABLE
            "beta" -> BETA
            "internal" -> INTERNAL
            else -> null
        }
    }
}

@Serializable
data class UpdateManifestApkDto(
    val name: String = "",
    val url: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = ""
)

@Serializable
data class UpdateManifestDto(
    val schemaVersion: Int = 0,
    val applicationId: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val channel: String = "",
    val publishedAt: String? = null,
    val apk: UpdateManifestApkDto = UpdateManifestApkDto(),
    val signingCertificateSha256: String = ""
)

data class UpdateManifest(
    val schemaVersion: Int,
    val applicationId: String,
    val versionName: String,
    val versionCode: Long,
    val channel: UpdateChannel,
    val publishedAt: String?,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val apkSha256: String,
    val signingCertificateSha256: String
)

enum class AppUpdateErrorKind {
    NETWORK,
    NO_RELEASES,
    INTEGRITY,
    SIGNATURE,
    COMPATIBILITY,
    PERMISSION,
    STORAGE,
    INVALID_APK
}

data class GitHubApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String? = null
)

data class GitHubReleaseInfo(
    val tagName: String,
    val version: SemVer,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String?,
    val apkAsset: GitHubApkAsset?,
    val manifest: UpdateManifest? = null,
    val versionCode: Long? = manifest?.versionCode,
    val channel: UpdateChannel = manifest?.channel ?: UpdateChannel.STABLE,
    val isPrerelease: Boolean = false
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val partialBytes: Long = 0L
    ) : AppUpdateState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long?,
        val restartedFromZero: Boolean = false
    ) : AppUpdateState

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFile: File,
        val canInstallPackages: Boolean
    ) : AppUpdateState

    data class Error(
        val message: String,
        val release: GitHubReleaseInfo? = null,
        val isDownloadError: Boolean = false,
        val errorKind: AppUpdateErrorKind = AppUpdateErrorKind.NETWORK,
        val partialBytes: Long = 0L
    ) : AppUpdateState
}

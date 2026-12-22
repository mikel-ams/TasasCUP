package com.example.data.repository

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.domain.model.AppUpdateErrorKind
import java.io.File
import java.security.MessageDigest

object UpdateDigestUtils {
    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun normalizeSha256(raw: String?): String? {
        val cleaned = raw?.trim()?.replace(":", "")?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return cleaned.takeIf { SHA256_REGEX.matches(it) }
    }

    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
}

sealed interface ApkVerificationResult {
    data class Valid(
        val packageName: String,
        val versionCode: Long,
        val signingCertSha256s: Set<String>
    ) : ApkVerificationResult

    data class Invalid(
        val kind: AppUpdateErrorKind,
        val reason: String
    ) : ApkVerificationResult
}

/**
 * Contrato desacoplado de verificación de APK (facilita migración posterior a AMS Updater Core).
 */
interface ApkVerifier {
    fun verify(
        apkFile: File,
        expectedPackageName: String,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        installedVersionCode: Long,
        requireStrictlyNewerVersionCode: Boolean,
        expectedSigningCertSha256FromManifest: String?,
        expectedVersionCodeFromManifest: Long? = null,
        expectedVersionNameFromManifest: String? = null
    ): ApkVerificationResult
}

class AndroidApkVerifier(
    private val context: Context,
    private val installedCertSha256Provider: () -> Set<String> = { readInstalledSigningCertSha256s(context) }
) : ApkVerifier {

    override fun verify(
        apkFile: File,
        expectedPackageName: String,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        installedVersionCode: Long,
        requireStrictlyNewerVersionCode: Boolean,
        expectedSigningCertSha256FromManifest: String?,
        expectedVersionCodeFromManifest: Long?,
        expectedVersionNameFromManifest: String?
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.INTEGRITY, "APK file missing or empty")
        }
        if (expectedSizeBytes > 0L && apkFile.length() != expectedSizeBytes) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.INTEGRITY, "APK size mismatch")
        }

        val normalizedExpectedSha = UpdateDigestUtils.normalizeSha256(expectedSha256)
        if (!expectedSha256.isNullOrBlank() && normalizedExpectedSha == null) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.INTEGRITY, "Malformed expected SHA-256")
        }
        if (normalizedExpectedSha != null) {
            val actualSha = runCatching { UpdateDigestUtils.sha256Hex(apkFile) }.getOrNull()
                ?: return ApkVerificationResult.Invalid(AppUpdateErrorKind.INTEGRITY, "Failed to hash APK")
            if (!actualSha.equals(normalizedExpectedSha, ignoreCase = true)) {
                return ApkVerificationResult.Invalid(AppUpdateErrorKind.INTEGRITY, "SHA-256 mismatch")
            }
        }

        val archiveInfo = readArchivePackageInfo(context.packageManager, apkFile.absolutePath)
            ?: return ApkVerificationResult.Invalid(AppUpdateErrorKind.INVALID_APK, "Corrupt or unreadable APK")

        if (archiveInfo.packageName != expectedPackageName) {
            return ApkVerificationResult.Invalid(
                AppUpdateErrorKind.COMPATIBILITY,
                "Unexpected packageName: ${archiveInfo.packageName}"
            )
        }

        if (expectedVersionNameFromManifest != null && archiveInfo.versionName != expectedVersionNameFromManifest) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.COMPATIBILITY, "APK versionName does not match manifest")
        }
        val archiveVersionCode = extractVersionCode(archiveInfo)
        if (expectedVersionCodeFromManifest != null && archiveVersionCode != expectedVersionCodeFromManifest) {
            return ApkVerificationResult.Invalid(
                AppUpdateErrorKind.COMPATIBILITY,
                "APK versionCode $archiveVersionCode does not match manifest $expectedVersionCodeFromManifest"
            )
        }
        val versionValid = if (requireStrictlyNewerVersionCode) {
            archiveVersionCode > installedVersionCode
        } else {
            archiveVersionCode >= installedVersionCode
        }
        if (!versionValid) {
            return ApkVerificationResult.Invalid(
                AppUpdateErrorKind.COMPATIBILITY,
                "APK versionCode $archiveVersionCode is incompatible with installed $installedVersionCode"
            )
        }

        val archiveSigning = extractSigningDetails(archiveInfo)
        if (archiveSigning.currentSigners.isEmpty()) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.SIGNATURE, "APK has no readable signing certificates")
        }

        // Referencia confiable principal: la firma de la aplicación instalada (fallo cerrado si es indeterminada)
        val installedCerts = installedCertSha256Provider()
        if (installedCerts.isEmpty()) {
            return ApkVerificationResult.Invalid(
                AppUpdateErrorKind.SIGNATURE,
                "Installed app signing certificates could not be determined"
            )
        }

        val signerMatches = if (archiveSigning.hasMultipleSigners || installedCerts.size > 1) {
            // Para múltiples firmantes se exige igualdad exacta del conjunto actual.
            archiveSigning.currentSigners == installedCerts
        } else {
            // Para firmante único se acepta coincidencia actual o presencia en su linaje autorizado.
            val installedSigner = installedCerts.single()
            installedSigner in archiveSigning.currentSigners || installedSigner in archiveSigning.historySigners
        }
        if (!signerMatches) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.SIGNATURE, "APK signature does not match installed app")
        }

        val manifestCert = UpdateDigestUtils.normalizeSha256(expectedSigningCertSha256FromManifest)
        if (manifestCert != null && manifestCert !in archiveSigning.currentSigners) {
            return ApkVerificationResult.Invalid(AppUpdateErrorKind.SIGNATURE, "APK signature does not match manifest digest")
        }

        return ApkVerificationResult.Valid(
            packageName = archiveInfo.packageName,
            versionCode = archiveVersionCode,
            signingCertSha256s = archiveSigning.currentSigners
        )
    }

    companion object {
        @Suppress("DEPRECATION")
        fun readArchivePackageInfo(pm: PackageManager, archivePath: String): PackageInfo? = runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageArchiveInfo(archivePath, flags)
            }
        }.getOrNull()

        @Suppress("DEPRECATION")
        fun readInstalledSigningCertSha256s(context: Context): Set<String> = runCatching {
            val pm = context.packageManager
            val pkgName = context.packageName
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageInfo(pkgName, flags)
            }
            extractSigningCertSha256s(info)
        }.getOrDefault(emptySet())

        internal data class SigningDetails(
            val currentSigners: Set<String>,
            val historySigners: Set<String>,
            val hasMultipleSigners: Boolean
        )

        @Suppress("DEPRECATION")
        internal fun extractSigningDetails(info: PackageInfo): SigningDetails {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo ?: return SigningDetails(emptySet(), emptySet(), false)
                val current = signingInfo.apkContentsSigners.orEmpty()
                    .map { UpdateDigestUtils.sha256Hex(it.toByteArray()) }
                    .toSet()
                val history = if (signingInfo.hasMultipleSigners()) {
                    current
                } else {
                    signingInfo.signingCertificateHistory.orEmpty()
                        .map { UpdateDigestUtils.sha256Hex(it.toByteArray()) }
                        .toSet()
                }
                SigningDetails(
                    currentSigners = current,
                    historySigners = history,
                    hasMultipleSigners = signingInfo.hasMultipleSigners()
                )
            } else {
                val legacy = info.signatures.orEmpty()
                    .map { UpdateDigestUtils.sha256Hex(it.toByteArray()) }
                    .toSet()
                SigningDetails(
                    currentSigners = legacy,
                    historySigners = legacy,
                    hasMultipleSigners = legacy.size > 1
                )
            }
        }

        @Suppress("DEPRECATION")
        fun extractSigningCertSha256s(info: PackageInfo): Set<String> =
            extractSigningDetails(info).currentSigners

        @Suppress("DEPRECATION")
        fun extractVersionCode(info: PackageInfo): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else info.versionCode.toLong()
    }
}

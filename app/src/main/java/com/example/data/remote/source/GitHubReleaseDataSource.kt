package com.example.data.remote.source

import com.example.data.repository.UpdateDigestUtils
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.domain.model.ReleaseVersion
import kotlinx.serialization.builtins.ListSerializer
import com.example.domain.model.UpdateChannel
import com.example.domain.model.UpdateManifest
import com.example.domain.model.UpdateManifestDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

class AppUpdateException(
    val kind: AppUpdateErrorKind,
    override val message: String,
    cause: Throwable? = null
) : IOException(message, cause)

@Serializable
internal data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type")
    val contentType: String = "",
    val digest: String? = null,
    val state: String = "uploaded"
)

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at")
    val publishedAt: String? = null,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
internal data class PartialDownloadMeta(
    val url: String,
    val expectedSizeBytes: Long,
    val expectedSha256: String? = null,
    val validator: String
)

@Singleton
class GitHubReleaseDataSource(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseApiUrl: String = DEFAULT_GITHUB_API_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val requireHttps: Boolean = true,
    private val allowedHosts: Set<String> = DEFAULT_ALLOWED_HOSTS,
    private val maxDownloadBytes: Long = MAX_APK_DOWNLOAD_BYTES
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        baseApiUrl = DEFAULT_GITHUB_API_URL,
        ioDispatcher = Dispatchers.IO,
        requireHttps = true,
        allowedHosts = DEFAULT_ALLOWED_HOSTS,
        maxDownloadBytes = MAX_APK_DOWNLOAD_BYTES
    )

    private val noRedirectClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun fetchLatestRelease(
        expectedChannel: UpdateChannel = UpdateChannel.STABLE
    ): GitHubReleaseInfo = withContext(ioDispatcher) {
        if (expectedChannel == UpdateChannel.INTERNAL) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Internal builds are not public")
        }
        if (expectedChannel == UpdateChannel.BETA) {
            val candidates = mutableListOf<GitHubReleaseInfo>()
            for (page in 1..5) {
                val raw = executeValidatedGet(
                    "${baseApiUrl.trimEnd('/')}/repos/$REPO_SLUG/releases?per_page=30&page=$page",
                    "application/vnd.github+json", emptyMap(), MAX_JSON_RESPONSE_BYTES
                ) { response ->
                    if (!response.isSuccessful) throw AppUpdateException(AppUpdateErrorKind.NETWORK, "GitHub API HTTP ${response.code}")
                    readBodyBounded(response, MAX_JSON_RESPONSE_BYTES)
                }
                val entries = json.decodeFromString(ListSerializer(GitHubReleaseDto.serializer()), raw)
                for (entry in entries.filterNot { it.draft }) {
                    try {
                        candidates += resolveRelease(entry, expectedChannel)
                    } catch (e: AppUpdateException) {
                        if (e.kind == AppUpdateErrorKind.NETWORK) throw e
                    }
                }
                if (entries.size < 30) break
            }
            return@withContext candidates.groupBy { it.versionCode }.values
                .filter { it.size == 1 }.flatten()
                .maxWithOrNull(compareBy<GitHubReleaseInfo> { ReleaseVersion.parse(it.tagName.removePrefix("v")) }
                    .thenBy { it.versionCode })
                ?: throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "No compatible public release")
        }
        val url = "${baseApiUrl.trimEnd('/')}/repos/$REPO_SLUG/releases/latest"
        val bodyText = executeValidatedGet(
            url = url,
            accept = "application/vnd.github+json",
            extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28"),
            maxBytes = MAX_JSON_RESPONSE_BYTES
        ) { response ->
            if (response.code == 404) {
                throw AppUpdateException(
                    kind = AppUpdateErrorKind.NO_RELEASES,
                    message = "No public releases found"
                )
            }
            if (!response.isSuccessful) {
                throw AppUpdateException(
                    kind = AppUpdateErrorKind.NETWORK,
                    message = "GitHub API HTTP ${response.code}"
                )
            }
            readBodyBounded(response, MAX_JSON_RESPONSE_BYTES)
        }

        val dto = try {
            json.decodeFromString(GitHubReleaseDto.serializer(), bodyText)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Malformed GitHub release JSON", t)
        }

        if (dto.draft) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Release is draft")
        }
        if (expectedChannel == UpdateChannel.STABLE && dto.prerelease) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Prerelease ignored on stable channel")
        }

        resolveRelease(dto, expectedChannel)
    }

    private suspend fun resolveRelease(dto: GitHubReleaseDto, expectedChannel: UpdateChannel): GitHubReleaseInfo {
        if (dto.draft || (expectedChannel == UpdateChannel.STABLE && dto.prerelease)) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Release outside channel")
        }
        val semantic = ReleaseVersion.parse(dto.tagName.removePrefix("v"))
        if (semantic == null || semantic.pre.isNotEmpty() != dto.prerelease ||
            semantic.pre.firstOrNull()?.let { it !in listOf("beta", "rc") } == true)
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Invalid public tag/channel")
        val manifests = dto.assets.filter { it.name.equals(MANIFEST_FILE_NAME, ignoreCase = true) }
        if (manifests.size > 1) throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Ambiguous manifest")
        // Legacy compatibility: if a manifest exists, it must still validate. Never fall back on an invalid manifest.
        val manifest = manifests.singleOrNull()?.let { fetchManifestStrict(it.browserDownloadUrl) }
        if (manifest != null) {
            val asset = dto.assets.singleOrNull {
                it.name == manifest.apkName && it.browserDownloadUrl == manifest.apkUrl &&
                    it.size == manifest.apkSizeBytes && it.state == "uploaded"
            } ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Manifest APK does not match asset")
            if (asset.digest != null && assetDigest(asset) != manifest.apkSha256)
                throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Asset digest disagrees with manifest")
            return buildReleaseInfo(dto, manifest, expectedChannel)
        }
        return apkOnlyRelease(dto, expectedChannel)
    }

    private fun assetDigest(asset: GitHubAssetDto): String? {
        val raw = asset.digest ?: return null
        return raw.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            ?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }?.lowercase()
            ?: throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Invalid asset digest")
    }

    internal fun apkOnlyRelease(dto: GitHubReleaseDto, channel: UpdateChannel): GitHubReleaseInfo {
        val versionName = dto.tagName.removePrefix("v")
        val version = ReleaseVersion.parse(versionName)
            ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Invalid release tag")
        val preliminary = version.pre.isNotEmpty()
        if (dto.tagName != "v${version.name}" || version.metadata.isNotEmpty() ||
            (preliminary && (version.pre.size != 2 || version.pre.first() !in listOf("beta", "rc") || !version.pre[1].all { it in '0'..'9' })) ||
            dto.prerelease != preliminary || dto.draft ||
            (preliminary && channel != UpdateChannel.BETA) || channel == UpdateChannel.INTERNAL)
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Release channel mismatch")
        val title = Regex("""elCAMBIO ${Regex.escape(versionName)} — Build ([1-9][0-9]*)""")
        val code = title.matchEntire(dto.name)?.groupValues?.get(1)?.toLongOrNull()
            ?.takeIf { it in 1..2100000000L }
            ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Missing or invalid build")
        val asset = dto.assets.singleOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Missing or ambiguous APK")
        if (asset.name != "elCAMBIO_${versionName}_${code}.apk" || asset.state != "uploaded" ||
            asset.size !in 1..maxDownloadBytes || !isAllowedUrl(asset.browserDownloadUrl))
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "APK does not match release")
        if (!isCanonicalApkUrl(dto.tagName, asset.name, asset.browserDownloadUrl))
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "APK is not in official repository")
        return GitHubReleaseInfo(dto.tagName, SemVer(version.major, version.minor, version.patch),
            dto.name, dto.body, "$RELEASES_PAGE_URL/tag/${dto.tagName}", dto.publishedAt,
            GitHubApkAsset(asset.name, asset.browserDownloadUrl, asset.size, assetDigest(asset)),
            versionCode = code, channel = if (preliminary) UpdateChannel.BETA else UpdateChannel.STABLE,
            isPrerelease = preliminary)
    }

    internal fun parseReleaseJson(
        rawJson: String,
        manifest: UpdateManifest? = null,
        expectedChannel: UpdateChannel = UpdateChannel.STABLE
    ): GitHubReleaseInfo {
        val dto = json.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
        return buildReleaseInfo(dto = dto, manifest = manifest, expectedChannel = expectedChannel)
    }

    internal fun parseManifestJson(rawJson: String): UpdateManifest {
        val dto = json.decodeFromString(UpdateManifestDto.serializer(), rawJson)
        if (dto.schemaVersion != SUPPORTED_MANIFEST_SCHEMA) {
            throw AppUpdateException(
                AppUpdateErrorKind.COMPATIBILITY,
                "Unsupported manifest schemaVersion: ${dto.schemaVersion}"
            )
        }
        val channel = UpdateChannel.fromWire(dto.channel)
            ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Unknown manifest channel: ${dto.channel}")
        val apkUrl = dto.apk.url.trim()
        if (!isAllowedUrl(apkUrl)) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Manifest APK URL is not allowed")
        }
        val normalizedApkSha = UpdateDigestUtils.normalizeSha256(dto.apk.sha256)
            ?: throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Manifest APK SHA-256 is invalid")
        val normalizedCertSha = UpdateDigestUtils.normalizeSha256(dto.signingCertificateSha256)
            ?: throw AppUpdateException(AppUpdateErrorKind.SIGNATURE, "Manifest signing certificate SHA-256 is invalid")
        val apkName = dto.apk.name.trim()
        if (apkName.isBlank() || !apkName.endsWith(".apk", ignoreCase = true)) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Manifest APK name is invalid")
        }
        if (dto.apk.sizeBytes <= 0L || dto.apk.sizeBytes > maxDownloadBytes) {
            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Manifest APK size is out of allowed bounds")
        }
        if (dto.applicationId.isBlank() || dto.versionName.isBlank() || dto.versionCode < 1L) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Manifest metadata incomplete")
        }
        return UpdateManifest(
            schemaVersion = dto.schemaVersion,
            applicationId = dto.applicationId.trim(),
            versionName = dto.versionName.trim(),
            versionCode = dto.versionCode,
            channel = channel,
            publishedAt = dto.publishedAt?.trim()?.takeIf { it.isNotEmpty() },
            apkName = apkName,
            apkUrl = apkUrl,
            apkSizeBytes = dto.apk.sizeBytes,
            apkSha256 = normalizedApkSha,
            signingCertificateSha256 = normalizedCertSha
        )
    }

    private fun buildReleaseInfo(
        dto: GitHubReleaseDto,
        manifest: UpdateManifest?,
        expectedChannel: UpdateChannel
    ): GitHubReleaseInfo {
        if (dto.draft) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Release is draft")
        }
        if (expectedChannel == UpdateChannel.STABLE && dto.prerelease) {
            throw AppUpdateException(AppUpdateErrorKind.NO_RELEASES, "Prerelease ignored on stable channel")
        }
        if (manifest != null && (manifest.channel == UpdateChannel.INTERNAL ||
            manifest.channel != (if (dto.prerelease) UpdateChannel.BETA else UpdateChannel.STABLE))) {
            throw AppUpdateException(
                AppUpdateErrorKind.COMPATIBILITY,
                "Manifest channel ${manifest.channel} does not match $expectedChannel"
            )
        }

        val tagName = dto.tagName.trim()
        val version = SemVer.parse(tagName)
            ?: throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Invalid release tag version: $tagName")
        if (manifest != null) {
            val manifestSemVer = SemVer.parse(manifest.versionName)
                ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Invalid manifest versionName: ${manifest.versionName}")
            if (manifestSemVer != version || manifest.versionName != tagName.removePrefix("v")) {
                throw AppUpdateException(
                    AppUpdateErrorKind.COMPATIBILITY,
                    "Manifest versionName (${manifest.versionName}) does not match release tag ($tagName)"
                )
            }
        }

        val validHtmlUrl = dto.htmlUrl.trim().takeIf(::isAllowedUrl)
            ?: "$RELEASES_PAGE_URL/tag/$tagName"

        val apkAsset = if (manifest != null) {
            GitHubApkAsset(
                name = manifest.apkName,
                downloadUrl = manifest.apkUrl,
                sizeBytes = manifest.apkSizeBytes,
                sha256 = manifest.apkSha256
            )
        } else {
            val apkCandidates = dto.assets.filter { asset ->
                asset.name.trim().endsWith(".apk", ignoreCase = true) &&
                    isAllowedUrl(asset.browserDownloadUrl.trim())
            }
            val selected = apkCandidates.firstOrNull { asset ->
                asset.name.contains("release", ignoreCase = true) ||
                    asset.contentType.equals(APK_MIME_TYPE, ignoreCase = true)
            } ?: apkCandidates.firstOrNull()
            selected?.let { asset ->
                GitHubApkAsset(
                    name = asset.name.trim(),
                    downloadUrl = asset.browserDownloadUrl.trim(),
                    sizeBytes = asset.size.coerceAtLeast(0L)
                )
            }
        }

        return GitHubReleaseInfo(
            tagName = tagName,
            version = version,
            name = dto.name.trim().ifEmpty { tagName },
            body = dto.body.trim(),
            htmlUrl = validHtmlUrl,
            publishedAt = dto.publishedAt?.trim()?.takeIf { it.isNotEmpty() },
            apkAsset = apkAsset,
            manifest = manifest,
            versionCode = manifest?.versionCode,
            channel = manifest?.channel ?: if (dto.prerelease) UpdateChannel.BETA else UpdateChannel.STABLE,
            isPrerelease = dto.prerelease
        )
    }

    private suspend fun fetchManifestStrict(url: String): UpdateManifest {
        val raw = executeValidatedGet(
            url = url,
            accept = "application/json",
            extraHeaders = emptyMap(),
            maxBytes = MAX_JSON_RESPONSE_BYTES
        ) { response ->
            if (!response.isSuccessful) {
                throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Manifest HTTP ${response.code}")
            }
            readBodyBounded(response, MAX_JSON_RESPONSE_BYTES)
        }
        return try {
            parseManifestJson(raw)
        } catch (ce: CancellationException) {
            throw ce
        } catch (aue: AppUpdateException) {
            throw aue
        } catch (t: Throwable) {
            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Malformed update manifest JSON", t)
        }
    }

    internal fun partialDownloadBytes(asset: GitHubApkAsset, targetFile: File): Long {
        val parent = targetFile.parentFile ?: return 0L
        val tempFile = partFile(parent, targetFile)
        val metaFile = partMetaFile(parent, targetFile)
        if (!tempFile.exists() || !tempFile.isFile || tempFile.length() <= 0L) return 0L
        val meta = readPartialMeta(metaFile) ?: return 0L
        if (!isMetaCompatible(meta, asset) || tempFile.length() >= meta.expectedSizeBytes) return 0L
        return tempFile.length()
    }

    internal fun clearPartialDownload(targetFile: File) {
        val parent = targetFile.parentFile ?: return
        runCatching { partFile(parent, targetFile).delete() }
        runCatching { partMetaFile(parent, targetFile).delete() }
    }

    suspend fun downloadApk(
        asset: GitHubApkAsset,
        targetFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ) = downloadApk(
        asset = asset,
        targetFile = targetFile,
        onRestartedFromZero = {},
        onProgress = onProgress
    )

    suspend fun downloadApk(
        asset: GitHubApkAsset,
        targetFile: File,
        onRestartedFromZero: () -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ) = withContext(ioDispatcher) {
        if (!isAllowedUrl(asset.downloadUrl)) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Disallowed download URL or scheme")
        }
        if (asset.sizeBytes > maxDownloadBytes) {
            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "APK exceeds maximum allowed download size")
        }

        val parent = targetFile.parentFile ?: throw AppUpdateException(AppUpdateErrorKind.STORAGE, "Missing target dir")
        parent.mkdirs()
        val tempFile = partFile(parent, targetFile)
        val metaFile = partMetaFile(parent, targetFile)

        var existingBytes = 0L
        var resumeMeta: PartialDownloadMeta? = null
        var notifiedRestart = false

        if (tempFile.exists() && tempFile.isFile && tempFile.length() > 0L) {
            val saved = readPartialMeta(metaFile)
            if (saved != null && isMetaCompatible(saved, asset) && tempFile.length() < saved.expectedSizeBytes) {
                existingBytes = tempFile.length()
                resumeMeta = saved
            } else {
                clearPartialFiles(tempFile, metaFile)
                notifiedRestart = true
                onRestartedFromZero()
            }
        } else if (metaFile.exists()) {
            runCatching { metaFile.delete() }
        }

        suspend fun streamResponseToFile(
            response: Response,
            startOffset: Long,
            append: Boolean,
            expectedTotal: Long?,
            validator: String?
        ) {
            val body = response.body
                ?: throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Empty APK download body")
            val requiredTotal = asset.sizeBytes.takeIf { it > 0L } ?: expectedTotal
                ?: body.contentLength().takeIf { it > 0L }
            if (requiredTotal != null && expectedTotal != null && requiredTotal != expectedTotal) {
                throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "APK size disagrees with release metadata")
            }
            if (requiredTotal != null && requiredTotal > maxDownloadBytes) {
                throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Response exceeds maximum APK size")
            }
            val remainingBytes = if (requiredTotal != null) {
                (requiredTotal - startOffset).coerceAtLeast(0L)
            } else {
                MIN_FREE_SPACE_BYTES
            }
            val requiredSpace = remainingBytes + STORAGE_SAFETY_MARGIN_BYTES
            if (parent.usableSpace > 0L && parent.usableSpace < requiredSpace) {
                throw AppUpdateException(AppUpdateErrorKind.STORAGE, "Insufficient storage for APK download")
            }

            if (!append) {
                clearPartialFiles(tempFile, metaFile)
                if (!validator.isNullOrBlank() && requiredTotal != null && requiredTotal > 0L) {
                    writePartialMeta(
                        metaFile,
                        PartialDownloadMeta(
                            url = asset.downloadUrl,
                            expectedSizeBytes = requiredTotal,
                            expectedSha256 = asset.sha256,
                            validator = validator
                        )
                    )
                }
            }

            var downloaded = startOffset
            try {
                body.byteStream().use { input ->
                    java.io.FileOutputStream(tempFile, append).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var lastReportBytes = startOffset
                        onProgress(downloaded, requiredTotal)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            downloaded += read
                            if (downloaded > maxDownloadBytes || (requiredTotal != null && downloaded > requiredTotal)) {
                                throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Downloaded bytes exceeded limit")
                            }
                            output.write(buffer, 0, read)
                            if (downloaded - lastReportBytes >= PROGRESS_STEP_BYTES) {
                                lastReportBytes = downloaded
                                onProgress(downloaded, requiredTotal)
                            }
                        }
                        output.flush()
                        onProgress(downloaded, requiredTotal)
                    }
                }
                if (requiredTotal != null && downloaded != requiredTotal) {
                    throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Incomplete APK response")
                }
                // Both paths are in the same cache directory. Never copy a partial APK to the final path.
                if (!tempFile.renameTo(targetFile)) {
                    throw AppUpdateException(AppUpdateErrorKind.STORAGE, "Unable to promote completed APK")
                }
                runCatching { metaFile.delete() }
            } catch (ce: CancellationException) {
                // Keep .part only if backed by a strong validator and strictly incomplete.
                if (downloaded <= 0L || validator.isNullOrBlank() || (requiredTotal != null && downloaded >= requiredTotal)) {
                    clearPartialFiles(tempFile, metaFile)
                }
                throw ce
            } catch (aue: AppUpdateException) {
                if (aue.kind != AppUpdateErrorKind.NETWORK) {
                    clearPartialFiles(tempFile, metaFile)
                } else if (downloaded <= 0L || validator.isNullOrBlank()) {
                    clearPartialFiles(tempFile, metaFile)
                }
                throw aue
            } catch (t: Throwable) {
                if (t is IOException && downloaded > 0L && !validator.isNullOrBlank() &&
                    (requiredTotal == null || downloaded < requiredTotal)
                ) {
                    throw t
                }
                clearPartialFiles(tempFile, metaFile)
                throw t
            }
        }

        val requestHeaders = if (resumeMeta != null && existingBytes > 0L) {
            mapOf(
                "Range" to "bytes=$existingBytes-",
                "If-Range" to resumeMeta.validator
            )
        } else {
            emptyMap()
        }

        var needsFreshRetryAfter416 = false

        executeValidatedGet(
            url = asset.downloadUrl,
            accept = "application/octet-stream",
            extraHeaders = requestHeaders,
            maxBytes = maxDownloadBytes
        ) { response ->
            val code = response.code
            if (resumeMeta != null && existingBytes > 0L) {
                when (code) {
                    206 -> {
                        val contentRange = parseContentRange(response.header("Content-Range"))
                        val responseValidator = extractStrongValidator(response)
                        val validatorMatches = responseValidator != null && responseValidator == resumeMeta.validator
                        val rangeMatches = contentRange != null &&
                            contentRange.start == existingBytes &&
                            contentRange.total == resumeMeta.expectedSizeBytes &&
                            contentRange.end == contentRange.total - 1L &&
                            (response.body?.contentLength()?.let { it < 0L || it == contentRange.total - existingBytes } == true)
                        if (validatorMatches && rangeMatches && contentRange != null) {
                            streamResponseToFile(
                                response = response,
                                startOffset = existingBytes,
                                append = true,
                                expectedTotal = contentRange.total,
                                validator = resumeMeta.validator
                            )
                            return@executeValidatedGet
                        } else {
                            clearPartialFiles(tempFile, metaFile)
                            if (!notifiedRestart) {
                                notifiedRestart = true
                                onRestartedFromZero()
                            }
                            needsFreshRetryAfter416 = true
                            return@executeValidatedGet
                        }
                    }
                    200 -> {
                        clearPartialFiles(tempFile, metaFile)
                        if (!notifiedRestart) {
                            notifiedRestart = true
                            onRestartedFromZero()
                        }
                        val validator = extractStrongValidator(response)
                        val total = response.body?.contentLength()?.takeIf { it > 0L }
                            ?: asset.sizeBytes.takeIf { it > 0L }
                        streamResponseToFile(
                            response = response,
                            startOffset = 0L,
                            append = false,
                            expectedTotal = total,
                            validator = validator
                        )
                        return@executeValidatedGet
                    }
                    416 -> {
                        clearPartialFiles(tempFile, metaFile)
                        if (!notifiedRestart) {
                            notifiedRestart = true
                            onRestartedFromZero()
                        }
                        needsFreshRetryAfter416 = true
                        return@executeValidatedGet
                    }
                    else -> {
                        throw AppUpdateException(AppUpdateErrorKind.NETWORK, "APK download HTTP $code")
                    }
                }
            }

            if (response.code != 200) {
                throw AppUpdateException(AppUpdateErrorKind.NETWORK, "APK download HTTP $code")
            }
            val validator = extractStrongValidator(response)
            val total = response.body?.contentLength()?.takeIf { it > 0L }
                ?: asset.sizeBytes.takeIf { it > 0L }
            streamResponseToFile(
                response = response,
                startOffset = 0L,
                append = false,
                expectedTotal = total,
                validator = validator
            )
        }

        if (needsFreshRetryAfter416) {
            executeValidatedGet(
                url = asset.downloadUrl,
                accept = "application/octet-stream",
                extraHeaders = emptyMap(),
                maxBytes = maxDownloadBytes
            ) { response ->
                if (response.code != 200) {
                    throw AppUpdateException(AppUpdateErrorKind.NETWORK, "APK download HTTP ${response.code}")
                }
                val validator = extractStrongValidator(response)
                val total = response.body?.contentLength()?.takeIf { it > 0L }
                    ?: asset.sizeBytes.takeIf { it > 0L }
                streamResponseToFile(
                    response = response,
                    startOffset = 0L,
                    append = false,
                    expectedTotal = total,
                    validator = validator
                )
            }
        }
    }

    private fun partFile(parent: File, targetFile: File): File = File(parent, "${targetFile.name}.part")
    private fun partMetaFile(parent: File, targetFile: File): File = File(parent, "${targetFile.name}.part.meta")

    private fun clearPartialFiles(tempFile: File, metaFile: File) {
        runCatching { tempFile.delete() }
        runCatching { metaFile.delete() }
    }

    private fun isMetaCompatible(meta: PartialDownloadMeta, asset: GitHubApkAsset): Boolean =
        meta.url == asset.downloadUrl &&
            meta.expectedSizeBytes > 0L &&
            (asset.sizeBytes <= 0L || meta.expectedSizeBytes == asset.sizeBytes) &&
            meta.expectedSha256 == asset.sha256 &&
            isStrongETag(meta.validator)

    private fun readPartialMeta(metaFile: File): PartialDownloadMeta? = try {
        if (!metaFile.exists() || !metaFile.isFile || metaFile.length() > MAX_PART_META_BYTES) {
            null
        } else {
            json.decodeFromString(PartialDownloadMeta.serializer(), metaFile.readText(Charsets.UTF_8))
        }
    } catch (_: Throwable) {
        null
    }

    private fun writePartialMeta(metaFile: File, meta: PartialDownloadMeta) {
        runCatching {
            metaFile.writeText(json.encodeToString(PartialDownloadMeta.serializer(), meta), Charsets.UTF_8)
        }
    }

    private fun isStrongETag(value: String): Boolean =
        value.length >= 2 && value.first() == '"' && value.last() == '"' &&
            value.substring(1, value.lastIndex).all { it.code == 0x21 || it.code in 0x23..0x7e || it.code in 0x80..0xff }

    private fun extractStrongValidator(response: Response): String? =
        response.header("ETag")?.trim()?.takeIf(::isStrongETag)

    private data class ContentRangeSpec(val start: Long, val end: Long, val total: Long)

    private fun parseContentRange(header: String?): ContentRangeSpec? {
        val raw = header?.trim() ?: return null
        val match = CONTENT_RANGE_REGEX.matchEntire(raw) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        return ContentRangeSpec(start = start, end = end, total = total)
    }

    private suspend fun <T> executeValidatedGet(
        url: String,
        accept: String,
        extraHeaders: Map<String, String>,
        maxBytes: Long,
        consumer: suspend (Response) -> T
    ): T {
        var currentUrl = url
        var redirects = 0
        while (true) {
            if (!isAllowedUrl(currentUrl)) {
                throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Blocked disallowed URL or redirect target")
            }
            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept", accept)
                .header("User-Agent", "elCAMBIO-Android")
                .get()
            if (accept == "application/octet-stream") requestBuilder.header("Accept-Encoding", "identity")
            extraHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }

            val call = noRedirectClient.newCall(requestBuilder.build())
            val response = call.awaitResponse()
            val code = response.code
            if (code in 300..399) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                    throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Invalid or too many redirects")
                }
                val baseParsed = currentUrl.toHttpUrlOrNull()
                val nextUrl = baseParsed?.resolve(location)?.toString()
                    ?: throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Unresolvable redirect URL")
                if (!isAllowedUrl(nextUrl)) {
                    throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Redirect target host or scheme not allowed")
                }
                currentUrl = nextUrl
                redirects++
                continue
            }

            return coroutineScope {
                // The response has already delivered headers. Keep cancellation attached to the call
                // while the blocking body read is in progress, on a different dispatcher.
                val cancelWatcher = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        call.cancel()
                    }
                }
                try {
                    response.use { resp ->
                        if (resp.body?.contentLength()?.let { it > maxBytes } == true) {
                            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Response body exceeds size limit")
                        }
                        consumer(resp)
                    }
                } catch (e: IOException) {
                    coroutineContext.ensureActive()
                    throw e
                } finally {
                    cancelWatcher.cancel()
                }
            }
        }
    }

    private suspend fun readBodyBounded(response: Response, maxBytes: Long): String {
        val body = response.body ?: throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Empty response body")
        val bytes = body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "JSON response exceeded size limit")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
        val text = String(bytes, Charsets.UTF_8)
        if (text.isBlank()) throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Empty response body")
        return text
    }

    internal fun isCanonicalApkUrl(tag: String, name: String, url: String): Boolean =
        isAllowedUrl(url) && (!requireHttps || url == "$RELEASES_PAGE_URL/download/$tag/$name")

    internal fun isAllowedUrl(url: String): Boolean {
        val parsed: HttpUrl = url.toHttpUrlOrNull() ?: return false
        val schemeOk = if (requireHttps) {
            parsed.scheme == "https"
        } else {
            parsed.scheme == "https" || (parsed.scheme == "http" && parsed.host in LOOPBACK_HOSTS)
        }
        if (!schemeOk || parsed.username.isNotEmpty() || parsed.password.isNotEmpty() ||
            (requireHttps && parsed.port != 443)) return false
        val host = parsed.host.lowercase()
        if (host in allowedHosts) return true
        return !requireHttps && host in LOOPBACK_HOSTS
    }

    companion object {
        const val REPO_OWNER = "mikel-ams"
        const val REPO_NAME = "TasasCUP"
        const val REPO_SLUG = "$REPO_OWNER/$REPO_NAME"
        const val DEFAULT_GITHUB_API_URL = "https://api.github.com"
        const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases"
        const val MANIFEST_FILE_NAME = "update-manifest.json"
        const val SUPPORTED_MANIFEST_SCHEMA = 1
        const val MAX_APK_DOWNLOAD_BYTES = 100L * 1024L * 1024L
        const val MAX_JSON_RESPONSE_BYTES = 2L * 1024L * 1024L
        private const val MIN_FREE_SPACE_BYTES = 15L * 1024L * 1024L
        private const val STORAGE_SAFETY_MARGIN_BYTES = 4L * 1024L * 1024L
        private const val MAX_REDIRECTS = 5
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val PROGRESS_STEP_BYTES = 32L * 1024L
        private const val MAX_PART_META_BYTES = 8L * 1024L
        private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+)$""", RegexOption.IGNORE_CASE)
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost")
        val DEFAULT_ALLOWED_HOSTS: Set<String> = setOf(
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
    }
}

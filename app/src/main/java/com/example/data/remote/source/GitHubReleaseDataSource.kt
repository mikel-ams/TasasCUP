package com.example.data.remote.source

import com.example.data.repository.UpdateDigestUtils
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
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
    val contentType: String = ""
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

        // Política fail-closed (CEO-003): exigir siempre update-manifest.json v1 válido.
        val manifestAssets = dto.assets.filter { asset ->
            asset.name.trim().equals(MANIFEST_FILE_NAME, ignoreCase = true)
        }
        if (manifestAssets.size > 1) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Ambiguous update manifest")
        }
        val manifestAsset = manifestAssets.firstOrNull()
            ?: throw AppUpdateException(
                AppUpdateErrorKind.COMPATIBILITY,
                "Release is missing required $MANIFEST_FILE_NAME"
            )
        val manifestUrl = manifestAsset.browserDownloadUrl.trim()
        if (!isAllowedUrl(manifestUrl)) {
            throw AppUpdateException(
                AppUpdateErrorKind.COMPATIBILITY,
                "Manifest download URL is not allowed"
            )
        }
        val manifest = fetchManifestStrict(manifestUrl)
        val matchingAsset = dto.assets.singleOrNull { asset ->
            asset.name.trim() == manifest.apkName &&
                asset.browserDownloadUrl.trim() == manifest.apkUrl &&
                asset.size == manifest.apkSizeBytes
        }
        if (matchingAsset == null) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Manifest APK does not match published asset")
        }

        buildReleaseInfo(dto = dto, manifest = manifest, expectedChannel = expectedChannel)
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
        if (manifest != null && manifest.channel != expectedChannel) {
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
            if (manifestSemVer != version) {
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

    suspend fun downloadApk(
        asset: GitHubApkAsset,
        targetFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ) = withContext(ioDispatcher) {
        if (!isAllowedUrl(asset.downloadUrl)) {
            throw AppUpdateException(AppUpdateErrorKind.COMPATIBILITY, "Disallowed download URL or scheme")
        }
        if (asset.sizeBytes > maxDownloadBytes) {
            throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "APK exceeds maximum allowed download size")
        }

        executeValidatedGet(
            url = asset.downloadUrl,
            accept = "application/octet-stream",
            extraHeaders = emptyMap(),
            maxBytes = maxDownloadBytes
        ) { response ->
            if (!response.isSuccessful) {
                throw AppUpdateException(AppUpdateErrorKind.NETWORK, "APK download HTTP ${response.code}")
            }
            val body = response.body
                ?: throw AppUpdateException(AppUpdateErrorKind.NETWORK, "Empty APK download body")
            val contentLength = body.contentLength().takeIf { it > 0L }
                ?: asset.sizeBytes.takeIf { it > 0L }
            if (contentLength != null && contentLength > maxDownloadBytes) {
                throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Response exceeds maximum APK size")
            }

            withContext(ioDispatcher) {
                val parent = targetFile.parentFile ?: throw AppUpdateException(AppUpdateErrorKind.STORAGE, "Missing target dir")
                parent.mkdirs()
                val requiredSpace = (contentLength ?: MIN_FREE_SPACE_BYTES) + STORAGE_SAFETY_MARGIN_BYTES
                if (parent.usableSpace > 0L && parent.usableSpace < requiredSpace) {
                    throw AppUpdateException(AppUpdateErrorKind.STORAGE, "Insufficient storage for APK download")
                }
                val tempFile = File(parent, "${targetFile.name}.part")
                try {
                    body.byteStream().use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var downloaded = 0L
                            var lastReportBytes = 0L
                            onProgress(0L, contentLength)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                downloaded += read
                                if (downloaded > maxDownloadBytes) {
                                    throw AppUpdateException(AppUpdateErrorKind.INTEGRITY, "Downloaded bytes exceeded limit")
                                }
                                output.write(buffer, 0, read)
                                if (downloaded - lastReportBytes >= PROGRESS_STEP_BYTES) {
                                    lastReportBytes = downloaded
                                    onProgress(downloaded, contentLength)
                                }
                            }
                            output.flush()
                            onProgress(downloaded, contentLength)
                        }
                    }
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                } catch (ce: CancellationException) {
                    tempFile.delete()
                    throw ce
                } catch (t: Throwable) {
                    tempFile.delete()
                    throw t
                }
            }
        }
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

    internal fun isAllowedUrl(url: String): Boolean {
        val parsed: HttpUrl = url.toHttpUrlOrNull() ?: return false
        val schemeOk = if (requireHttps) {
            parsed.scheme == "https"
        } else {
            parsed.scheme == "https" || (parsed.scheme == "http" && parsed.host in LOOPBACK_HOSTS)
        }
        if (!schemeOk) return false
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
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost")
        val DEFAULT_ALLOWED_HOSTS: Set<String> = setOf(
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
    }
}

package com.example.data.remote.source

import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        baseApiUrl = DEFAULT_GITHUB_API_URL,
        ioDispatcher = Dispatchers.IO
    )

    suspend fun fetchLatestRelease(): GitHubReleaseInfo {
        val url = "${baseApiUrl.trimEnd('/')}/repos/$REPO_SLUG/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "elCAMBIO-Android")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .get()
            .build()

        val bodyText = okHttpClient.newCall(request).awaitResponse().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub API HTTP ${response.code}")
            }
            response.body?.string() ?: throw IOException("Empty GitHub release response")
        }

        return parseReleaseJson(bodyText)
    }

    internal fun parseReleaseJson(rawJson: String): GitHubReleaseInfo {
        val dto = json.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
        if (dto.draft || dto.prerelease) {
            throw IllegalStateException("Release is draft or prerelease")
        }
        val tagName = dto.tagName.trim()
        val version = SemVer.parse(tagName)
            ?: throw IllegalStateException("Invalid release tag version: $tagName")

        val validHtmlUrl = dto.htmlUrl.trim().takeIf(::isSafeHttpUrl)
            ?: "$RELEASES_PAGE_URL/tag/$tagName"

        val apkCandidates = dto.assets.filter { asset ->
            asset.name.trim().endsWith(".apk", ignoreCase = true) &&
                isSafeHttpUrl(asset.browserDownloadUrl.trim())
        }
        val selectedAssetDto = apkCandidates.firstOrNull { asset ->
            asset.name.contains("release", ignoreCase = true) ||
                asset.contentType.equals(APK_MIME_TYPE, ignoreCase = true)
        } ?: apkCandidates.firstOrNull()

        val apkAsset = selectedAssetDto?.let { asset ->
            GitHubApkAsset(
                name = asset.name.trim(),
                downloadUrl = asset.browserDownloadUrl.trim(),
                sizeBytes = asset.size.coerceAtLeast(0L)
            )
        }

        return GitHubReleaseInfo(
            tagName = tagName,
            version = version,
            name = dto.name.trim().ifEmpty { tagName },
            body = dto.body.trim(),
            htmlUrl = validHtmlUrl,
            publishedAt = dto.publishedAt?.trim()?.takeIf { it.isNotEmpty() },
            apkAsset = apkAsset
        )
    }

    suspend fun downloadApk(
        asset: GitHubApkAsset,
        targetFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ) {
        if (!isSafeHttpUrl(asset.downloadUrl)) {
            throw IllegalArgumentException("Unsupported download URL scheme")
        }
        val request = Request.Builder()
            .url(asset.downloadUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "elCAMBIO-Android")
            .get()
            .build()

        okHttpClient.newCall(request).awaitResponse().use { response ->
            if (!response.isSuccessful) {
                throw IOException("APK download HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty APK download body")
            val contentLength = body.contentLength().takeIf { it > 0L }
                ?: asset.sizeBytes.takeIf { it > 0L }

            withContext(ioDispatcher) {
                targetFile.parentFile?.mkdirs()
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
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
                                output.write(buffer, 0, read)
                                downloaded += read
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

    private fun isSafeHttpUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.scheme == "https" || parsed.scheme == "http"
    }

    companion object {
        const val REPO_OWNER = "mikel-ams"
        const val REPO_NAME = "TasasCUP"
        const val REPO_SLUG = "$REPO_OWNER/$REPO_NAME"
        const val DEFAULT_GITHUB_API_URL = "https://api.github.com"
        const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val PROGRESS_STEP_BYTES = 32L * 1024L
    }
}

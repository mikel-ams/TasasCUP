package com.example

import com.example.data.remote.source.AppUpdateException
import com.example.data.remote.source.GitHubAssetDto
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.remote.source.GitHubReleaseDto
import com.example.domain.model.ReleaseVersion
import com.example.domain.model.UpdateChannel
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class ApkOnlyReleaseContractTest {
    private val source = GitHubReleaseDataSource(OkHttpClient(), Json { ignoreUnknownKeys = true })
    private fun release(version: String = "1.2.0", build: Int = 12, preliminary: Boolean = false): GitHubReleaseDto {
        val apk = "elCAMBIO_${version}_${build}.apk"
        return GitHubReleaseDto(tagName = "v$version", name = "elCAMBIO $version — Build $build",
            prerelease = preliminary, assets = listOf(GitHubAssetDto(name = apk,
                browserDownloadUrl = "https://github.com/mikel-ams/TasasCUP/releases/download/v$version/$apk",
                size = 12345, digest = "sha256:" + "a".repeat(64))))
    }

    private fun rejects(block: () -> Unit) {
        try { block(); fail("Expected rejection") } catch (_: AppUpdateException) {}
    }

    @Test fun acceptsSingleApkAndOptionalDigest() {
        val dto = release()
        val result = source.apkOnlyRelease(dto, UpdateChannel.STABLE)
        assertEquals(12L, result.versionCode!!)
        assertEquals("a".repeat(64), result.apkAsset?.sha256)
        assertNull(result.manifest)
        assertNull(source.apkOnlyRelease(dto.copy(assets = listOf(dto.assets[0].copy(digest = null))),
            UpdateChannel.STABLE).apkAsset?.sha256)
    }

    @Test fun rejectsAmbiguousForeignAndMalformedAssets() {
        val dto = release()
        val asset = dto.assets.single()
        rejects { source.apkOnlyRelease(dto.copy(assets = listOf(asset, asset)), UpdateChannel.STABLE) }
        rejects { source.apkOnlyRelease(dto.copy(assets = listOf(asset.copy(browserDownloadUrl = asset.browserDownloadUrl.replace("mikel-ams", "other")))), UpdateChannel.STABLE) }
        rejects { source.apkOnlyRelease(dto.copy(assets = listOf(asset.copy(digest = "md5:abcd"))), UpdateChannel.STABLE) }
        rejects { source.apkOnlyRelease(dto.copy(name = "elCAMBIO 1.2.0 — Build 13"), UpdateChannel.STABLE) }
        rejects { source.apkOnlyRelease(dto.copy(draft = true), UpdateChannel.BETA) }
    }

    @Test fun channelsAndSemVerPrecedence() {
        val beta = release("1.2.0-beta.12", preliminary = true)
        rejects { source.apkOnlyRelease(beta, UpdateChannel.STABLE) }
        assertEquals(UpdateChannel.BETA, source.apkOnlyRelease(beta, UpdateChannel.BETA).channel)
        assertEquals(UpdateChannel.STABLE, source.apkOnlyRelease(release(), UpdateChannel.BETA).channel)
        rejects { source.apkOnlyRelease(release("1.2.0-dev.1", preliminary = true), UpdateChannel.BETA) }
        rejects { source.apkOnlyRelease(beta.copy(prerelease = false), UpdateChannel.BETA) }
        assertTrue(ReleaseVersion.parse("1.2.0-beta.12")!! > ReleaseVersion.parse("1.2.0-beta.2")!!)
        assertTrue(ReleaseVersion.parse("1.2.0")!! > ReleaseVersion.parse("1.2.0-rc.1")!!)
    }
}

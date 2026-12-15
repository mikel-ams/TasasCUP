package com.example.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ApkShareHelper {
    private const val SHARED_APK_DIR = "shared_apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    suspend fun prepareApkFile(context: Context): File? = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = context.applicationInfo.publicSourceDir
                ?: context.applicationInfo.sourceDir
                ?: return@withContext null
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists() || !sourceFile.isFile) return@withContext null

            val targetDir = File(context.cacheDir, SHARED_APK_DIR).apply { mkdirs() }
            val safeVersion = BuildConfig.VERSION_NAME.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(targetDir, "TasasCUP-v$safeVersion.apk")

            if (!targetFile.exists() || targetFile.length() != sourceFile.length()) {
                sourceFile.inputStream().use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            targetFile
        }.getOrNull()
    }

    fun uriForApkFile(context: Context, apkFile: File): Uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

    fun buildShareApkIntent(context: Context, apkFile: File): Intent {
        val uri = uriForApkFile(context, apkFile)
        val appName = context.getString(R.string.app_name)
        return Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$appName v${BuildConfig.VERSION_NAME}")
            clipData = ClipData.newRawUri("$appName APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun shareAppApk(
        context: Context,
        chooserTitle: String,
        fallbackMessage: String,
        errorMessage: String
    ) {
        val apkFile = prepareApkFile(context)
        if (apkFile != null) {
            val shareIntent = runCatching { buildShareApkIntent(context, apkFile) }.getOrNull()
            if (shareIntent != null) {
                try {
                    val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(chooser)
                    return
                } catch (_: ActivityNotFoundException) {
                    // Fallback abajo
                } catch (_: Exception) {
                    // Fallback abajo
                }
            }
        }

        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
        val textIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, fallbackMessage)
        }
        runCatching {
            context.startActivity(Intent.createChooser(textIntent, chooserTitle))
        }
    }
}

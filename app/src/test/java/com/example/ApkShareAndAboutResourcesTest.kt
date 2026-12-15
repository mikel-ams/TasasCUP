package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.util.ApkShareHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkShareAndAboutResourcesTest {

    @Test
    fun `prepareApkFile and buildShareApkIntent use FileProvider and package mime type`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSourceApk = File(context.cacheDir, "fake_base.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02))
        }
        context.applicationInfo.publicSourceDir = fakeSourceApk.absolutePath
        context.applicationInfo.sourceDir = fakeSourceApk.absolutePath

        val prepared = ApkShareHelper.prepareApkFile(context)
        assertNotNull(prepared)
        assertTrue(prepared!!.exists())
        assertTrue(prepared.name.startsWith("TasasCUP-v"))
        assertTrue(prepared.name.endsWith(".apk"))
        assertEquals(fakeSourceApk.length(), prepared.length())

        val shareIntent = ApkShareHelper.buildShareApkIntent(context, prepared)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("application/vnd.android.package-archive", shareIntent.type)
        assertTrue((shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val uri = shareIntent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertTrue(uri.toString().contains(".fileprovider/shared_apk/"))
    }

    @Test
    fun `about other apps strings and bundled drawables and fonts resolve`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Otras apps", context.getString(R.string.about_other_apps_toggle))
        assertEquals("MegasCU", context.getString(R.string.about_app_megascu_title))
        assertEquals("NautaGo", context.getString(R.string.about_app_nautago_title))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_app_megascu, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_app_nautago, null))
        assertNotNull(context.resources.getFont(R.font.fredoka))
        assertNotNull(context.resources.getFont(R.font.nunito))
    }
}

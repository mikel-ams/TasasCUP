package com.example

import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.source.readBodyBounded
import com.example.util.ExternalUrlHelper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okhttp3.MediaType
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SecurityAuditHardeningTest {

    @Test
    fun `extractWidgetIframeUrl permite solo HTTPS en bc_gob_cu`() {
        assertEquals(
            "https://www.bc.gob.cu/widget/tasas",
            BccRatesParser.extractWidgetIframeUrl("""<iframe src="/widget/tasas"></iframe>""")
        )
        assertEquals(
            "https://api.bc.gob.cu/widget/tasas",
            BccRatesParser.extractWidgetIframeUrl("""<iframe src="https://api.bc.gob.cu/widget/tasas"></iframe>""")
        )
        assertEquals(
            "https://www.bc.gob.cu/widget/tasas",
            BccRatesParser.extractWidgetIframeUrl("""<iframe src="//www.bc.gob.cu/widget/tasas"></iframe>""")
        )
        assertEquals(
            "https://www.bc.gob.cu/tasas-widget",
            BccRatesParser.extractWidgetIframeUrl("""<iframe src="tasas-widget"></iframe>""")
        )
    }

    @Test
    fun `extractWidgetIframeUrl rechaza HTTP y dominios no autorizados`() {
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="http://www.bc.gob.cu/widget/tasas"></iframe>"""))
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="https://evil.example/tasas"></iframe>"""))
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="https://bc.gob.cu.evil.example/tasas"></iframe>"""))
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="https://www.bc.gob.cu@evil.example/tasas"></iframe>"""))
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="javascript:alert(1)//tasas"></iframe>"""))
        assertNull(BccRatesParser.extractWidgetIframeUrl("""<iframe src="file:///etc/passwd?tasas"></iframe>"""))
    }

    @Test
    fun `isSafeHttpsUrl acepta HTTPS valido y bloquea esquemas inseguros`() {
        assertTrue(ExternalUrlHelper.isSafeHttpsUrl("https://github.com/mikel-ams/TasasCUP"))
        assertTrue(ExternalUrlHelper.isSafeHttpsUrl("https://www.bc.gob.cu/tasas-de-cambio"))

        assertFalse(ExternalUrlHelper.isSafeHttpsUrl(""))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("http://github.com/mikel-ams/TasasCUP"))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("file:///data/data/com.ams.elcambio/databases"))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("content://com.ams.elcambio.fileprovider/shared_apk/app.apk"))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("https://user:pass@github.com/repo"))
        assertFalse(ExternalUrlHelper.isSafeHttpsUrl("https://github.com/repo\nX-Injected: 1"))
    }

    @Test
    fun `readBodyBounded devuelve cuerpo dentro del limite`() {
        val response = buildResponse("hola mundo".toResponseBody("text/plain".toMediaType()))
        assertEquals("hola mundo", readBodyBounded(response, maxBytes = 64L))
    }

    @Test(expected = IOException::class)
    fun `readBodyBounded rechaza Content-Length superior al limite`() {
        val payload = "a".repeat(128)
        val response = buildResponse(payload.toResponseBody("text/plain".toMediaType()))
        readBodyBounded(response, maxBytes = 64L)
    }

    @Test(expected = IOException::class)
    fun `readBodyBounded rechaza flujo chunked superior al limite`() {
        val chunkedBody = object : ResponseBody() {
            private val data = "b".repeat(128).toByteArray(Charsets.UTF_8)
            override fun contentType(): MediaType = "text/plain".toMediaType()
            override fun contentLength(): Long = -1L
            override fun source(): BufferedSource = Buffer().write(data)
        }
        val response = buildResponse(chunkedBody)
        readBodyBounded(response, maxBytes = 64L)
    }

    private fun buildResponse(body: ResponseBody): Response =
        Response.Builder()
            .request(Request.Builder().url("https://www.bc.gob.cu/tasas-de-cambio").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body)
            .build()
}

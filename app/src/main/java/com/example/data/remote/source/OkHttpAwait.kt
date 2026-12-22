package com.example.data.remote.source

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.Charset
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal const val MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

internal const val DEFAULT_MAX_TEXT_RESPONSE_BYTES: Long = 5L * 1024L * 1024L

/**
 * Lee el cuerpo de una respuesta HTTP aplicando un límite estricto en bytes
 * para evitar consumo excesivo de memoria ante respuestas corruptas o maliciosas.
 */
internal fun readBodyBounded(
    response: Response,
    maxBytes: Long = DEFAULT_MAX_TEXT_RESPONSE_BYTES
): String {
    val body = response.body ?: return ""
    val declaredLength = body.contentLength()
    if (declaredLength > maxBytes) {
        throw IOException("Respuesta HTTP excede el límite permitido ($declaredLength bytes)")
    }
    val charset: Charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var totalRead = 0L
    body.byteStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            totalRead += read
            if (totalRead > maxBytes) {
                throw IOException("Respuesta HTTP excede el límite permitido ($maxBytes bytes)")
            }
            output.write(buffer, 0, read)
        }
    }
    return String(output.toByteArray(), charset)
}

/**
 * Ejecuta una llamada de OkHttp respetando cancelación cooperativa de coroutines:
 * si la coroutine se cancela, cancela inmediatamente la llamada de red y propaga
 * [kotlinx.coroutines.CancellationException].
 */
internal suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        runCatching { cancel() }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) {
                cont.resumeWithException(e)
            }
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) {
                cont.resume(response) {
                    runCatching { response.close() }
                }
            } else {
                runCatching { response.close() }
            }
        }
    })
}

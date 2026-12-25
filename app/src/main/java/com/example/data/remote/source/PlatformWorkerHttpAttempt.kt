package com.example.data.remote.source

import android.content.Context
import android.net.http.HttpEngine
import android.net.http.HttpException
import android.net.http.NetworkException
import android.net.http.UrlRequest
import android.net.http.UrlResponseInfo
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Kept in a separate class so Android 26–33 never need to load platform HTTP symbols. */
@RequiresApi(34)
internal class PlatformWorkerHttpAttempt(context: Context) : WorkerHttpAttempt {
    private val engine = HttpEngine.Builder(context)
        .setEnableQuic(true)
        .addQuicHint(WorkerTransport.WORKER_HOST, 443, 443)
        .build()
    private val executor = Executors.newSingleThreadExecutor()

    override suspend fun get(url: String, forceRefresh: Boolean): WorkerHttpReply =
        withTimeoutOrNull(12_000L) { execute(url, forceRefresh) }
            ?: throw SocketTimeoutException("HttpEngine deadline")

    private suspend fun execute(url: String, forceRefresh: Boolean): WorkerHttpReply =
        suspendCancellableCoroutine { continuation ->
            val out = ByteArrayOutputStream()
            val scratch = ByteArray(8192)
            val callback = object : UrlRequest.Callback {
                override fun onRedirectReceived(request: UrlRequest, info: UrlResponseInfo, newLocationUrl: String) {
                    if (continuation.isActive) continuation.resumeWithException(ProtocolException("Worker redirect"))
                    request.cancel()
                }

                override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
                    request.read(ByteBuffer.allocateDirect(8192))
                }

                override fun onReadCompleted(request: UrlRequest, info: UrlResponseInfo, byteBuffer: ByteBuffer) {
                    byteBuffer.flip()
                    if (out.size().toLong() + byteBuffer.remaining() > TasasCupApiDataSource.MAX_JSON_RESPONSE_BYTES) {
                        if (continuation.isActive) continuation.resumeWithException(WorkerResponseLimitException())
                        request.cancel()
                        return
                    }
                    val count = byteBuffer.remaining()
                    byteBuffer.get(scratch, 0, count)
                    out.write(scratch, 0, count)
                    byteBuffer.clear()
                    request.read(byteBuffer)
                }

                override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
                    val retryAfter = info.headers.asMap.entries
                        .firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
                        ?.value?.firstOrNull()
                    if (continuation.isActive) continuation.resume(
                        WorkerHttpReply(info.httpStatusCode, retryAfter,
                            out.toString(Charsets.UTF_8.name()), info.negotiatedProtocol)
                    )
                }

                override fun onFailed(request: UrlRequest, info: UrlResponseInfo?, error: HttpException) {
                    val failure = if (error is NetworkException) {
                        when (error.errorCode) {
                            NetworkException.ERROR_HOSTNAME_NOT_RESOLVED -> UnknownHostException("HttpEngine DNS")
                            NetworkException.ERROR_TIMED_OUT, NetworkException.ERROR_CONNECTION_TIMED_OUT ->
                                SocketTimeoutException("HttpEngine timeout")
                            else -> IOException("HttpEngine network error", error)
                        }
                    } else IOException("HttpEngine request failed", error)
                    if (error is NetworkException) WorkerNetworkDiagnostics.record("HttpEngine code=${error.errorCode}")
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }

                override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                    if (continuation.isActive) continuation.resumeWithException(IOException("HttpEngine canceled"))
                }
            }
            val request = engine.newUrlRequestBuilder(url, executor, callback)
                .setHttpMethod("GET")
                .addHeader("Accept", "application/json")
                .addHeader("User-Agent", MOBILE_USER_AGENT)
                .apply { if (forceRefresh) setCacheDisabled(true) }
                .build()
            continuation.invokeOnCancellation { request.cancel() }
            if (continuation.isActive) request.start()
        }
}

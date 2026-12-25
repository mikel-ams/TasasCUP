package com.example.data.remote.source

import android.content.Context
import android.os.Build
import android.os.ext.SdkExtensions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.InetAddress
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.ProtocolException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

internal data class WorkerHttpReply(
    val code: Int,
    val retryAfter: String?,
    val body: String,
    val protocol: String
)

internal fun interface WorkerHttpAttempt {
    suspend fun get(url: String, forceRefresh: Boolean): WorkerHttpReply
}

/** Only transport exceptions trigger another engine. HTTP responses keep existing semantics. */
internal class WorkerTransport(private val attempts: List<Pair<String, WorkerHttpAttempt>>) {
    @Volatile private var lastHealthy: Pair<String, Long>? = null

    suspend fun get(url: String, forceRefresh: Boolean): WorkerHttpReply {
        val endpoint = url.toHttpUrl()
        require(endpoint.isHttps && endpoint.host == WORKER_HOST && endpoint.port == 443 &&
            endpoint.username.isEmpty() && endpoint.password.isEmpty())
        var last: IOException? = null
        // Short process-local preference; expires after 60s or a transport failure.
        val preferred = lastHealthy?.takeIf { System.nanoTime() - it.second < TimeUnit.SECONDS.toNanos(60) }?.first
        val ordered = attempts.sortedBy { if (it.first == preferred) 0 else 1 }
        for ((name, attempt) in ordered) {
            currentCoroutineContext().ensureActive()
            val started = System.nanoTime()
            try {
                val reply = attempt.get(url, forceRefresh)
                val protocol = reply.protocol.takeIf { it.matches(Regex("[a-zA-Z0-9./+_-]{1,32}")) } ?: "unknown"
                WorkerNetworkDiagnostics.record("${endpoint.encodedPath} $name HTTP=${reply.code} protocol=$protocol ms=${elapsed(started)}")
                if (reply.code in 200..299) lastHealthy = name to System.nanoTime()
                return reply
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                val kind = when (e) {
                    is UnknownHostException -> "DNS"
                    is SocketTimeoutException -> "TIMEOUT"
                    is ConnectException -> "CONNECT"
                    is SSLException -> "TLS"
                    is ProtocolException -> "PROTOCOL"
                    is WorkerResponseLimitException -> "BODY_LIMIT"
                    else -> "IO:${e.javaClass.simpleName}"
                }
                WorkerNetworkDiagnostics.record("${endpoint.encodedPath} $name $kind ms=${elapsed(started)}")
                // Never retry certificate/hostname failures, redirects or oversized responses.
                if (e is SSLPeerUnverifiedException || e is SSLException ||
                    e is ProtocolException || e is WorkerResponseLimitException) throw e
                if (lastHealthy?.first == name) lastHealthy = null
                last = e
            }
        }
        throw last ?: IOException("No Worker transport available")
    }

    companion object {
        const val WORKER_HOST = "tasascup-api.appmovilhabana.workers.dev"
        private fun elapsed(started: Long) = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)

        fun create(context: Context, shared: OkHttpClient): WorkerTransport {
            val bounded = shared.newBuilder()
                .followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .eventListenerFactory { object : EventListener() {
                    private fun step(call: Call, event: String) =
                        WorkerNetworkDiagnostics.record("${call.request().url.encodedPath} $event")
                    override fun dnsStart(call: Call, domainName: String) = step(call, "DNS_START")
                    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) =
                        step(call, "DNS_OK")
                    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) =
                        step(call, "TCP_START")
                    override fun secureConnectStart(call: Call) = step(call, "TLS_START")
                    override fun secureConnectEnd(call: Call, handshake: Handshake?) = step(call, "TLS_OK")
                } }
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .build()
            val http1 = bounded.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).build()
            val attempts = mutableListOf<Pair<String, WorkerHttpAttempt>>()
            if (Build.VERSION.SDK_INT >= 34 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 7) {
                try {
                    attempts += "HttpEngine" to PlatformWorkerHttpAttempt(context.applicationContext)
                } catch (_: LinkageError) {
                    WorkerNetworkDiagnostics.record("HttpEngine unavailable")
                } catch (_: RuntimeException) {
                    WorkerNetworkDiagnostics.record("HttpEngine unavailable")
                }
            }
            attempts += "OkHttp" to okhttpAttempt(bounded)
            attempts += "HTTP1" to okhttpAttempt(http1)
            return WorkerTransport(attempts)
        }

        private fun okhttpAttempt(client: OkHttpClient) = WorkerHttpAttempt { url, force ->
            val request = Request.Builder().url(url)
                .header("Accept", "application/json").header("User-Agent", MOBILE_USER_AGENT)
                .apply { if (force) cacheControl(CacheControl.FORCE_NETWORK) }.build()
            client.newCall(request).awaitResponse().use { response ->
                val body = try {
                    readBodyBounded(response, TasasCupApiDataSource.MAX_JSON_RESPONSE_BYTES)
                } catch (e: IOException) {
                    if (e.message?.startsWith("Respuesta HTTP excede") == true) throw WorkerResponseLimitException()
                    throw e
                }
                if (response.code in 300..399 && response.code != 304) throw ProtocolException("Worker redirect")
                WorkerHttpReply(response.code, response.header("Retry-After"), body, response.protocol.toString())
            }
        }
    }
}

internal class WorkerResponseLimitException : IOException("Worker response exceeds limit")

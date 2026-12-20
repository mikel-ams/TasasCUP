package com.example

import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.remote.source.WorkerApiException
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import com.example.domain.model.ParseException
import com.example.util.HavanaTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class TasasCupApiDataSourceTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val fixedClock = { ZonedDateTime.of(2026, 12, 18, 12, 30, 0, 0, HavanaTime.ZONE_ID) }

    private fun ratesFixture(): String = """
        {
          "success": true,
          "version": "1.3.0",
          "source": "elTOQUE",
          "status": "ok",
          "lastSuccessfulFetch": "2026-12-18T17:10:00.000Z",
          "lastAttempt": "2026-12-18T17:10:00.000Z",
          "lastError": null,
          "ageSeconds": 120,
          "stale": false,
          "refreshInterval": 1200,
          "staleAfter": 2700,
          "base": "CUP",
          "unit": "CUP por 1 unidad",
          "rates": {
            "USD": 970.0,
            "EUR": 1020.0,
            "ZELLE": 993.86
          },
          "details": [
            {"moneda": "USD", "nombre": "Dólar estadounidense", "tipo": "efectivo", "valor": 970.0, "calculo": "mediana"},
            {"moneda": "EUR", "nombre": "Euro", "tipo": "efectivo", "valor": 1020.0, "calculo": "mediana"},
            {"moneda": "ZELLE", "nombre": "Zelle", "tipo": "digital", "valor": 993.86, "calculo": "ema"}
          ],
          "provider": {
            "fecha": "2026-12-18",
            "hora": "12:00:00",
            "zona_horaria": "America/Havana",
            "ventana": {"desde": "2026-12-17 12:00:00", "hasta": "2026-12-18 12:00:00"},
            "minimo_ofertas": null
          }
        }
    """.trimIndent()

    private fun historyFixture(): String = """
        {
          "success": true,
          "status": "ok",
          "stale": false,
          "days": 90,
          "availableDays": 3,
          "lastProviderSync": "2026-12-18T17:10:00.000Z",
          "lastDailySnapshot": "2026-12-18",
          "currencies": [
            {
              "moneda": "USD",
              "nombre": "Dólar estadounidense",
              "tipo": "efectivo",
              "dias": [
                {"fecha": "2026-12-16", "valor": 965.0, "calculo": "mediana", "mediana": 965.0},
                {"fecha": "2026-12-17", "valor": 970.0, "calculo": "mediana", "mediana": 970.0},
                {"fecha": "2026-12-18", "valor": 970.0, "calculo": "mediana"}
              ]
            },
            {
              "moneda": "EUR",
              "nombre": "Euro",
              "tipo": "efectivo",
              "dias": [
                {"fecha": "2026-12-17", "valor": 1010.0, "calculo": "mediana", "mediana": 1010.0},
                {"fecha": "2026-12-18", "valor": 1020.0, "calculo": "mediana"}
              ]
            },
            {
              "moneda": "ZELLE",
              "nombre": "Zelle",
              "tipo": "digital",
              "dias": [
                {"fecha": "2026-12-18", "valor": 993.86, "calculo": "ema"}
              ]
            }
          ]
        }
    """.trimIndent()

    private fun formalFixture(): String = """
        {
          "fecha_consulta": "2026-12-18",
          "instituciones": [
            {
              "nombre": "BPA",
              "modalidad": "efectivo",
              "fecha": "2026-12-18",
              "tasas": {
                "USD": {"compra": 110.4, "venta": 123.6},
                "EUR": {"compra": 120.0, "venta": 134.0}
              }
            },
            {
              "nombre": "CADECA",
              "modalidad": "aeropuerto",
              "fecha": "2026-12-18",
              "tasas": {
                "USD": {"compra": 109.0, "venta": 123.6},
                "BAD": {"compra": -1.0, "venta": 10.0}
              }
            }
          ]
        }
    """.trimIndent()

    private fun clientWithHandler(handler: (okhttp3.Request) -> Pair<Int, String>): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val (code, body) = handler(chain.request())
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("HTTP $code")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

    @Test
    fun `parses rates and calculates delta24h strictly from previous Havana calendar day`() = runTest {
        val seenHeaders = mutableListOf<String?>()
        val client = clientWithHandler { req ->
            seenHeaders += req.header("Authorization")
            when {
                req.url.encodedPath == "/api/v1/rates" -> 200 to ratesFixture()
                req.url.encodedPath == "/api/v1/history" -> 200 to historyFixture()
                else -> 404 to """{"error":"not found"}"""
            }
        }
        val ds = TasasCupApiDataSource(client, json, clockNow = fixedClock, delayMillis = {})
        val result = ds.fetchRatesAndHistory(includeHistory = true, historyDays = 90)

        assertTrue("No Authorization header must ever be sent", seenHeaders.all { it == null })
        assertEquals(DataSourceType.API, result.snapshot.source)
        assertEquals(ApiDataStatus.OK, result.meta.status)
        assertFalse(result.meta.stale)
        assertEquals(1200, result.meta.refreshIntervalSeconds)
        assertEquals(3, result.meta.availableHistoryDays)
        assertFalse(result.snapshot.isInformalApproximate)

        val byCode = result.snapshot.informal.associateBy { it.code }
        assertEquals(0.0, byCode.getValue("USD").delta24h!!, 0.001)
        assertEquals(10.0, byCode.getValue("EUR").delta24h!!, 0.001)
        assertNull("Single-day currency must expose null delta24h, never 0.0", byCode.getValue("ZELLE").delta24h)
    }

    @Test
    fun `fetchHistory does not invent missing dates and handles partial currencies and omitted mediana`() = runTest {
        val client = clientWithHandler { req ->
            assertEquals("365", req.url.queryParameter("days"))
            200 to historyFixture()
        }
        val ds = TasasCupApiDataSource(client, json, clockNow = fixedClock, delayMillis = {})
        val payload = ds.fetchHistory(days = 365)

        assertEquals(90, payload.requestedDays)
        assertEquals(3, payload.availableDays)
        assertEquals(LocalDate.of(2026, 12, 18), payload.lastDailySnapshotDate)

        val usdEntries = payload.entries.filter { it.code == "USD" }
        assertEquals(3, usdEntries.size)
        assertNull(usdEntries[0].delta24h)
        assertEquals(5.0, usdEntries[1].delta24h!!, 0.001)
        assertEquals(0.0, usdEntries[2].delta24h!!, 0.001)

        val zelleEntries = payload.entries.filter { it.code == "ZELLE" }
        assertEquals(1, zelleEntries.size)
        assertNull(zelleEntries.single().delta24h)
    }

    @Test
    fun `fetchStatus parses 503 unavailable error body without throwing`() = runTest {
        val client = clientWithHandler {
            503 to """{"success":false,"status":"unavailable","stale":true,"lastError":"upstream_503","refreshInterval":1200}"""
        }
        val ds = TasasCupApiDataSource(client, json, clockNow = fixedClock, delayMillis = {})
        val meta = ds.fetchStatus()
        assertEquals(ApiDataStatus.UNAVAILABLE, meta.status)
        assertTrue(meta.stale)
        assertEquals("upstream_503", meta.lastError)
    }

    @Test
    fun `fetchFormal parses commercial banks and skips invalid negative rates`() = runTest {
        val client = clientWithHandler { 200 to formalFixture() }
        val ds = TasasCupApiDataSource(client, json, clockNow = fixedClock, delayMillis = {})
        val payload = ds.fetchFormal()

        assertEquals(3, payload.rates.size)
        assertTrue(payload.rates.any { it.entity == "BPA (efectivo)" && it.currency == "USD" && it.sell == 123.6 })
        assertTrue(payload.rates.any { it.entity == "CADECA (aeropuerto)" && it.currency == "USD" })
        assertFalse(payload.rates.any { it.currency == "BAD" })
    }

    @Test
    fun `http 429 honors Retry-After and stops after bounded single retry`() = runTest {
        var calls = 0
        val recordedDelays = mutableListOf<Long>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                calls++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "3")
                    .body("""{"error":"rate_limited"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val ds = TasasCupApiDataSource(
            okHttpClient = client,
            json = json,
            clockNow = fixedClock,
            delayMillis = { recordedDelays += it }
        )

        try {
            ds.fetchRatesAndHistory(includeHistory = false)
            fail("Expected WorkerApiException for repeated HTTP 429")
        } catch (ex: WorkerApiException) {
            assertEquals(429, ex.httpCode)
            assertEquals(3L, ex.retryAfterSeconds)
        }
        assertEquals("Must retry exactly once", 2, calls)
        assertEquals(listOf(3_000L), recordedDelays)
    }

    @Test
    fun `http 400 and malformed json raise typed exceptions`() = runTest {
        val client400 = clientWithHandler { 400 to """{"error":"bad_request"}""" }
        val ds400 = TasasCupApiDataSource(client400, json, clockNow = fixedClock, delayMillis = {})
        try {
            ds400.fetchRatesAndHistory(includeHistory = false)
            fail("Expected WorkerApiException")
        } catch (ex: WorkerApiException) {
            assertEquals(400, ex.httpCode)
        }

        val clientBadJson = clientWithHandler { 200 to "{not-valid-json" }
        val dsBadJson = TasasCupApiDataSource(clientBadJson, json, clockNow = fixedClock, delayMillis = {})
        try {
            dsBadJson.fetchRatesAndHistory(includeHistory = false)
            fail("Expected ParseException")
        } catch (_: ParseException) {
            // esperado
        }
    }

    @Test
    fun `cancellation during retry delay propagates CancellationException`() = runTest {
        val delayStarted = CompletableDeferred<Unit>()
        val neverResumes = CompletableDeferred<Unit>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "5")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val ds = TasasCupApiDataSource(
            okHttpClient = client,
            json = json,
            clockNow = fixedClock,
            delayMillis = {
                delayStarted.complete(Unit)
                neverResumes.await()
            }
        )

        val job = async { ds.fetchRatesAndHistory(includeHistory = false) }
        delayStarted.await()
        job.cancel()
        try {
            job.await()
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // esperado
        }
    }
}

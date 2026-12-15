package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.remote.source.ElToqueApiDataSource
import com.example.domain.model.FetchOutcome
import com.example.domain.model.ParseException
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ElToqueApiDataSourceTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val fetchedAt = ZonedDateTime.of(2026, 5, 2, 16, 45, 0, 0, ElToqueWebParser.HAVANA)

    private fun createDataSource(client: OkHttpClient, context: Context, scope: kotlinx.coroutines.CoroutineScope): Pair<ElToqueApiDataSource, TestPrefsHarness> {
        val harness = createTestPrefsHarness(context, scope, "api_test")
        return ElToqueApiDataSource(client, harness.preferencesStore, json) to harness
    }

    @Test
    fun `discards non-finite zero and negative rates and keeps valid ones`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (ds, _) = createDataSource(OkHttpClient(), context, backgroundScope)
        val payload = """
            {
              "tasas": {
                "USD": 365.50,
                "EUR": 0,
                "CAD": -120.0,
                "MLC": "NaN",
                "MXN": "Infinity",
                "ZELLE": "invalido",
                "CLA": null,
                "ECU": "380.25"
              },
              "date": "2026-05-02",
              "hour": 9,
              "minutes": 30,
              "seconds": 0
            }
        """.trimIndent()

        val snapshot = ds.parseApiResponse(payload, fetchedAt)
        val map = snapshot.informal.associateBy { it.code }
        assertEquals(2, map.size)
        assertEquals(365.50, map["USD"]!!.cup, 0.001)
        assertEquals(380.25, map["ECU"]!!.cup, 0.001)
        assertFalse(map.containsKey("EUR"))
        assertFalse(snapshot.isInformalApproximate)
        assertEquals(9, snapshot.informalTimestamp.hour)
        assertEquals(30, snapshot.informalTimestamp.minute)
        assertEquals(fetchedAt, snapshot.fetchedAt)
        assertNotEquals(snapshot.fetchedAt, snapshot.informalTimestamp)
    }

    @Test
    fun `throws clear ParseException when no valid rates remain`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (ds, _) = createDataSource(OkHttpClient(), context, backgroundScope)
        val payload = """
            {
              "tasas": {
                "USD": 0,
                "EUR": -10,
                "CAD": "NaN",
                "MLC": "texto"
              }
            }
        """.trimIndent()

        try {
            ds.parseApiResponse(payload, fetchedAt)
            fail("Expected ParseException when no valid rates remain")
        } catch (ex: ParseException) {
            assertTrue(ex.message.orEmpty().contains("válida", ignoreCase = true))
        }
    }

    @Test
    fun `throws ParseException on incomplete or malformed JSON`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (ds, _) = createDataSource(OkHttpClient(), context, backgroundScope)

        val brokenPayloads = listOf(
            "",
            "not json at all",
            "[]",
            "{}",
            """{"data": {}}""",
            """{"tasas": []}"""
        )

        brokenPayloads.forEach { body ->
            try {
                ds.parseApiResponse(body, fetchedAt)
                fail("Expected ParseException for payload: $body")
            } catch (_: ParseException) {
                // esperado
            }
        }
    }

    @Test
    fun `marks publication timestamp as approximate when API omits publication date`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (ds, _) = createDataSource(OkHttpClient(), context, backgroundScope)
        val payload = """
            {
              "tasas": {
                "USD": 360.0
              }
            }
        """.trimIndent()

        val snapshot = ds.parseApiResponse(payload, fetchedAt)
        assertTrue(snapshot.isInformalApproximate)
        assertTrue(snapshot.informal.first().isApproximateTimestamp)
        assertEquals(fetchedAt, snapshot.fetchedAt)
        assertEquals(fetchedAt, snapshot.informalTimestamp)
    }

    @Test
    fun `parses ISO-8601 published_at separately from fetchedAt`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (ds, _) = createDataSource(OkHttpClient(), context, backgroundScope)
        val payload = """
            {
              "data": {
                "tasas": { "USD": 372.0 },
                "published_at": "2026-05-02T14:00:00Z"
              }
            }
        """.trimIndent()

        val snapshot = ds.parseApiResponse(payload, fetchedAt)
        assertFalse(snapshot.isInformalApproximate)
        assertEquals(10, snapshot.informalTimestamp.withZoneSameInstant(ElToqueWebParser.HAVANA).hour)
        assertEquals(fetchedAt, snapshot.fetchedAt)
    }

    @Test
    fun `http errors never expose api token or authorization header`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secretToken = "eyJhbGciOiJIUzI1NiJ9.SUPER_SECRET_TOKEN_VALUE"
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                assertEquals("Bearer $secretToken", chain.request().header("Authorization"))
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("""{"error":"bad token $secretToken"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val (ds, harness) = createDataSource(client, context, backgroundScope)
        harness.preferencesStore.setElToqueApiKey(secretToken)

        try {
            ds.fetchLatest(forceRefresh = true)
            fail("Expected IOException on HTTP 401")
        } catch (ex: IOException) {
            val msg = ex.message.orEmpty()
            assertFalse("Error message leaked token!", msg.contains(secretToken))
            assertFalse("Error message leaked Authorization!", msg.contains("Authorization", ignoreCase = true))
        }
    }

    @Test
    fun `successful end-to-end API fetch uses secure token store`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val secretToken = "jwt_valid_token_12345"
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                assertEquals("Bearer $secretToken", chain.request().header("Authorization"))
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"tasas":{"USD":370.0},"date":"2026-05-02","hour":8,"minutes":15,"seconds":0}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            })
            .build()

        val (ds, harness) = createDataSource(client, context, backgroundScope)
        harness.preferencesStore.setElToqueApiKey(secretToken)

        val outcome = ds.fetchLatest(forceRefresh = true)
        assertTrue(outcome is FetchOutcome.Success)
        val snap = (outcome as FetchOutcome.Success).snapshot
        assertEquals(370.0, snap.informal.first { it.code == "USD" }.cup, 0.001)
        assertFalse(snap.isInformalApproximate)
    }
}

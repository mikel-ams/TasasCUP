package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.parser.HtmlExtractionUtils
import com.example.data.remote.source.WorkerHttpAttempt
import com.example.data.remote.source.WorkerHttpReply
import com.example.data.remote.source.WorkerNetworkDiagnostics
import com.example.data.remote.source.WorkerTransport
import com.example.util.HavanaTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.net.ssl.SSLPeerUnverifiedException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class R07TransportAndRecoveryTest {
    private val url = "https://tasascup-api.appmovilhabana.workers.dev/api/v1/rates?secret=never-log"
    private val ok = WorkerHttpReply(200, null, "body-not-for-logs", "h3")

    @Test fun `dns and timeout fall through once and healthy transport is remembered`() = runTest {
        WorkerNetworkDiagnostics.clear()
        var calls = 0
        val transport = WorkerTransport(listOf(
            "a" to WorkerHttpAttempt { _, _ -> calls++; throw UnknownHostException("private details") },
            "b" to WorkerHttpAttempt { _, _ -> calls++; throw SocketTimeoutException() },
            "c" to WorkerHttpAttempt { _, _ -> calls++; ok }
        ))
        assertEquals(ok, transport.get(url, true))
        assertEquals(3, calls)
        assertEquals(ok, transport.get(url, true))
        assertEquals(4, calls)
        val report = WorkerNetworkDiagnostics.report()
        assertTrue(report.contains("DNS"))
        assertTrue(report.contains("TIMEOUT"))
        assertTrue(report.contains("protocol=h3"))
        assertFalse(report.contains("never-log"))
        assertFalse(report.contains("body-not-for-logs"))
        assertFalse(report.contains("private details"))
    }

    @Test fun `HTTP status never becomes transport retry`() = runTest {
        val reply = WorkerHttpReply(429, "3", "{}", "h2")
        val transport = WorkerTransport(listOf(
            "a" to WorkerHttpAttempt { _, _ -> reply },
            "b" to WorkerHttpAttempt { _, _ -> error("must not retry an HTTP response") }
        ))
        assertEquals(reply, transport.get(url, false))
    }

    @Test fun `cancellation and certificate failure stop transport fallback`() = runTest {
        for (failure in listOf(CancellationException(), SSLPeerUnverifiedException("private"))) {
            val transport = WorkerTransport(listOf(
                "a" to WorkerHttpAttempt { _, _ -> throw failure },
                "b" to WorkerHttpAttempt { _, _ -> error("must not fallback") }
            ))
            try {
                transport.get(url, true)
                fail("Expected exception")
            } catch (actual: Exception) {
                assertSame(failure, actual)
            }
        }
    }

    @Test fun `unapproved origin never reaches a transport`() = runTest {
        val transport = WorkerTransport(listOf("a" to WorkerHttpAttempt { _, _ -> error("invalid host") }))
        try {
            transport.get("https://example.org/api/v1/rates", true)
            fail("Expected rejection")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun `estimated fallback does not hide recovered precise primary but actual newer rate does`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TasasDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.tasasDao()
            val primary = Instant.parse("2026-12-24T17:20:00Z").toEpochMilli()
            suspend fun insert(source: String, timestamp: Long, fetched: Long, approximate: Boolean) {
                dao.insertFullSnapshot(
                    RateSnapshotEntity(source = source, fetchedAtEpochMillis = fetched,
                        informalTimestampEpochMillis = timestamp, formalTimestampEpochMillis = null,
                        isInformalApproximate = approximate, isFormalApproximate = false),
                    listOf(RateEntryEntity(snapshotId = 0L, code = "USD", name = "USD",
                        cup = 970.0, delta24h = null, timestampEpochMillis = timestamp,
                        source = source, isApproximateTimestamp = approximate)), emptyList()
                )
            }
            insert("cubadivisas", primary + 120_000, primary + 120_000, true)
            assertEquals("cubadivisas", dao.getLatestInformalSnapshotOnce()!!.snapshot.source)
            insert("api", primary, primary + 180_000, false)
            assertEquals("api", dao.getLatestInformalSnapshotOnce()!!.snapshot.source)
            assertEquals(primary, dao.observeLatestInformalSnapshot().first()!!.snapshot.informalTimestampEpochMillis)
            insert("cubadivisas", primary + 240_000, primary + 240_000, false)
            assertEquals("cubadivisas", dao.getLatestInformalSnapshotOnce()!!.snapshot.source)
            insert("cubadivisas", primary + 900_000, primary + 900_000, true)
            assertEquals(primary + 900_000, dao.getLatestInformalSnapshotOnce()!!.snapshot.informalTimestampEpochMillis)
        } finally { db.close() }
    }

    @Test fun `Cuba no fall back and offset dates retain instant`() {
        val instant = Instant.parse("2026-12-24T17:20:00Z")
        assertEquals(ZoneOffset.ofHours(-4), HavanaTime.displayZoneFor(instant).rules.getOffset(instant))
        assertEquals(instant, HavanaTime.localDateTimeToInstant(LocalDateTime.parse("2026-12-24T13:20:00")))
        assertEquals(instant, HtmlExtractionUtils.parseFlexibleDateTime("2026-12-24 13:20:00")!!.first.toInstant())
        assertEquals(instant, HtmlExtractionUtils.parseFlexibleDateTime("2026-12-24T12:20:00-05:00")!!.first.toInstant())
    }
}

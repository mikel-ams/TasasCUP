package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.WorkerNetworkDiagnostics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class R071PerformanceRegressionTest {
    @Test fun boundedLogRetainsLatestEvents() {
        WorkerNetworkDiagnostics.clear()
        try {
            repeat(100) { WorkerNetworkDiagnostics.record("event-$it " + "x".repeat(500)) }
            val lines = WorkerNetworkDiagnostics.report().lines()
            assertEquals(80, lines.size)
            assertTrue(lines.first().contains("event-20 "))
            assertTrue(lines.last().contains("event-99 "))
            assertTrue(lines.all { it.length <= 230 })
        } finally {
            WorkerNetworkDiagnostics.clear()
        }
    }

    @Test fun boundedHistoryPreservesLegacyAliasAndAllHistory() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TasasDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.tasasDao()
            for (ts in listOf(1000L, 2000L, 3000L)) {
                dao.insertFullSnapshot(
                    RateSnapshotEntity(source = "api", fetchedAtEpochMillis = ts,
                        informalTimestampEpochMillis = ts, formalTimestampEpochMillis = null,
                        isInformalApproximate = false, isFormalApproximate = false),
                    listOf(RateEntryEntity(snapshotId = 0, code = "CLÁSICA", name = "Clásica",
                        cup = ts.toDouble(), delta24h = null, timestampEpochMillis = ts,
                        source = "api", isApproximateTimestamp = false)),
                    emptyList()
                )
            }
            assertEquals(listOf(2000L, 3000L),
                dao.observeHistoryForCurrency("CLA", 2000L).first().map { it.timestampEpochMillis })
            assertEquals(3, dao.observeHistoryForCurrency("CLA").first().size)
            assertEquals(1, dao.observeHistoryForCurrencies(listOf("CLA"), 3000L).first().size)
            assertEquals(3000L, dao.getLatestInformalSnapshotOnce()!!.snapshot.informalTimestampEpochMillis)
        } finally {
            db.close()
        }
    }
}

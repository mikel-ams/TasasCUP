package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class SnapshotWithRates(
    @Embedded val snapshot: RateSnapshotEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "snapshotId"
    )
    val informalRates: List<RateEntryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "snapshotId"
    )
    val formalRates: List<BankRateEntity>
)

@Dao
interface TasasDao {
    @Transaction
    @Query(
        "SELECT * FROM rate_snapshots " +
            "WHERE EXISTS (SELECT 1 FROM rate_entries WHERE rate_entries.snapshotId = rate_snapshots.id) " +
            "ORDER BY CASE WHEN source = 'cubadivisas' AND isInformalApproximate = 1 AND EXISTS (" +
            "SELECT 1 FROM rate_snapshots AS p WHERE p.source = 'api' AND p.isInformalApproximate = 0 " +
            "AND p.fetchedAtEpochMillis >= rate_snapshots.fetchedAtEpochMillis " +
            "AND p.informalTimestampEpochMillis >= rate_snapshots.informalTimestampEpochMillis - 600000 " +
            "AND p.informalTimestampEpochMillis <= rate_snapshots.informalTimestampEpochMillis " +
            "AND EXISTS (SELECT 1 FROM rate_entries WHERE snapshotId = p.id)) THEN 1 ELSE 0 END, " +
            "informalTimestampEpochMillis DESC, id DESC LIMIT 1"
    )
    fun observeLatestInformalSnapshot(): Flow<SnapshotWithRates?>

    @Transaction
    @Query(
        "SELECT * FROM rate_snapshots " +
            "WHERE EXISTS (SELECT 1 FROM rate_entries WHERE rate_entries.snapshotId = rate_snapshots.id) " +
            "ORDER BY CASE WHEN source = 'cubadivisas' AND isInformalApproximate = 1 AND EXISTS (" +
            "SELECT 1 FROM rate_snapshots AS p WHERE p.source = 'api' AND p.isInformalApproximate = 0 " +
            "AND p.fetchedAtEpochMillis >= rate_snapshots.fetchedAtEpochMillis " +
            "AND p.informalTimestampEpochMillis >= rate_snapshots.informalTimestampEpochMillis - 600000 " +
            "AND p.informalTimestampEpochMillis <= rate_snapshots.informalTimestampEpochMillis " +
            "AND EXISTS (SELECT 1 FROM rate_entries WHERE snapshotId = p.id)) THEN 1 ELSE 0 END, " +
            "informalTimestampEpochMillis DESC, id DESC LIMIT 1"
    )
    suspend fun getLatestInformalSnapshotOnce(): SnapshotWithRates?

    @Transaction
    @Query(
        "SELECT * FROM rate_snapshots " +
            "WHERE formalTimestampEpochMillis IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM bank_rates WHERE bank_rates.snapshotId = rate_snapshots.id) " +
            "ORDER BY formalTimestampEpochMillis DESC, id DESC LIMIT 1"
    )
    fun observeLatestFormalSnapshot(): Flow<SnapshotWithRates?>

    @Transaction
    @Query(
        "SELECT * FROM rate_snapshots " +
            "WHERE formalTimestampEpochMillis IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM bank_rates WHERE bank_rates.snapshotId = rate_snapshots.id) " +
            "ORDER BY formalTimestampEpochMillis DESC, id DESC LIMIT 1"
    )
    suspend fun getLatestFormalSnapshotOnce(): SnapshotWithRates?

    @Query(
        "SELECT * FROM rate_entries " +
            "WHERE (CASE WHEN UPPER(TRIM(code)) IN ('CLA','CLASICA','CLÁSICA','CLáSICA') THEN 'CLA' ELSE UPPER(TRIM(code)) END) = :code AND timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC, id ASC"
    )
    fun observeHistoryForCurrency(code: String, sinceEpochMillis: Long = Long.MIN_VALUE): Flow<List<RateEntryEntity>>

    @Query(
        "SELECT * FROM rate_entries " +
            "WHERE (CASE WHEN UPPER(TRIM(code)) IN ('CLA','CLASICA','CLÁSICA','CLáSICA') THEN 'CLA' ELSE UPPER(TRIM(code)) END) IN (:codes) AND timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC, id ASC"
    )
    fun observeHistoryForCurrencies(codes: List<String>, sinceEpochMillis: Long = Long.MIN_VALUE): Flow<List<RateEntryEntity>>

    @Query(
        "SELECT * FROM rate_entries " +
            "WHERE timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC"
    )
    fun observeRecentEntries(sinceEpochMillis: Long): Flow<List<RateEntryEntity>>

    @Query(
        "SELECT * FROM rate_entries " +
            "WHERE timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC"
    )
    suspend fun getRecentEntriesOnce(sinceEpochMillis: Long): List<RateEntryEntity>

    @Query("SELECT DISTINCT code FROM rate_entries ORDER BY code ASC")
    fun observeKnownCurrencyCodes(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: RateSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRateEntries(entries: List<RateEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBankRates(rates: List<BankRateEntity>)

    @Query("UPDATE rate_entries SET delta24h = :delta WHERE id = :id AND delta24h IS NULL")
    suspend fun fillMissingDelta(id: Long, delta: Double)

    @Query(
        "UPDATE rate_snapshots SET " +
            "source = :source, " +
            "fetchedAtEpochMillis = :fetchedAtEpochMillis, " +
            "informalTimestampEpochMillis = :informalTimestampEpochMillis, " +
            "isInformalApproximate = :isInformalApproximate " +
            "WHERE id = :snapshotId"
    )
    suspend fun updateInformalSnapshotMetadata(
        snapshotId: Long,
        source: String,
        fetchedAtEpochMillis: Long,
        informalTimestampEpochMillis: Long,
        isInformalApproximate: Boolean
    )

    @Transaction
    suspend fun insertFullSnapshot(
        snapshot: RateSnapshotEntity,
        entries: List<RateEntryEntity>,
        bankRates: List<BankRateEntity>
    ): Long {
        val snapshotId = insertSnapshot(snapshot)
        if (entries.isNotEmpty()) {
            insertRateEntries(entries.map { it.copy(snapshotId = snapshotId) })
        }
        if (bankRates.isNotEmpty()) {
            insertBankRates(bankRates.map { it.copy(snapshotId = snapshotId) })
        }
        return snapshotId
    }

    @Query(
        "SELECT * FROM official_history_points " +
            "WHERE currency = :currency AND segment = :segment AND timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC, id ASC"
    )
    fun observeOfficialHistoryForCurrency(
        currency: String,
        segment: String,
        sinceEpochMillis: Long = Long.MIN_VALUE
    ): Flow<List<OfficialHistoryEntity>>

    @Query(
        "SELECT * FROM official_history_points " +
            "WHERE currency IN (:currencies) AND segment = :segment AND timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC, id ASC"
    )
    fun observeOfficialHistoryForCurrencies(
        currencies: List<String>,
        segment: String,
        sinceEpochMillis: Long = Long.MIN_VALUE
    ): Flow<List<OfficialHistoryEntity>>

    @Query("SELECT DISTINCT currency FROM official_history_points ORDER BY currency ASC")
    fun observeKnownOfficialCurrencies(): Flow<List<String>>

    @Query("SELECT DISTINCT segment FROM official_history_points ORDER BY segment ASC")
    fun observeKnownOfficialSegments(): Flow<List<String>>

    @Query(
        "SELECT * FROM official_history_points " +
            "WHERE timestampEpochMillis >= :sinceEpochMillis " +
            "ORDER BY timestampEpochMillis ASC"
    )
    suspend fun getOfficialHistorySinceOnce(sinceEpochMillis: Long): List<OfficialHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOfficialHistoryPoints(points: List<OfficialHistoryEntity>)
}

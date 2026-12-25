package com.example.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "rate_snapshots",
    indices = [
        Index(value = ["source", "isInformalApproximate", "informalTimestampEpochMillis", "fetchedAtEpochMillis"]),
        Index(value = ["informalTimestampEpochMillis"]),
        Index(value = ["formalTimestampEpochMillis"])
    ]
)
data class RateSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val fetchedAtEpochMillis: Long,
    val informalTimestampEpochMillis: Long,
    val formalTimestampEpochMillis: Long?,
    val isInformalApproximate: Boolean,
    val isFormalApproximate: Boolean
)

@Entity(
    tableName = "rate_entries",
    foreignKeys = [
        ForeignKey(
            entity = RateSnapshotEntity::class,
            parentColumns = ["id"],
            childColumns = ["snapshotId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["snapshotId"]),
        Index(value = ["code", "timestampEpochMillis"]),
        Index(value = ["timestampEpochMillis"])
    ]
)
data class RateEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val snapshotId: Long,
    val code: String,
    val name: String,
    val cup: Double,
    val delta24h: Double?,
    val timestampEpochMillis: Long,
    val source: String,
    val isApproximateTimestamp: Boolean
)

@Entity(
    tableName = "bank_rates",
    foreignKeys = [
        ForeignKey(
            entity = RateSnapshotEntity::class,
            parentColumns = ["id"],
            childColumns = ["snapshotId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["snapshotId"])]
)
data class BankRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val snapshotId: Long,
    val entity: String,
    val currency: String,
    val buy: Double,
    val buyDelta: Double?,
    val sell: Double,
    val sellDelta: Double?,
    val timestampEpochMillis: Long,
    val isApproximateTimestamp: Boolean
)

@Entity(
    tableName = "official_history_points",
    indices = [
        Index(value = ["currency", "segment", "timestampEpochMillis"])
    ]
)
data class OfficialHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val currency: String,
    val segment: String,
    val cup: Double,
    val timestampEpochMillis: Long,
    val source: String
)

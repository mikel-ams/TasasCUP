package com.example

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.example.data.local.prefs.SecureTokenStore
import com.example.data.local.prefs.TokenCipher
import com.example.data.local.prefs.UserPreferencesStore
import com.example.util.HavanaTime
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.remote.source.WorkerFormalPayload
import com.example.data.remote.source.WorkerHistoryPayload
import com.example.data.remote.source.WorkerRatesResult
import com.example.data.remote.source.WorkerSyncMeta
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateEntry
import com.example.domain.model.RatesDataSource
import com.example.domain.model.WebSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.ZonedDateTime
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifrador real AES-GCM 256 en memoria para pruebas JVM/Robolectric (donde AndroidKeyStore
 * no está disponible), garantizando que el token nunca se persista en texto claro.
 */
class AesGcmTestTokenCipher : TokenCipher {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
        init(256)
    }.generateKey()

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "v1:$ivB64:$dataB64"
    }

    override fun decrypt(cipherText: String): String? {
        val parts = cipherText.split(':')
        if (parts.size != 3 || parts[0] != "v1") return null
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[2], Base64.NO_WRAP)
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        }.getOrNull()
    }
}

data class TestPrefsHarness(
    val dataStore: DataStore<Preferences>,
    val secureTokenStore: SecureTokenStore,
    val preferencesStore: UserPreferencesStore,
    val securePrefsName: String
)

fun createTestPrefsHarness(
    context: Context,
    scope: CoroutineScope,
    prefix: String = "test"
): TestPrefsHarness {
    val unique = "${prefix}_${UUID.randomUUID().toString().replace("-", "")}"
    val dsFile = File(context.cacheDir, "datastore/$unique.preferences_pb").apply {
        parentFile?.mkdirs()
    }
    val dataStore = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { dsFile }
    )
    val securePrefsName = "secure_$unique"
    val securePrefs = context.getSharedPreferences(securePrefsName, Context.MODE_PRIVATE)
    val secureTokenStore = SecureTokenStore(securePrefs, AesGcmTestTokenCipher())
    val store = UserPreferencesStore(dataStore)
    return TestPrefsHarness(dataStore, secureTokenStore, store, securePrefsName)
}

class FakeRatesDataSource(
    override val sourceType: DataSourceType,
    private val handler: suspend (forceRefresh: Boolean) -> FetchOutcome
) : RatesDataSource {
    var calls: Int = 0
        private set
    val forceRefreshArgs = mutableListOf<Boolean>()

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome {
        calls++
        forceRefreshArgs += forceRefresh
        return handler(forceRefresh)
    }
}

class FakeTasasCupApiDataSource(
    private val ratesHandler: suspend (includeHistory: Boolean, historyDays: Int, forceRefresh: Boolean) -> WorkerRatesResult,
    private val formalHandler: suspend (forceRefresh: Boolean) -> WorkerFormalPayload = {
        WorkerFormalPayload(rates = emptyList(), timestamp = null, isApproximate = false)
    },
    private val historyHandler: suspend (days: Int, forceRefresh: Boolean) -> WorkerHistoryPayload = { _, _ ->
        throw IOException("history not stubbed")
    },
    private val statusHandler: suspend (forceRefresh: Boolean) -> WorkerSyncMeta = {
        WorkerSyncMeta(
            status = ApiDataStatus.OK,
            stale = false,
            lastError = null,
            lastSuccessfulFetchMillis = null,
            refreshIntervalSeconds = TasasCupApiDataSource.DEFAULT_REFRESH_INTERVAL_SECONDS
        )
    }
) : TasasCupApiDataSource(
    okHttpClient = OkHttpClient(),
    json = Json { ignoreUnknownKeys = true }
) {
    var ratesCalls: Int = 0
        private set
    var formalCalls: Int = 0
        private set
    var historyCalls: Int = 0
        private set
    val forceRefreshArgs = mutableListOf<Boolean>()

    override suspend fun fetchRatesAndHistory(
        includeHistory: Boolean,
        historyDays: Int,
        forceRefresh: Boolean
    ): WorkerRatesResult {
        ratesCalls++
        forceRefreshArgs += forceRefresh
        return ratesHandler(includeHistory, historyDays, forceRefresh)
    }

    override suspend fun fetchFormal(forceRefresh: Boolean): WorkerFormalPayload {
        formalCalls++
        return formalHandler(forceRefresh)
    }

    override suspend fun fetchHistory(days: Int, forceRefresh: Boolean): WorkerHistoryPayload {
        historyCalls++
        return historyHandler(days, forceRefresh)
    }

    override suspend fun fetchStatus(forceRefresh: Boolean): WorkerSyncMeta =
        statusHandler(forceRefresh)
}

fun sampleWorkerResult(
    snapshot: WebSnapshot = sampleSnapshot(),
    status: ApiDataStatus = ApiDataStatus.OK,
    stale: Boolean = false,
    lastError: String? = null,
    lastSuccessfulFetchMillis: Long? = snapshot.fetchedAt.toInstant().toEpochMilli(),
    refreshIntervalSeconds: Int = TasasCupApiDataSource.DEFAULT_REFRESH_INTERVAL_SECONDS,
    historyPayload: WorkerHistoryPayload? = null
): WorkerRatesResult = WorkerRatesResult(
    snapshot = snapshot,
    meta = WorkerSyncMeta(
        status = status,
        stale = stale,
        lastError = lastError,
        lastSuccessfulFetchMillis = lastSuccessfulFetchMillis,
        refreshIntervalSeconds = refreshIntervalSeconds,
        requestedHistoryDays = historyPayload?.requestedDays,
        availableHistoryDays = historyPayload?.availableDays
    ),
    historyPayload = historyPayload
)

fun sampleSnapshot(
    source: DataSourceType = DataSourceType.API,
    timestamp: ZonedDateTime = ZonedDateTime.of(2026, 4, 10, 12, 0, 0, 0, HavanaTime.ZONE_ID),
    usdCup: Double = 360.0,
    usdDelta: Double? = 2.0,
    eurCup: Double = 375.0,
    eurDelta: Double? = -1.0,
    informalOrderReversed: Boolean = false,
    formalRates: List<BankRate> = listOf(
        BankRate("BPA", "USD", 110.40, null, 123.60, null, timestamp)
    ),
    formalTimestamp: ZonedDateTime? = if (formalRates.isNotEmpty()) timestamp else null,
    fetchedAt: ZonedDateTime = timestamp
): WebSnapshot {
    val usd = RateEntry("USD", "Dólar Estadounidense", usdCup, usdDelta, timestamp, source.id)
    val eur = RateEntry("EUR", "Euro", eurCup, eurDelta, timestamp, source.id)
    val informal = if (informalOrderReversed) listOf(eur, usd) else listOf(usd, eur)
    return WebSnapshot(
        informal = informal,
        formal = formalRates,
        informalTimestamp = timestamp,
        formalTimestamp = formalTimestamp,
        source = source,
        fetchedAt = fetchedAt
    )
}

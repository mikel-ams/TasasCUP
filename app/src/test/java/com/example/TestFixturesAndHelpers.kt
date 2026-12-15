package com.example

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.example.data.local.prefs.SecureTokenStore
import com.example.data.local.prefs.TokenCipher
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateEntry
import com.example.domain.model.RatesDataSource
import com.example.domain.model.WebSnapshot
import kotlinx.coroutines.CoroutineScope
import java.io.File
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
    val store = UserPreferencesStore(dataStore, secureTokenStore)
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

fun sampleSnapshot(
    source: DataSourceType = DataSourceType.WEB,
    timestamp: ZonedDateTime = ZonedDateTime.of(2026, 4, 10, 12, 0, 0, 0, ElToqueWebParser.HAVANA),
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

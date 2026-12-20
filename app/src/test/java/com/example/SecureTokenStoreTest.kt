package com.example

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecureTokenStoreTest {

    @Test
    fun `secure token store encrypts and deletes token without exposing plaintext`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val harness = createTestPrefsHarness(context, backgroundScope, "secure_encrypt")
        val rawToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.tasascup_secret"

        harness.secureTokenStore.saveToken(rawToken)
        assertTrue(harness.secureTokenStore.hasToken())
        assertEquals(rawToken, harness.secureTokenStore.readToken())

        val rawPrefs = context.getSharedPreferences(harness.securePrefsName, Context.MODE_PRIVATE)
        val storedCipherText = rawPrefs.getString("encrypted_eltoque_api_token", null)
        assertTrue(!storedCipherText.isNullOrBlank())
        assertNotEquals(rawToken, storedCipherText)
        assertFalse(storedCipherText!!.contains(rawToken))

        harness.secureTokenStore.clearToken()
        assertFalse(harness.secureTokenStore.hasToken())
        assertNull(harness.secureTokenStore.readToken())
    }

    @Test
    fun `preferences store purges legacy plaintext token without losing other preferences`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val harness = createTestPrefsHarness(context, backgroundScope, "secure_migrate")

        harness.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("primary_currency")] = "EUR"
            prefs[intPreferencesKey("sync_interval_minutes")] = 60
            prefs[stringPreferencesKey("theme_mode")] = ThemeMode.DARK.id
            prefs[booleanPreferencesKey("use_dynamic_color")] = false
            prefs[stringPreferencesKey("el_toque_api_key")] = "legacy_plaintext_jwt_token_98765"
        }

        val model = harness.preferencesStore.getPreferencesOnce()
        assertEquals("EUR", model.primaryCurrency)
        assertEquals(60, model.syncIntervalMinutes)
        assertEquals(ThemeMode.DARK, model.themeMode)
        assertFalse(model.useDynamicColor)

        val dsAfter = harness.dataStore.data.first()
        assertNull(dsAfter[stringPreferencesKey("el_toque_api_key")])
    }
}

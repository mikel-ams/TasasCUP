package com.example

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.SyncSourcePreference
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
    fun `persists api token encrypted without exposing plaintext in prefs or ui model`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val harness = createTestPrefsHarness(context, backgroundScope, "secure_encrypt")
        val rawToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.tasascup_secret"

        harness.preferencesStore.setElToqueApiKey(rawToken)

        val prefsModel = harness.preferencesStore.preferencesFlow.first()
        assertTrue(prefsModel.hasApiKey)
        assertEquals(rawToken, harness.preferencesStore.getApiKeySecret())

        // Verificar que el valor persistido en SharedPreferences NO está en texto claro
        val rawPrefs = context.getSharedPreferences(harness.securePrefsName, Context.MODE_PRIVATE)
        val storedCipherText = rawPrefs.getString("encrypted_eltoque_api_token", null)
        assertTrue(!storedCipherText.isNullOrBlank())
        assertNotEquals(rawToken, storedCipherText)
        assertFalse(storedCipherText!!.contains(rawToken))
    }

    @Test
    fun `migrates legacy plaintext token from datastore without losing other preferences`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val harness = createTestPrefsHarness(context, backgroundScope, "secure_migrate")
        val legacyToken = "legacy_plaintext_jwt_token_98765"

        // Simulamos un dispositivo existente con preferencias y clave heredada en DataStore
        harness.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("primary_currency")] = "EUR"
            prefs[intPreferencesKey("sync_interval_minutes")] = 60
            prefs[stringPreferencesKey("theme_mode")] = ThemeMode.DARK.id
            prefs[booleanPreferencesKey("use_dynamic_color")] = false
            prefs[stringPreferencesKey("sync_source_preference")] = SyncSourcePreference.API_KEY.id
            prefs[stringPreferencesKey("el_toque_api_key")] = legacyToken
        }

        val secret = harness.preferencesStore.getApiKeySecret()
        assertEquals(legacyToken, secret)

        // La clave heredada fue eliminada de DataStore
        val dsAfter = harness.dataStore.data.first()
        assertNull(dsAfter[stringPreferencesKey("el_toque_api_key")])

        // El resto de preferencias del usuario permanecen intactas
        val model = harness.preferencesStore.preferencesFlow.first()
        assertTrue(model.hasApiKey)
        assertEquals("EUR", model.primaryCurrency)
        assertEquals(60, model.syncIntervalMinutes)
        assertEquals(ThemeMode.DARK, model.themeMode)
        assertFalse(model.useDynamicColor)
        assertEquals(SyncSourcePreference.API_KEY, model.syncSourcePreference)
    }

    @Test
    fun `deleting api token removes secret and resets hasApiKey`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val harness = createTestPrefsHarness(context, backgroundScope, "secure_delete")

        harness.preferencesStore.setElToqueApiKey("token_to_delete_123")
        assertTrue(harness.preferencesStore.preferencesFlow.first().hasApiKey)

        harness.preferencesStore.clearElToqueApiKey()

        assertFalse(harness.preferencesStore.preferencesFlow.first().hasApiKey)
        assertNull(harness.preferencesStore.getApiKeySecret())
    }
}

package com.example.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interfaz de cifrado para aislar Android Keystore en producción y permitir
 * pruebas deterministas en JVM/Robolectric sin degradar a texto plano.
 */
interface TokenCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String?
}

@Singleton
class AndroidKeyStoreTokenCipher @Inject constructor() : TokenCipher {

    override fun encrypt(plainText: String): String {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$PAYLOAD_VERSION:$ivB64:$dataB64"
    }

    override fun decrypt(cipherText: String): String? {
        val parts = cipherText.split(':')
        if (parts.size != 3 || parts[0] != PAYLOAD_VERSION) return null
        val iv = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return null
        val encrypted = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return null
        val secretKey = getExistingSecretKey() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tasascup_eltoque_api_token_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PAYLOAD_VERSION = "v1"
    }
}

/**
 * Almacenamiento cifrado exclusivo para el token opcional de la API de elTOQUE.
 * Usa un archivo SharedPreferences independiente excluido de copias en la nube y
 * transferencias entre dispositivos en backup_rules.xml y data_extraction_rules.xml.
 */
@Singleton
class SecureTokenStore(
    private val sharedPreferences: SharedPreferences,
    private val cipher: TokenCipher
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        cipher: TokenCipher
    ) : this(
        sharedPreferences = context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE),
        cipher = cipher
    )

    @Synchronized
    fun saveToken(token: String) {
        val normalized = token.trim()
        if (normalized.isEmpty()) {
            clearToken()
            return
        }
        val encrypted = cipher.encrypt(normalized)
        val committed = sharedPreferences.edit()
            .putString(KEY_ENCRYPTED_TOKEN, encrypted)
            .commit()
        if (!committed) {
            throw java.io.IOException("Failed to persist encrypted token")
        }
    }

    @Synchronized
    fun readToken(): String? {
        val encrypted = sharedPreferences.getString(KEY_ENCRYPTED_TOKEN, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return cipher.decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    @Synchronized
    fun hasToken(): Boolean = readToken() != null

    @Synchronized
    fun clearToken() {
        val committed = sharedPreferences.edit()
            .remove(KEY_ENCRYPTED_TOKEN)
            .commit()
        if (!committed) {
            throw java.io.IOException("Failed to clear encrypted token")
        }
    }

    companion object {
        const val PREFS_FILE_NAME = "tasascup_secure_credentials"
        private const val KEY_ENCRYPTED_TOKEN = "encrypted_eltoque_api_token"
    }
}

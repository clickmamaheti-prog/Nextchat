package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CredentialStore {
    fun saveApiKey(providerId: String, apiKey: String)
    fun getApiKey(providerId: String): String?
    fun deleteApiKey(providerId: String)
    fun hasApiKey(providerId: String): Boolean
    fun maskedKey(providerId: String): String?
}

/**
 * Encrypts user-configured API keys using an AES-256-GCM symmetric key stored in
 * AndroidKeyStore and persists ciphertext + IV in MODE_PRIVATE SharedPreferences.
 */
class AndroidKeystoreCredentialStore(context: Context) : CredentialStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveApiKey(providerId: String, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            deleteApiKey(providerId)
            return
        }
        try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

            val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString(keyFor(providerId), payload).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt API key via AndroidKeyStore", e)
            throw IllegalStateException("Gagal mengenkripsi API key secara aman: ${e.message}", e)
        }
    }

    override fun getApiKey(providerId: String): String? {
        val payload = prefs.getString(keyFor(providerId), null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt API key for $providerId", e)
            null
        }
    }

    override fun deleteApiKey(providerId: String) {
        prefs.edit().remove(keyFor(providerId)).apply()
    }

    override fun hasApiKey(providerId: String): Boolean = !getApiKey(providerId).isNullOrBlank()

    override fun maskedKey(providerId: String): String? {
        val key = getApiKey(providerId) ?: return null
        return maskApiKey(key)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun keyFor(providerId: String) = "enc_key_$providerId"

    companion object {
        private const val TAG = "KeystoreCredStore"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "nexachat_api_key_aes_master"
        private const val PREFS_NAME = "nexachat_secure_creds"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128

        fun maskApiKey(raw: String): String {
            if (raw.length <= 8) return "••••"
            return "${raw.take(4)}••••${raw.takeLast(4)}"
        }
    }
}

class InMemoryCredentialStore : CredentialStore {
    private val map = mutableMapOf<String, String>()

    override fun saveApiKey(providerId: String, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) map.remove(providerId) else map[providerId] = trimmed
    }

    override fun getApiKey(providerId: String): String? = map[providerId]

    override fun deleteApiKey(providerId: String) {
        map.remove(providerId)
    }

    override fun hasApiKey(providerId: String): Boolean = !map[providerId].isNullOrBlank()

    override fun maskedKey(providerId: String): String? =
        map[providerId]?.let { AndroidKeystoreCredentialStore.maskApiKey(it) }
}

package com.yinliu.music.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Stores one AI endpoint configuration in app-private SharedPreferences, encrypted with an
 * Android Keystore AES-256-GCM key.
 *
 * - Only `version`, `iv` and `ciphertext` are persisted. The API key, base URL, model and
 *   extra-body JSON exist on disk only inside the authenticated ciphertext.
 * - Every save uses a fresh 96-bit random IV. GCM uses a 128-bit authentication tag and a fixed
 *   AAD binding the envelope to the schema version.
 * - Operations are process-wide synchronized (multiple store instances/threads do not race
 *   between reading, overwriting and clearing the same preferences and key alias).
 * - A missing/invalidated Keystore key, corrupt Base64, truncated ciphertext or wrong tag makes
 *   [load] return `null` (never throw). [save] and [clear] then allow a clean re-save.
 * - No plaintext config, API key, request body or extra JSON is logged. Log lines contain only a
 *   fixed message and exception class name.
 *
 * This store is intentionally local to the process and excluded from Android backup by the app
 * manifest (`allowBackup=false`). It is not designed for cross-process or cross-device sync.
 */
class EncryptedAiConfigStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()

    /**
     * Loads and validates the stored configuration. Returns `null` when nothing was saved or when
     * the key/ciphertext is unavailable or damaged; the caller may then call [clear] and [save].
     * Never logs or returns partial plaintext on failure.
     */
    fun load(): AiConfig? = synchronized(storeLock) {
        loadLocked()
    }

    /**
     * Validates, normalizes and saves [config]. Returns `true` only after the encrypted envelope is
     * durably committed to SharedPreferences. Returns `false` (without throwing) on invalid input
     * or if Keystore/cipher/storage fails. A failed save does not fall back to plaintext storage.
     */
    fun save(config: AiConfig): Boolean = synchronized(storeLock) {
        saveLocked(config)
    }

    /**
     * Removes stored ciphertext/IV/version and best-effort deletes the Keystore alias, so a later
     * [save] creates a fresh key and IV. Returns the SharedPreferences clear result; never throws.
     */
    fun clear(): Boolean = synchronized(storeLock) {
        clearLocked()
    }

    private fun loadLocked(): AiConfig? {
        if (!prefs.contains(KEY_VERSION) &&
            !prefs.contains(KEY_IV) &&
            !prefs.contains(KEY_CIPHERTEXT)
        ) {
            return null
        }
        return try {
            if (!prefs.contains(KEY_VERSION) ||
                !prefs.contains(KEY_IV) ||
                !prefs.contains(KEY_CIPHERTEXT)
            ) {
                Log.w(TAG, "Stored AI config unavailable: incomplete envelope")
                return null
            }
            val version = try {
                prefs.getInt(KEY_VERSION, -1)
            } catch (_: ClassCastException) {
                Log.w(TAG, "Stored AI config unavailable: bad version metadata")
                return null
            }
            val ivText = prefs.getString(KEY_IV, null)
                ?: return null
            val cipherText = prefs.getString(KEY_CIPHERTEXT, null)
                ?: return null
            val iv = try {
                Base64.decode(ivText, Base64.NO_WRAP)
            } catch (_: IllegalArgumentException) {
                Log.w(TAG, "Stored AI config unavailable: bad IV encoding")
                return null
            }
            val ciphertext = try {
                Base64.decode(cipherText, Base64.NO_WRAP)
            } catch (_: IllegalArgumentException) {
                Log.w(TAG, "Stored AI config unavailable: bad ciphertext encoding")
                return null
            }

            val key = getExistingKeyLocked()
                ?: return null
            when (val result = AiConfigCryptoCodec.decrypt(key, EncryptedEnvelope(version, iv, ciphertext))) {
                is ConfigDecodeResult.Success -> result.config
                is ConfigDecodeResult.Failure -> {
                    Log.w(TAG, "Stored AI config unavailable: ${result.reason}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Stored AI config unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun saveLocked(config: AiConfig): Boolean {
        if (AiConfigRules.validate(config) != null) return false
        val normalized = AiConfigRules.normalize(config) ?: return false
        return try {
            val key = getOrCreateKeyLocked()
            if (key == null) {
                Log.w(TAG, "AI config not saved: Keystore key unavailable")
                return false
            }
            val envelope = AiConfigCryptoCodec.encrypt(key, normalized, random)
            val committed = prefs.edit()
                .putInt(KEY_VERSION, envelope.version)
                .putString(KEY_IV, Base64.encodeToString(envelope.iv, Base64.NO_WRAP))
                .putString(KEY_CIPHERTEXT, Base64.encodeToString(envelope.ciphertext, Base64.NO_WRAP))
                .commit()
            if (!committed) {
                Log.w(TAG, "AI config not saved: preferences commit failed")
            }
            committed
        } catch (e: Exception) {
            Log.w(TAG, "AI config not saved: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun clearLocked(): Boolean {
        return try {
            // commit() makes clear() synchronous so a subsequent save cannot interleave with it.
            val prefsCleared = prefs.edit().clear().commit()
            try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (keyStore.containsAlias(KEY_ALIAS)) {
                    keyStore.deleteEntry(KEY_ALIAS)
                }
            } catch (e: Exception) {
                // Ciphertext is already gone; a leftover alias can be reused by the next save.
                Log.w(TAG, "AI config key cleanup skipped: ${e.javaClass.simpleName}")
            }
            prefsCleared
        } catch (e: Exception) {
            Log.w(TAG, "AI config not cleared: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun getExistingKeyLocked(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEY_ALIAS)) {
                Log.w(TAG, "Stored AI config unavailable: Keystore key missing")
                return null
            }
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (e: Exception) {
            Log.w(TAG, "Stored AI config unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun getOrCreateKeyLocked(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) return existing
                Log.w(TAG, "AI config key alias has an unexpected type")
                return null
            }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                // The shared codec supplies a fresh SecureRandom 96-bit GCM nonce for every
                // save. Keystore must allow a caller nonce so that on-disk encryption and
                // decrypt-only reads use the same envelope format on every Android version.
                .setRandomizedEncryptionRequired(false)
                .setUserAuthenticationRequired(false)
                .build()
            generator.init(spec)
            generator.generateKey()
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (e: Exception) {
            Log.w(TAG, "AI config key unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "yinliu_ai_config_key_v1"
        const val KEY_SIZE_BITS = 256
        const val PREFS_NAME = "yinliu_ai_config_encrypted"
        const val KEY_VERSION = "version"
        const val KEY_IV = "iv"
        const val KEY_CIPHERTEXT = "ciphertext"
        const val TAG = "YinliuAiStore"

        /** Serializes all store instances in this process. Never exposed to callers. */
        val storeLock = Any()
    }
}

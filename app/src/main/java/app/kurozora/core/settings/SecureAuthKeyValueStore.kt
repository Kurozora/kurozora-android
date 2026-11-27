package app.kurozora.core.settings

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kurozorakit.shared.logging.KurozoraLogger
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Pure-JVM-testable AES-256-GCM string cipher.
 *
 * Wire format: `"v1:" + Base64(12-byte random IV || ciphertext || 16-byte GCM authentication tag)`.
 * Uses `Cipher.init(ENCRYPT_MODE, key)` without a caller-supplied IV so both standard JCA providers
 * and Android Keystore (which enforces randomized encryption) generate a fresh 12-byte IV per write.
 */
object AesGcmCipher {
    const val VERSION_PREFIX = "v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8

    fun encrypt(plaintext: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH_BYTES) {
            "Unexpected AES-GCM IV length: ${iv?.size ?: -1}"
        }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(ciphertext, 0, payload, iv.size, ciphertext.size)
        return VERSION_PREFIX + Base64.getEncoder().encodeToString(payload)
    }

    /**
     * Decrypts a `"v1:"`-prefixed AES-GCM payload, returning `null` cleanly on any tamper,
     * corruption, wrong key, or Keystore invalidation without throwing or leaking secrets.
     */
    fun decrypt(encoded: String, secretKey: SecretKey): String? {
        if (!encoded.startsWith(VERSION_PREFIX)) return null
        return runCatching {
            val payload = Base64.getDecoder().decode(encoded.substring(VERSION_PREFIX.length))
            if (payload.size < GCM_IV_LENGTH_BYTES + GCM_TAG_LENGTH_BYTES) {
                return null
            }
            val iv = payload.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val ciphertext = payload.copyOfRange(GCM_IV_LENGTH_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM [KeyValueStore] for sensitive auth credentials.
 *
 * Stores encrypted blobs in the dedicated `kurozora_auth_secure` [SharedPreferences] file
 * (excluded from cloud backup and device transfer via `data_extraction_rules.xml` & `backup_rules.xml`).
 */
class SecureAuthKeyValueStore(
    context: Context,
    prefsName: String = SECURE_AUTH_PREFS_NAME,
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : KeyValueStore {

    companion object {
        const val SECURE_AUTH_PREFS_NAME = "kurozora_auth_secure"
        const val DEFAULT_KEY_ALIAS = "kurozora_auth_master_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    @Synchronized
    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = runCatching { keyStore.getKey(keyAlias, null) as? SecretKey }.getOrNull()
        if (existing != null) return existing
        return generateNewSecretKey()
    }

    @Synchronized
    private fun regenerateSecretKey(): SecretKey {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
        return generateNewSecretKey()
    }

    private fun generateNewSecretKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun getStringOrNull(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        val decrypted = runCatching {
            AesGcmCipher.decrypt(encoded, getOrCreateSecretKey())
        }.getOrNull()
        if (decrypted == null) {
            KurozoraLogger.warning("[SecureAuthStore]", "Unable to decrypt stored auth entry; clearing stale session")
        }
        return decrypted
    }

    override fun putString(key: String, value: String) {
        val encrypted = runCatching {
            AesGcmCipher.encrypt(value, getOrCreateSecretKey())
        }.recoverCatching {
            // If the Android Keystore key was invalidated (e.g. after OS restore), rotate once.
            AesGcmCipher.encrypt(value, regenerateSecretKey())
        }.getOrNull()

        if (encrypted != null) {
            prefs.edit().putString(key, encrypted).apply()
        } else {
            KurozoraLogger.error("[SecureAuthStore]", "Failed to encrypt auth entry; refusing plaintext storage")
        }
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun keys(): Set<String> = prefs.all.keys

    override fun clear() {
        prefs.edit().clear().apply()
    }
}

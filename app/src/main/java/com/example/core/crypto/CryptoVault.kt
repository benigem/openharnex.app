package com.example.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class EncryptedBlob(
    val iv: String,
    val ciphertext: String
)

interface SecretKeyProvider {
    fun getOrCreateDeviceKey(): SecretKey
    fun derivePassphraseKey(passphrase: String, saltBase64: String): SecretKey
    fun generateSaltBase64(): String
}

@Singleton
class AndroidKeystoreKeyProvider @Inject constructor() : SecretKeyProvider {

    override fun getOrCreateDeviceKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    override fun derivePassphraseKey(passphrase: String, saltBase64: String): SecretKey {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    override fun generateSaltBase64(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "openharnex_vault_master_key_v1"
        private const val PBKDF2_ITERATIONS = 120_000
    }
}

@Singleton
class CryptoVault @Inject constructor(
    private val keyProvider: SecretKeyProvider
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var unlockedPassphraseKey: SecretKey? = null

    @Volatile
    var isPassphraseMode: Boolean = false
        private set

    fun isLocked(): Boolean = isPassphraseMode && unlockedPassphraseKey == null

    fun configurePassphraseMode(enabled: Boolean) {
        isPassphraseMode = enabled
        if (!enabled) {
            unlockedPassphraseKey = null
        }
    }

    fun lock() {
        if (isPassphraseMode) {
            unlockedPassphraseKey = null
        }
    }

    fun unlockWithPassphrase(passphrase: String, saltBase64: String, checkBlobJson: String?): Boolean {
        if (passphrase.isBlank() || saltBase64.isBlank()) return false
        val derived = keyProvider.derivePassphraseKey(passphrase, saltBase64)
        if (!checkBlobJson.isNullOrBlank()) {
            val verified = runCatching {
                val blob = json.decodeFromString<EncryptedBlob>(checkBlobJson)
                decryptWithKey(blob, derived) == VAULT_CHECK_MAGIC
            }.getOrDefault(false)
            if (!verified) return false
        }
        unlockedPassphraseKey = derived
        isPassphraseMode = true
        return true
    }

    fun createPassphraseCheck(passphrase: String): Pair<String, String> {
        val salt = keyProvider.generateSaltBase64()
        val key = keyProvider.derivePassphraseKey(passphrase, salt)
        val blob = encryptWithKey(VAULT_CHECK_MAGIC, key)
        unlockedPassphraseKey = key
        isPassphraseMode = true
        return salt to json.encodeToString(blob)
    }

    fun encryptKeys(keys: List<String>): String {
        val sanitized = keys.map { it.trim() }.filter { it.isNotEmpty() }
        val serialized = json.encodeToString(sanitized)
        val key = activeKey()
        val blob = encryptWithKey(serialized, key)
        return json.encodeToString(blob)
    }

    fun decryptKeys(encryptedJson: String): List<String> {
        if (encryptedJson.isBlank()) return emptyList()
        val blob = json.decodeFromString<EncryptedBlob>(encryptedJson)
        val plain = decryptWithKey(blob, activeKey())
        return json.decodeFromString(plain)
    }

    fun reEncryptKeys(encryptedJson: String, oldKey: SecretKey, newKey: SecretKey): String {
        val blob = json.decodeFromString<EncryptedBlob>(encryptedJson)
        val plain = decryptWithKey(blob, oldKey)
        val newBlob = encryptWithKey(plain, newKey)
        return json.encodeToString(newBlob)
    }

    fun getDeviceKey(): SecretKey = keyProvider.getOrCreateDeviceKey()

    fun activeKey(): SecretKey {
        return if (isPassphraseMode) {
            unlockedPassphraseKey ?: throw IllegalStateException("Vault is locked. Unlock with your passphrase first.")
        } else {
            keyProvider.getOrCreateDeviceKey()
        }
    }

    fun encryptText(plain: String, key: SecretKey = activeKey()): EncryptedBlob =
        encryptWithKey(plain, key)

    fun decryptText(blob: EncryptedBlob, key: SecretKey = activeKey()): String =
        decryptWithKey(blob, key)

    private fun encryptWithKey(plain: String, key: SecretKey): EncryptedBlob {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return EncryptedBlob(
            iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            ciphertext = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        )
    }

    private fun decryptWithKey(blob: EncryptedBlob, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(blob.iv, Base64.NO_WRAP)
        val ciphertext = Base64.decode(blob.ciphertext, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, Charsets.UTF_8)
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val VAULT_CHECK_MAGIC = "openharnex-vault-check-v1"
    }
}

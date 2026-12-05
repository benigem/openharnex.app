package com.example

import com.example.core.crypto.CryptoVault
import com.example.core.crypto.SecretKeyProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private class FakeJvmKeyProvider : SecretKeyProvider {
    private val deviceKey: SecretKey by lazy {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(256)
        gen.generateKey()
    }

    override fun getOrCreateDeviceKey(): SecretKey = deviceKey

    override fun derivePassphraseKey(passphrase: String, saltBase64: String): SecretKey {
        val salt = android.util.Base64.decode(saltBase64, android.util.Base64.NO_WRAP)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 10_000, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    override fun generateSaltBase64(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoVaultTest {

    @Test
    fun `device mode encrypts and decrypts multiple api keys`() {
        val vault = CryptoVault(FakeJvmKeyProvider())
        assertFalse(vault.isLocked())

        val keys = listOf("sk-first-key", "sk-second-key")
        val encrypted = vault.encryptKeys(keys)
        assertFalse(encrypted.contains("sk-first-key"))
        assertEquals(keys, vault.decryptKeys(encrypted))
    }

    @Test
    fun `passphrase mode locks, rejects wrong passphrase, and unlocks with right passphrase`() {
        val keyProvider = FakeJvmKeyProvider()
        val vault = CryptoVault(keyProvider)
        val (salt, checkBlob) = vault.createPassphraseCheck("correct-horse-battery")
        val encrypted = vault.encryptKeys(listOf("sk-protected"))

        vault.lock()
        assertTrue(vault.isLocked())

        val badUnlock = vault.unlockWithPassphrase("wrong-pass", salt, checkBlob)
        assertFalse(badUnlock)
        assertTrue(vault.isLocked())

        val okUnlock = vault.unlockWithPassphrase("correct-horse-battery", salt, checkBlob)
        assertTrue(okUnlock)
        assertFalse(vault.isLocked())
        assertEquals(listOf("sk-protected"), vault.decryptKeys(encrypted))
    }

    @Test
    fun `reEncryptKeys migrates ciphertext between device and passphrase keys`() {
        val keyProvider = FakeJvmKeyProvider()
        val vault = CryptoVault(keyProvider)
        val devKey = vault.getDeviceKey()
        val devEncrypted = vault.encryptKeys(listOf("sk-migrate-me"))

        val (salt, _) = vault.createPassphraseCheck("my-strong-passphrase")
        val passKey = vault.activeKey()
        val migrated = vault.reEncryptKeys(devEncrypted, devKey, passKey)

        assertNotEquals(devEncrypted, migrated)
        assertEquals(listOf("sk-migrate-me"), vault.decryptKeys(migrated))
        assertTrue(salt.isNotBlank())
    }
}

package com.vittix.drishtivnc.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SecretsRepositoryTest {

    private class MapSecretStore : SecretStore {
        val values = mutableMapOf<String, String>()
        override suspend fun readAll(): Map<String, String> = values.toMap()
        override suspend fun put(key: String, value: String) {
            values[key] = value
        }

        override suspend fun remove(key: String) {
            values.remove(key)
        }
    }

    /** Fake Keystore-backed AEAD: real encryption is Tink+AES-GCM on device. */
    private class FakeKeystoreCipher(var keyAvailable: Boolean = true) : SecretCipher {
        private val key = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
            if (!keyAvailable) throw SecretCipherException("keystore key lost")
            return xor(plaintext, associatedData)
        }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            if (!keyAvailable) throw SecretCipherException("keystore key lost")
            return xor(ciphertext, associatedData)
        }

        private fun xor(data: ByteArray, aad: ByteArray): ByteArray {
            val out = ByteArray(data.size)
            for (i in data.indices) {
                out[i] = (data[i].toInt() xor key[i % key.size].toInt() xor
                    aad[i % aad.size].toInt()).toByte()
            }
            return out
        }
    }

    private val store = MapSecretStore()
    private val cipher = FakeKeystoreCipher()
    private val secrets = SecretsRepository(store, cipher)

    @Test
    fun storesOnlyCiphertextAndReadsBackPlaintext() = runBlocking {
        val key = SecretsRepository.vncPasswordKey(7)
        assertTrue(secrets.put(key, "s3cret-password"))
        val stored = store.values[key]!!
        assertFalse("plaintext must not be stored", stored.contains("s3cret"))
        assertTrue(store.values.values.all { Base64.getDecoder().decode(it).isNotEmpty() })
        val result = secrets.get(key)
        assertEquals(SecretResult.Value("s3cret-password"), result)
    }

    @Test
    fun missingKeyReturnsMissing() = runBlocking {
        assertEquals(SecretResult.Missing, secrets.get("nope"))
    }

    @Test
    fun lostKeystoreKeyReportsUnavailableAndDropsEntryInsteadOfCrashing() = runBlocking {
        val key = SecretsRepository.sshKeyKey(1)
        assertTrue(secrets.put(key, "KEY-MATERIAL"))
        cipher.keyAvailable = false
        val result = secrets.get(key)
        assertTrue(result is SecretResult.Unavailable)
        assertTrue((result as SecretResult.Unavailable).message.contains("keystore", ignoreCase = true))
        assertNull("unreadable entry should be removed", store.values[key])
        assertFalse(secrets.put("new", "value"))
    }

    @Test
    fun corruptedCiphertextIsTreatedAsUnavailableAndRemoved() = runBlocking {
        val key = SecretsRepository.sshPasswordKey(2)
        store.values[key] = "not-base64!!"
        assertTrue(secrets.get(key) is SecretResult.Unavailable)
        assertFalse(store.values.containsKey(key))
    }

    @Test
    fun differentKeysUseDifferentAssociatedData() = runBlocking {
        secrets.put("a", "same")
        secrets.put("b", "same")
        assertFalse(store.values["a"] == store.values["b"])
        assertEquals(SecretResult.Value("same"), secrets.get("a"))
        assertEquals(SecretResult.Value("same"), secrets.get("b"))
    }

    @Test
    fun removeAndRemoveAllDeleteReferences() = runBlocking {
        secrets.put("a", "1")
        secrets.put("b", "2")
        secrets.put("c", "3")
        secrets.remove("a")
        secrets.removeAll(listOf("b", "c"))
        assertTrue(store.values.isEmpty())
    }
}

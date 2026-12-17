package com.vittix.drishtivnc.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AesGcmKeyManager
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.flow.first
import java.util.Base64

sealed interface SecretResult {
    data class Value(val value: String) : SecretResult
    data object Missing : SecretResult
    data class Unavailable(val message: String) : SecretResult
}

interface SecretStore {
    suspend fun readAll(): Map<String, String>
    suspend fun put(key: String, value: String)
    suspend fun remove(key: String)
}

interface SecretCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
}

class SecretCipherException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Tink AES-256-GCM keyset; the keyset itself is wrapped by a master key in
 * Android Keystore (Tink AndroidKeysetManager), so ciphertext in DataStore is
 * useless if the Keystore key is lost or removed.
 */
class TinkSecretCipher(context: Context) : SecretCipher {
    private val appContext = context.applicationContext
    private val aead: Aead by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { createAead() }

    private fun createAead(): Aead {
        try {
            AeadConfig.register()
            val manager = AndroidKeysetManager.Builder()
                .withSharedPref(appContext, KEYSET_NAME, KEYSET_PREFS)
                .withKeyTemplate(AesGcmKeyManager.aes256GcmTemplate())
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
            return manager.keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        } catch (t: Throwable) {
            throw SecretCipherException("Encrypted secret storage is unavailable", t)
        }
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        return try {
            aead.encrypt(plaintext, associatedData)
        } catch (t: Throwable) {
            throw SecretCipherException("Could not encrypt secret", t)
        }
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
        return try {
            aead.decrypt(ciphertext, associatedData)
        } catch (t: Throwable) {
            throw SecretCipherException("Could not decrypt secret", t)
        }
    }

    private companion object {
        const val KEYSET_NAME = "drishti_secrets_keyset"
        const val KEYSET_PREFS = "drishti_secrets_keys"
        const val MASTER_KEY_URI = "android-keystore://drishti_secrets_master_key"
    }
}

class PreferencesSecretStore(
    private val dataStore: DataStore<Preferences>,
) : SecretStore {
    override suspend fun readAll(): Map<String, String> {
        val preferences = dataStore.data.first()
        val out = LinkedHashMap<String, String>()
        for ((key, value) in preferences.asMap()) {
            if (value is String) out[key.name] = value
        }
        return out
    }

    override suspend fun put(key: String, value: String) {
        dataStore.edit { prefs -> prefs[stringPreferencesKey(key)] = value }
    }

    override suspend fun remove(key: String) {
        dataStore.edit { prefs -> prefs.remove(stringPreferencesKey(key)) }
    }
}

/**
 * Encrypted secret storage. Values are stored as Base64 Tink ciphertext in
 * DataStore; plaintext never touches disk. If the Keystore key was lost or the
 * ciphertext cannot be decrypted, the entry is dropped and [Unavailable] is
 * returned so callers can ask for the password again without crashing.
 */
class SecretsRepository(
    private val store: SecretStore,
    private val cipher: SecretCipher,
) {
    suspend fun put(key: String, value: String): Boolean {
        if (key.isBlank()) return false
        return try {
            val ciphertext = cipher.encrypt(value.toByteArray(Charsets.UTF_8), key.toByteArray(Charsets.UTF_8))
            store.put(key, Base64.getEncoder().encodeToString(ciphertext))
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun get(key: String): SecretResult {
        val encoded = try {
            store.readAll()[key]
        } catch (_: Throwable) {
            return SecretResult.Unavailable(UNAVAILABLE_MESSAGE)
        } ?: return SecretResult.Missing
        return try {
            val ciphertext = Base64.getDecoder().decode(encoded)
            val plaintext = cipher.decrypt(ciphertext, key.toByteArray(Charsets.UTF_8))
            SecretResult.Value(String(plaintext, Charsets.UTF_8))
        } catch (_: Throwable) {
            try {
                store.remove(key)
            } catch (_: Throwable) {
            }
            SecretResult.Unavailable(UNAVAILABLE_MESSAGE)
        }
    }

    suspend fun remove(key: String) {
        try {
            store.remove(key)
        } catch (_: Throwable) {
        }
    }

    suspend fun removeAll(keys: Iterable<String>) {
        for (key in keys) remove(key)
    }

    companion object {
        const val UNAVAILABLE_MESSAGE =
            "Saved secrets could not be unlocked because the device keystore changed or was reset. Enter the password again."

        fun vncPasswordKey(profileId: Long) = "vnc-password-$profileId"
        fun sshPasswordKey(profileId: Long) = "ssh-password-$profileId"
        fun sshKeyKey(profileId: Long) = "ssh-key-$profileId"
        fun sshPassphraseKey(profileId: Long) = "ssh-key-passphrase-$profileId"

        fun create(context: Context): SecretsRepository =
            SecretsRepository(
                PreferencesSecretStore(context.secretDataStore),
                TinkSecretCipher(context),
            )
    }
}

private val Context.secretDataStore: DataStore<Preferences> by preferencesDataStore(name = "drishti_secrets")

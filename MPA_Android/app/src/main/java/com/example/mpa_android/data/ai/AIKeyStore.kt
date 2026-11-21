// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIProvider
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** The connected key and the connection info shown in Settings. */
data class StoredAIKey(
    val key: String,
    val connection: AIKeyConnection,
)

/** Holds one connected key at a time. */
interface AIKeyStore {
    fun load(): StoredAIKey?
    fun save(stored: StoredAIKey)
    fun delete()
}

/** For previews and tests. */
class InMemoryAIKeyStore(var stored: StoredAIKey? = null) : AIKeyStore {
    override fun load(): StoredAIKey? = stored
    override fun save(stored: StoredAIKey) { this.stored = stored }
    override fun delete() { stored = null }
}

/**
 * The key is encrypted with an AES-GCM key that never leaves the Android Keystore,
 * and the ciphertext goes to its own preferences file (excluded from backup).
 * The connection info is stored as plain JSON, since it holds no secret.
 */
class KeystoreAIKeyStore(
    private val preferences: SharedPreferences,
    private val keyAlias: String = "mpa.aiKey",
) : AIKeyStore {

    override fun load(): StoredAIKey? {
        val connectionJson = preferences.getString(KEY_CONNECTION, null) ?: return null
        val cipherText = preferences.getString(KEY_CIPHER_TEXT, null)
        val iv = preferences.getString(KEY_IV, null)
        return try {
            if (cipherText == null || iv == null) throw IllegalStateException("Missing key")
            StoredAIKey(decrypt(cipherText, iv), connectionFromJson(JSONObject(connectionJson)))
        } catch (e: Exception) {
            // The Keystore key can be lost (e.g. after a lock screen reset). Start over.
            delete()
            null
        }
    }

    override fun save(stored: StoredAIKey) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val cipherText = cipher.doFinal(stored.key.toByteArray(Charsets.UTF_8))
        preferences.edit(commit = true) {
            putString(KEY_CIPHER_TEXT, Base64.encodeToString(cipherText, Base64.NO_WRAP))
            putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            putString(KEY_CONNECTION, connectionToJson(stored.connection).toString())
        }
    }

    override fun delete() {
        preferences.edit(commit = true) { clear() }
        keyStore().deleteEntry(keyAlias)
    }

    private fun decrypt(cipherText: String, iv: String): String {
        val key = keyStore().getKey(keyAlias, null) as? SecretKey ?: throw IllegalStateException("No Keystore key")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP)), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        (keyStore().getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    companion object {
        /** Listed in backup_rules.xml and data_extraction_rules.xml as excluded. */
        const val PREFERENCES_NAME = "ai_key"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_CIPHER_TEXT = "cipherText"
        private const val KEY_IV = "iv"
        private const val KEY_CONNECTION = "connection"

        internal fun connectionToJson(connection: AIKeyConnection) = JSONObject()
            .put("provider", connection.provider.name)
            .put("maskedKey", connection.maskedKey)
            .put("lastTestedAtMillis", connection.lastTestedAtMillis)
            .put("consentGrantedAtMillis", connection.consentGrantedAtMillis)

        internal fun connectionFromJson(json: JSONObject) = AIKeyConnection(
            provider = AIProvider.valueOf(json.getString("provider")),
            maskedKey = json.getString("maskedKey"),
            lastTestedAtMillis = json.getLong("lastTestedAtMillis"),
            consentGrantedAtMillis = json.getLong("consentGrantedAtMillis"),
        )
    }
}

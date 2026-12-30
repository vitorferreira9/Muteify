package com.muteify.app.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEY_ALIAS = "muteify_assistant"
private const val KEYSTORE = "AndroidKeyStore"
private const val CIPHER = "AES/GCM/NoPadding"
private const val IV_BYTES = 12

/**
 * The assistant's choices. API keys are stored encrypted by a key that never leaves the
 * Android Keystore, so a copy of the preferences is useless on its own.
 */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    var provider: AiProvider?
        get() = AiProvider.fromId(prefs.getString("provider", null))
        set(value) = prefs.edit { putString("provider", value?.id) }

    fun model(provider: AiProvider): String? = prefs.getString("model_${provider.id}", null)

    fun setModel(provider: AiProvider, model: String) = prefs.edit { putString("model_${provider.id}", model) }

    /** The provider's address: fixed for services, as saved for local programs. */
    fun url(provider: AiProvider): String =
        if (provider.local) prefs.getString("url_${provider.id}", null).orEmpty() else provider.url

    fun setUrl(provider: AiProvider, url: String) = prefs.edit { putString("url_${provider.id}", url) }

    fun key(provider: AiProvider): String? {
        val stored = prefs.getString("key_${provider.id}", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
        }.onFailure { Log.w("AiSettings", "stored key unreadable", it) }.getOrNull()
    }

    /** Stores [key]; a blank one forgets it. */
    fun setKey(provider: AiProvider, key: String) {
        val name = "key_${provider.id}"
        if (key.isBlank()) {
            prefs.edit { remove(name) }
            return
        }
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val bytes = cipher.iv + cipher.doFinal(key.trim().toByteArray())
        prefs.edit { putString(name, Base64.encodeToString(bytes, Base64.NO_WRAP)) }
    }

    /** The model in use, or null while there is none ready. */
    fun endpoint(): Endpoint? {
        val provider = provider ?: return null
        val model = model(provider)?.takeIf { it.isNotEmpty() } ?: return null
        val url = url(provider).takeIf { it.isNotEmpty() } ?: return null
        val key = key(provider)
        if (key == null && !provider.local) return null
        return Endpoint(provider, url, key, model)
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}

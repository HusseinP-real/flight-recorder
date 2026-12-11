package app.flyrecorder.data.online

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The user's API keys, one per provider, encrypted with an AES-GCM key that lives in the Android
 * Keystore and can't be read out of the phone. The encrypted keys sit in their own preferences file,
 * which is left out of Android backups (backup_rules.xml / data_extraction_rules.xml) and is never
 * part of the app's JSON backup. Keys are never logged.
 */
class KeyVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _saved = MutableStateFlow(OnlineProvider.entries.filter { prefs.contains(it.name) }.toSet())
    /** Providers that have a key saved. */
    val saved: StateFlow<Set<OnlineProvider>> = _saved.asStateFlow()

    fun has(provider: OnlineProvider): Boolean = provider in _saved.value

    /** The key, or null if none is saved or it can no longer be decrypted (e.g. the Keystore key was reset). */
    fun get(provider: OnlineProvider): String? {
        val stored = prefs.getString(provider.name, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    /** The masked form for the settings page, without decrypting more than needed. */
    fun masked(provider: OnlineProvider): String? = get(provider)?.let(OnlinePolicy::maskKey)

    fun put(provider: OnlineProvider, key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) return clear(provider)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val sealed = cipher.iv + cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(provider.name, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
        _saved.value = _saved.value + provider
    }

    fun clear(provider: OnlineProvider) {
        prefs.edit().remove(provider.name).apply()
        _saved.value = _saved.value - provider
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    companion object {
        /** Also named in res/xml/backup_rules.xml and data_extraction_rules.xml. */
        const val FILE = "online_ai_keys"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "flyrecorder_online_ai"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}

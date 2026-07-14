package pl.rodzinnyinbox.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApiKeyStore(private val dataStore: DataStore<Preferences>) {

    companion object {
        private const val KEY_ALIAS = "rodzinny_inbox_api_key_v1"
        private const val PREF_IV          = "api_key_iv"
        private const val PREF_CT          = "api_key_ct"
        private const val PREF_MODEL       = "claude_model"
        private const val PREF_DS_IV       = "deepseek_key_iv"
        private const val PREF_DS_CT       = "deepseek_key_ct"
        private const val PREF_DS_MODEL    = "deepseek_model"
        private const val PREF_PROVIDER    = "active_provider"
        const val DEFAULT_MODEL            = "claude-haiku-4-5-20251001"
        const val DEFAULT_DEEPSEEK_MODEL   = "deepseek-chat"
    }

    // ── Anthropic ─────────────────────────────────────────────────────────────

    private val ivKey    = stringPreferencesKey(PREF_IV)
    private val ctKey    = stringPreferencesKey(PREF_CT)
    private val modelKey = stringPreferencesKey(PREF_MODEL)

    val hasKey: Flow<Boolean> = dataStore.data.map { it[ivKey] != null }
    val model: Flow<String>   = dataStore.data.map { it[modelKey] ?: DEFAULT_MODEL }

    suspend fun saveApiKey(apiKey: String) = encryptAndStore(apiKey, ivKey, ctKey)
    suspend fun loadApiKey(): String? = loadAndDecrypt(ivKey, ctKey)
    suspend fun clearApiKey() {
        dataStore.edit { it.remove(ivKey); it.remove(ctKey) }
    }
    suspend fun saveModel(model: String) {
        dataStore.edit { it[modelKey] = model }
    }

    // ── DeepSeek ──────────────────────────────────────────────────────────────

    private val dsIvKey    = stringPreferencesKey(PREF_DS_IV)
    private val dsCtKey    = stringPreferencesKey(PREF_DS_CT)
    private val dsModelKey = stringPreferencesKey(PREF_DS_MODEL)

    val hasDeepSeekKey: Flow<Boolean> = dataStore.data.map { it[dsIvKey] != null }
    val deepSeekModel: Flow<String>   = dataStore.data.map { it[dsModelKey] ?: DEFAULT_DEEPSEEK_MODEL }

    suspend fun saveDeepSeekKey(apiKey: String) = encryptAndStore(apiKey, dsIvKey, dsCtKey)
    suspend fun loadDeepSeekKey(): String? = loadAndDecrypt(dsIvKey, dsCtKey)
    suspend fun clearDeepSeekKey() {
        dataStore.edit { it.remove(dsIvKey); it.remove(dsCtKey) }
    }
    suspend fun saveDeepSeekModel(model: String) {
        dataStore.edit { it[dsModelKey] = model }
    }

    // ── Provider ──────────────────────────────────────────────────────────────

    private val providerKey = stringPreferencesKey(PREF_PROVIDER)

    val activeProvider: Flow<LlmProvider> = dataStore.data.map {
        when (it[providerKey]) {
            LlmProvider.DEEPSEEK.name -> LlmProvider.DEEPSEEK
            else                      -> LlmProvider.ANTHROPIC
        }
    }

    suspend fun saveProvider(provider: LlmProvider) {
        dataStore.edit { it[providerKey] = provider.name }
    }

    // ── Crypto helpers ────────────────────────────────────────────────────────

    private suspend fun encryptAndStore(
        plaintext: String,
        ivPrefKey: Preferences.Key<String>,
        ctPrefKey: Preferences.Key<String>,
    ) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        dataStore.edit { prefs ->
            prefs[ivPrefKey] = Base64.encodeToString(iv, Base64.NO_WRAP)
            prefs[ctPrefKey] = Base64.encodeToString(ct, Base64.NO_WRAP)
        }
    }

    private suspend fun loadAndDecrypt(
        ivPrefKey: Preferences.Key<String>,
        ctPrefKey: Preferences.Key<String>,
    ): String? {
        val prefs = dataStore.data.first()
        val ivB64 = prefs[ivPrefKey] ?: return null
        val ctB64 = prefs[ctPrefKey] ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP))
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
            String(cipher.doFinal(Base64.decode(ctB64, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
        if (ks.containsAlias(KEY_ALIAS)) return ks.getKey(KEY_ALIAS, null) as SecretKey
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }
}

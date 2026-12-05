package com.example.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.example.data.remote.GeminiModelSettings
import com.example.data.remote.GeminiModels
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.nabdhDataStore: DataStore<Preferences> by preferencesDataStore(name = "nabdh_secure_prefs")

enum class NewsLanguage(val labelAr: String) {
    BOTH("العربية والإنجليزية"),
    ARABIC("العربية فقط"),
    ENGLISH("الإنجليزية فقط")
}

class SecurePreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITE_TOPICS = stringSetPreferencesKey("favorite_topics")
        val MUTED_KEYWORDS = stringSetPreferencesKey("muted_keywords")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val ENCRYPTED_GEMINI_KEY = stringPreferencesKey("encrypted_gemini_api_key")
        val ORDERED_TOPICS = stringPreferencesKey("ordered_topics_joined")
        val ORDERED_MUTED = stringPreferencesKey("ordered_muted_joined")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GEMINI_AUTO_FALLBACK = booleanPreferencesKey("gemini_auto_fallback")
    }

    companion object {
        private const val KEYSTORE_ALIAS = "nabdh_gemini_api_key_aes"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_NO_PADDING = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_LENGTH_BYTES = 12
        private const val LIST_SEPARATOR = "\u001F"

        val DEFAULT_TOPICS = listOf(
            "الذكاء الاصطناعي",
            "التقنية",
            "الاقتصاد",
            "العلوم",
            "Technology"
        )
    }

    val favoriteTopics: Flow<List<String>> = context.nabdhDataStore.data.map { prefs ->
        readTopics(prefs)
    }

    val mutedKeywords: Flow<List<String>> = context.nabdhDataStore.data.map { prefs ->
        val rawOrdered = prefs[Keys.ORDERED_MUTED]
        if (rawOrdered != null) {
            if (rawOrdered.isEmpty()) emptyList()
            else rawOrdered.split(LIST_SEPARATOR).filter { it.isNotBlank() }
        } else {
            prefs[Keys.MUTED_KEYWORDS]?.toList()?.sorted() ?: emptyList()
        }
    }

    val preferredLanguage: Flow<NewsLanguage> = context.nabdhDataStore.data.map { prefs ->
        val raw = prefs[Keys.PREFERRED_LANGUAGE]
        NewsLanguage.entries.firstOrNull { it.name == raw } ?: NewsLanguage.BOTH
    }

    val hasApiKey: Flow<Boolean> = context.nabdhDataStore.data.map { prefs ->
        !prefs[Keys.ENCRYPTED_GEMINI_KEY].isNullOrBlank()
    }

    val maskedApiKey: Flow<String?> = context.nabdhDataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_GEMINI_KEY] ?: return@map null
        val decrypted = runCatching { decryptValue(encrypted) }.getOrNull() ?: return@map null
        if (decrypted.length <= 8) "••••••"
        else "${decrypted.take(4)}••••••••${decrypted.takeLast(4)}"
    }

    val geminiModelSettings: Flow<GeminiModelSettings> = context.nabdhDataStore.data.map { prefs ->
        readModelSettings(prefs)
    }

    suspend fun getGeminiModelSettings(): GeminiModelSettings =
        readModelSettings(context.nabdhDataStore.data.first())

    suspend fun setGeminiModel(model: String) {
        context.nabdhDataStore.edit { prefs -> prefs[Keys.GEMINI_MODEL] = model }
    }

    suspend fun setGeminiAutoFallback(enabled: Boolean) {
        context.nabdhDataStore.edit { prefs -> prefs[Keys.GEMINI_AUTO_FALLBACK] = enabled }
    }

    /** One-time migration: a saved retired/unknown model (e.g. gemini-2.5-flash) becomes AUTO. */
    suspend fun migrateGeminiModelPreference() {
        context.nabdhDataStore.edit { prefs ->
            val stored = prefs[Keys.GEMINI_MODEL] ?: return@edit
            if (stored !in GeminiModels.SELECTABLE || GeminiModels.isRetired(stored)) {
                prefs[Keys.GEMINI_MODEL] = GeminiModels.AUTO
            }
        }
    }

    private fun readModelSettings(prefs: Preferences): GeminiModelSettings {
        val stored = prefs[Keys.GEMINI_MODEL]
        // Unknown / retired IDs saved by older versions fall back to automatic selection.
        val model = stored?.takeIf { it in GeminiModels.SELECTABLE } ?: GeminiModels.AUTO
        return GeminiModelSettings(
            preferredModel = model,
            autoFallback = prefs[Keys.GEMINI_AUTO_FALLBACK] ?: true
        )
    }

    suspend fun getGeminiApiKey(): String? {
        val encrypted = context.nabdhDataStore.data.first()[Keys.ENCRYPTED_GEMINI_KEY] ?: return null
        return runCatching { decryptValue(encrypted) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun saveGeminiApiKey(rawApiKey: String) {
        val trimmed = rawApiKey.trim()
        if (trimmed.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        val encrypted = encryptValue(trimmed)
        context.nabdhDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_GEMINI_KEY] = encrypted
        }
    }

    suspend fun clearGeminiApiKey() {
        context.nabdhDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_GEMINI_KEY)
        }
    }

    suspend fun addTopic(topic: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        context.nabdhDataStore.edit { prefs ->
            val current = readTopics(prefs).toMutableList()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(0, clean)
                prefs[Keys.ORDERED_TOPICS] = current.joinToString(LIST_SEPARATOR)
            }
        }
    }

    suspend fun removeTopic(topic: String) {
        context.nabdhDataStore.edit { prefs ->
            val current = readTopics(prefs).toMutableList()
            current.removeAll { it.equals(topic.trim(), ignoreCase = true) }
            prefs[Keys.ORDERED_TOPICS] = current.joinToString(LIST_SEPARATOR)
        }
    }

    suspend fun addMutedKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        context.nabdhDataStore.edit { prefs ->
            val current = readList(prefs, Keys.ORDERED_MUTED, emptyList()).toMutableList()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(0, clean)
                prefs[Keys.ORDERED_MUTED] = current.joinToString(LIST_SEPARATOR)
            }
        }
    }

    suspend fun removeMutedKeyword(keyword: String) {
        context.nabdhDataStore.edit { prefs ->
            val current = readList(prefs, Keys.ORDERED_MUTED, emptyList()).toMutableList()
            current.removeAll { it.equals(keyword, ignoreCase = true) }
            prefs[Keys.ORDERED_MUTED] = current.joinToString(LIST_SEPARATOR)
        }
    }

    suspend fun setPreferredLanguage(language: NewsLanguage) {
        context.nabdhDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_LANGUAGE] = language.name
        }
    }

    /**
     * The user's saved topics. Defaults apply only on first launch (nothing saved yet);
     * add/remove use this same source so removed defaults never come back.
     */
    private fun readTopics(prefs: Preferences): List<String> {
        val rawOrdered = prefs[Keys.ORDERED_TOPICS]
        if (rawOrdered != null) {
            return if (rawOrdered.isEmpty()) emptyList()
            else rawOrdered.split(LIST_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
        }
        val legacySet = prefs[Keys.FAVORITE_TOPICS]
        return legacySet?.toList()?.sorted() ?: DEFAULT_TOPICS
    }

    private fun readList(
        prefs: Preferences,
        key: Preferences.Key<String>,
        fallback: List<String>
    ): List<String> {
        val raw = prefs[key] ?: return fallback
        if (raw.isEmpty()) return emptyList()
        return raw.split(LIST_SEPARATOR).filter { it.isNotBlank() }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptValue(plainText: String): String {
        val key = getOrCreateAesKey()
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptValue(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > IV_LENGTH_BYTES)
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherBytes = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        val key = getOrCreateAesKey()
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
    }
}

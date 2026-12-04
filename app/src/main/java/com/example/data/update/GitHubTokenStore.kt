package com.example.data.update

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores the optional GitHub Personal Access Token (used to read releases of a private
 * repository) in EncryptedSharedPreferences, backed by an AES-256 key in the Android Keystore.
 */
@Suppress("DEPRECATION")
class GitHubTokenStore(private val context: Context) {

    private val prefs: SharedPreferences by lazy { createPrefs() }

    private fun createPrefs(): SharedPreferences {
        fun build(): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            build()
        } catch (e: Exception) {
            // Keystore key lost or file corrupted (e.g. after restore on another device):
            // drop the unreadable file and start fresh instead of crashing.
            context.deleteSharedPreferences(PREFS_NAME)
            build()
        }
    }

    fun getToken(): String? =
        runCatching { prefs.getString(KEY_TOKEN, null) }.getOrNull()?.takeIf { it.isNotBlank() }

    fun saveToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) clearToken() else prefs.edit().putString(KEY_TOKEN, clean).apply()
    }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    fun maskedToken(): String? {
        val token = getToken() ?: return null
        return if (token.length <= 8) "••••••" else "${token.take(4)}••••••••${token.takeLast(4)}"
    }

    private companion object {
        const val PREFS_NAME = "nabdh_github_updater_prefs"
        const val KEY_TOKEN = "github_pat"
    }
}

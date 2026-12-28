package com.example.ideavault.data

import android.content.Context

/**
 * Simple SharedPreferences-backed store for server configuration.
 * No DI framework — screens obtain it via application context.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ideavault_settings", Context.MODE_PRIVATE)

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_BACKEND_URL, normalizeUrl(value)).apply()
        }

    var backendToken: String
        get() = prefs.getString(KEY_BACKEND_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_BACKEND_TOKEN, value.trim()).apply()
        }

    var githubToken: String
        get() = prefs.getString(KEY_GITHUB_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_GITHUB_TOKEN, value.trim()).apply()
        }

    /**
     * Backend URL without trailing slash, scheme included.
     * Returns "" when empty so callers can treat it as "not configured".
     */
    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return trimmed
    }

    val isBackendConfigured: Boolean
        get() = backendUrl.isNotBlank() && backendToken.isNotBlank()

    companion object {
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_BACKEND_TOKEN = "backend_token"
        private const val KEY_GITHUB_TOKEN = "github_token"
    }
}
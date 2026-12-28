package com.example.ideavault.data

import android.content.Context

/**
 * Tiny repository helper: builds a ready-to-use [ApiClient] from the
 * current settings. No DI framework — screens call the factory directly.
 */
object IdeaRepository {

    /**
     * Returns null if the backend URL or token is not configured yet.
     */
    fun clientOrNull(context: Context): ApiClient? {
        val settings = SettingsStore(context)
        if (!settings.isBackendConfigured) return null
        return ApiClient(
            baseUrl = settings.backendUrl,
            backendToken = settings.backendToken,
            githubToken = settings.githubToken.takeIf { it.isNotBlank() },
        )
    }

    /** True when no GitHub PAT is configured (repo listing won't work). */
    fun githubTokenMissing(context: Context): Boolean =
        SettingsStore(context).githubToken.isBlank()

    /** A client even without a GitHub token (repo listing will fail server-side). */
    fun client(context: Context): ApiClient? {
        val settings = SettingsStore(context)
        if (settings.backendUrl.isBlank()) return null
        return ApiClient(
            baseUrl = settings.backendUrl,
            backendToken = settings.backendToken,
            githubToken = settings.githubToken.takeIf { it.isNotBlank() },
        )
    }
}
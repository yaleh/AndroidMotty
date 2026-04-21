package com.example.androidmotty.config

import android.content.SharedPreferences

class SharedPreferencesServiceConfigStore(
    private val sharedPreferences: SharedPreferences
) : ServiceConfigStore {
    override fun loadBaseUrl(): String? {
        return sharedPreferences.getString(KEY_BASE_URL, null)
            ?.let(ServiceConfig::normalizeBaseUrl)
    }

    override fun loadBaseUrlHistory(): List<String> {
        val persistedHistory = sharedPreferences.getString(KEY_BASE_URL_HISTORY, null)
            ?.lineSequence()
            ?.mapNotNull(ServiceConfig::normalizeBaseUrl)
            ?.distinct()
            ?.take(MAX_HISTORY_SIZE)
            ?.toList()
            .orEmpty()

        if (persistedHistory.isNotEmpty()) return persistedHistory

        return loadBaseUrl()?.let(::listOf).orEmpty()
    }

    override fun saveBaseUrl(baseUrl: String) {
        val normalized = ServiceConfig.normalizeBaseUrl(baseUrl) ?: return
        val history = listOf(normalized)
            .plus(loadBaseUrlHistory())
            .distinct()
            .take(MAX_HISTORY_SIZE)

        sharedPreferences.edit()
            .putString(KEY_BASE_URL, normalized)
            .putString(KEY_BASE_URL_HISTORY, history.joinToString(separator = "\n"))
            .apply()
    }

    private companion object {
        const val KEY_BASE_URL = "base_url"
        const val KEY_BASE_URL_HISTORY = "base_url_history"
        const val MAX_HISTORY_SIZE = 8
    }
}

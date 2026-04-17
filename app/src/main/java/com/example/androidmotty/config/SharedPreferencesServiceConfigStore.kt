package com.example.androidmotty.config

import android.content.SharedPreferences

class SharedPreferencesServiceConfigStore(
    private val sharedPreferences: SharedPreferences
) : ServiceConfigStore {
    override fun loadBaseUrl(): String = sharedPreferences.getString(KEY_BASE_URL, null)
        ?: ServiceConfig.DEFAULT_BASE_URL

    override fun saveBaseUrl(baseUrl: String) {
        sharedPreferences.edit().putString(KEY_BASE_URL, baseUrl).apply()
    }

    private companion object {
        const val KEY_BASE_URL = "base_url"
    }
}

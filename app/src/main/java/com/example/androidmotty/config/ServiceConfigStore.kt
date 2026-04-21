package com.example.androidmotty.config

interface ServiceConfigStore {
    fun loadBaseUrl(): String?

    fun loadBaseUrlHistory(): List<String>

    fun saveBaseUrl(baseUrl: String)
}

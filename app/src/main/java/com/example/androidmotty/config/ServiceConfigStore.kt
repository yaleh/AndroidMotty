package com.example.androidmotty.config

interface ServiceConfigStore {
    fun loadBaseUrl(): String?

    fun saveBaseUrl(baseUrl: String)
}

package com.example.androidmotty.config

import java.net.URI

object ServiceConfig {
    const val DEFAULT_BASE_URL = "http://192.168.3.246:8765"

    fun normalizeBaseUrl(rawValue: String): String? {
        val trimmed = rawValue.trim().trimEnd('/')
        if (trimmed.isBlank()) return null

        return runCatching { URI(trimmed) }
            .getOrNull()
            ?.takeIf { it.scheme == "http" || it.scheme == "https" }
            ?.takeIf { !it.host.isNullOrBlank() }
            ?.toString()
    }
}

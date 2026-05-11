package com.example.androidmotty.data.api

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object TunnelHttpClientFactory {
    fun create(pingIntervalSeconds: Long = 25): OkHttpClient =
        OkHttpClient.Builder()
            .pingInterval(pingIntervalSeconds, TimeUnit.SECONDS)
            .build()
}

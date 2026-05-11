package com.example.androidmotty.data.api

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class TunnelHttpClientFactoryTest {
    @Test
    fun `default client has 25 second ping interval`() {
        val client = TunnelHttpClientFactory.create()
        assertEquals(25_000L, client.pingIntervalMillis.toLong())
    }

    @Test
    fun `custom ping interval is applied`() {
        val client = TunnelHttpClientFactory.create(pingIntervalSeconds = 30)
        assertEquals(30_000L, client.pingIntervalMillis.toLong())
    }
}

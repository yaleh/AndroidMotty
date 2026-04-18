package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebugLaunchRequestTest {
    @Test
    fun `parse accepts valid route and normalized base url`() {
        val request = DebugLaunchRequest.parse(
            rawRoute = "monitor",
            rawBaseUrl = " http://192.168.3.246:8765/ "
        )

        assertEquals(AppDestination.Monitor.route, request.route)
        assertEquals("http://192.168.3.246:8765", request.baseUrlOverride)
    }

    @Test
    fun `parse rejects unsupported route and invalid base url`() {
        val request = DebugLaunchRequest.parse(
            rawRoute = "projects",
            rawBaseUrl = "not-a-url"
        )

        assertNull(request.route)
        assertNull(request.baseUrlOverride)
    }

    @Test
    fun `parse accepts tunnel and flash task routes`() {
        val tunnelRequest = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null
        )
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null
        )

        assertEquals(AppDestination.Tunnel.route, tunnelRequest.route)
        assertEquals(AppDestination.Flash.route, flashRequest.route)
    }
}

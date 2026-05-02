package com.example.androidmotty.app

import com.example.androidmotty.app.debug.*
import com.example.androidmotty.app.navigation.AppDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
            rawBaseUrl = null,
            rawMonitorReviewState = null
        )
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null,
            rawMonitorReviewState = null
        )

        assertEquals(AppDestination.Tunnel.route, tunnelRequest.route)
        assertEquals(AppDestination.Flash.route, flashRequest.route)
    }

    @Test
    fun `parse accepts flash project id and autostart only on flash route`() {
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null,
            rawFlashProjectId = "webesp-esp8266-generic",
            rawFlashAutostart = true
        )
        val tunnelRequest = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null,
            rawFlashProjectId = "webesp-esp8266-generic",
            rawFlashAutostart = true
        )

        assertEquals("webesp-esp8266-generic", flashRequest.flashProjectId)
        assertTrue(flashRequest.flashAutostart)
        assertNull(tunnelRequest.flashProjectId)
        assertTrue(!tunnelRequest.flashAutostart)
    }

    @Test
    fun `parse accepts prototype monitor review state only for monitor route`() {
        val monitorRequest = DebugLaunchRequest.parse(
            rawRoute = "monitor",
            rawBaseUrl = null,
            rawMonitorReviewState = "prototype"
        )
        val tunnelRequest = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null,
            rawMonitorReviewState = "prototype"
        )

        assertEquals(MonitorReviewState.Prototype, monitorRequest.monitorReviewState)
        assertNull(tunnelRequest.monitorReviewState)
    }

    @Test
    fun `parse accepts evidence monitor review state only for monitor route`() {
        val monitorRequest = DebugLaunchRequest.parse(
            rawRoute = "monitor",
            rawBaseUrl = null,
            rawMonitorReviewState = "evidence"
        )
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null,
            rawMonitorReviewState = "evidence"
        )

        assertEquals(MonitorReviewState.Evidence, monitorRequest.monitorReviewState)
        assertTrue(monitorRequest.isReviewStateRequest)
        assertNull(flashRequest.monitorReviewState)
    }

    @Test
    fun `parse accepts prototype review states for tunnel and flash only on matching routes`() {
        val tunnelRequest = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null,
            rawTunnelReviewState = "prototype"
        )
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null,
            rawFlashReviewState = "prototype"
        )
        val monitorIgnoringTunnelState = DebugLaunchRequest.parse(
            rawRoute = "monitor",
            rawBaseUrl = null,
            rawTunnelReviewState = "prototype"
        )
        val tunnelIgnoringFlashState = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null,
            rawFlashReviewState = "prototype"
        )

        assertEquals(ScreenReviewState.Prototype, tunnelRequest.tunnelReviewState)
        assertEquals(ScreenReviewState.Prototype, flashRequest.flashReviewState)
        assertNull(monitorIgnoringTunnelState.tunnelReviewState)
        assertNull(tunnelIgnoringFlashState.flashReviewState)
    }

    @Test
    fun `parse falls back to runtime review state for unsupported monitor review state`() {
        val request = DebugLaunchRequest.parse(
            rawRoute = "monitor",
            rawBaseUrl = null,
            rawMonitorReviewState = "invalid"
        )

        assertEquals(MonitorReviewState.Runtime, request.monitorReviewState)
        assertTrue(request.isReviewStateRequest.not())
    }

    @Test
    fun `parse falls back to runtime review state for unsupported tunnel and flash review state`() {
        val tunnelRequest = DebugLaunchRequest.parse(
            rawRoute = "tunnel",
            rawBaseUrl = null,
            rawTunnelReviewState = "invalid"
        )
        val flashRequest = DebugLaunchRequest.parse(
            rawRoute = "flash",
            rawBaseUrl = null,
            rawFlashReviewState = "invalid"
        )

        assertEquals(ScreenReviewState.Runtime, tunnelRequest.tunnelReviewState)
        assertEquals(ScreenReviewState.Runtime, flashRequest.flashReviewState)
    }
}

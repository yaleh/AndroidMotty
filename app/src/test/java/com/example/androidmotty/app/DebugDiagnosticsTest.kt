package com.example.androidmotty.app

import com.example.androidmotty.app.debug.DebugDiagnostics
import com.example.androidmotty.app.navigation.AppDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugDiagnosticsTest {
    @Test
    fun `route snapshot records effective base url and source`() {
        DebugDiagnostics.reset()

        DebugDiagnostics.updateRoute(
            currentRoute = AppDestination.Monitor.route,
            effectiveBaseUrl = "http://192.168.3.246:8765",
            effectiveBaseUrlSource = "debug_override"
        )

        val snapshot = DebugDiagnostics.snapshot()

        assertEquals(AppDestination.Monitor.route, snapshot.currentRoute)
        assertEquals("http://192.168.3.246:8765", snapshot.effectiveBaseUrl)
        assertEquals("debug_override", snapshot.effectiveBaseUrlSource)
    }

    @Test
    fun `dump state includes latest monitor owner and connection state`() {
        DebugDiagnostics.reset()
        DebugDiagnostics.updateMonitorState(owner = "Monitor", connectionState = "Monitoring")

        val dump = DebugDiagnostics.dumpState(reason = "test")

        assertTrue(dump.contains("reason=test"))
        assertTrue(dump.contains("monitorOwner=Monitor"))
        assertTrue(dump.contains("monitorConnectionState=Monitoring"))
    }

    @Test
    fun `tunnel snapshot records io counters and last event`() {
        DebugDiagnostics.reset()

        DebugDiagnostics.updateTunnelState(
            inboundFrames = 2,
            inboundBytes = 14,
            outboundFrames = 3,
            outboundBytes = 21,
            lastEvent = "Tunnel -> serial 8 B",
            lastError = "ws stalled"
        )

        val snapshot = DebugDiagnostics.snapshot()

        assertEquals(2, snapshot.tunnelInboundFrames)
        assertEquals(14, snapshot.tunnelInboundBytes)
        assertEquals(3, snapshot.tunnelOutboundFrames)
        assertEquals(21, snapshot.tunnelOutboundBytes)
        assertEquals("Tunnel -> serial 8 B", snapshot.tunnelLastEvent)
        assertEquals("ws stalled", snapshot.tunnelLastError)
    }
}

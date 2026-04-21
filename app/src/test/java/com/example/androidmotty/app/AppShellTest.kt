package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellTest {
    @Test
    fun `start destination is monitor when base url missing because default endpoint applies`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(baseUrl = null, debugLaunchRequest = DebugLaunchRequest())
        )
    }

    @Test
    fun `start destination is monitor when base url exists`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(
                baseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `start destination honors valid debug route override`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(
                baseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest(route = AppDestination.Monitor.route)
            )
        )
    }

    @Test
    fun `effective base url prefers temporary debug override`() {
        assertEquals(
            "http://192.168.3.246:8765",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest(baseUrlOverride = "http://192.168.3.246:8765")
            )
        )
    }

    @Test
    fun `effective base url falls back to default when persisted value is missing`() {
        assertEquals(
            "http://localhost",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = null,
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `effective base url treats invalid persisted value as absent`() {
        assertEquals(
            "http://localhost",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = "motty.local",
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `effective base url source reports default fallback`() {
        assertEquals(
            "default",
            AppShell.effectiveBaseUrlSource(
                persistedBaseUrl = null,
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }
}

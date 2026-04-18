package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellTest {
    @Test
    fun `start destination is config when base url missing`() {
        assertEquals(
            AppDestination.Config.route,
            AppShell.startDestination(baseUrl = null, debugLaunchRequest = DebugLaunchRequest())
        )
    }

    @Test
    fun `start destination is projects when base url exists`() {
        assertEquals(
            AppDestination.Projects.route,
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
}

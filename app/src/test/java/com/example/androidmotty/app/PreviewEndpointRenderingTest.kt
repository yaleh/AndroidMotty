package com.example.androidmotty.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewEndpointRenderingTest {
    @Test
    fun `preview app renders one endpoint value instead of compact plus full duplication`() {
        val appJsFile = sequenceOf(
            File("preview/mobile/app.js"),
            File("../preview/mobile/app.js")
        ).firstOrNull { it.exists() } ?: error("preview/mobile/app.js not found")
        val appJs = appJsFile.readText()

        assertTrue(appJs.contains("""<p class="endpoint-value">${'$'}{state.endpointLabel}</p>"""))
        assertFalse(appJs.contains("state.compactEndpointLabel && state.compactEndpointLabel !== state.endpointLabel"))
    }

    @Test
    fun `preview app uses screen specific renderers for runtime task cards and settings form`() {
        val appJsFile = sequenceOf(
            File("preview/mobile/app.js"),
            File("../preview/mobile/app.js")
        ).firstOrNull { it.exists() } ?: error("preview/mobile/app.js not found")
        val appJs = appJsFile.readText()

        assertTrue(appJs.contains("renderTunnelScreen(normalizeSerialState(state))"))
        assertTrue(appJs.contains("renderFlashScreen(normalizeSerialState(state))"))
        assertTrue(appJs.contains("renderSettingsScreen(state)"))
        assertTrue(appJs.contains("""<p class="route-title">${'$'}{state.title}</p>"""))
    }
}

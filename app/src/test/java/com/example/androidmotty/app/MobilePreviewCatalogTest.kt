package com.example.androidmotty.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MobilePreviewCatalogTest {
    @Test
    fun `preview html embeds deterministic state catalog for every screen`() {
        val html = locatePreviewHtml().readText()
        val markerStart = "<script id=\"preview-states\" type=\"application/json\">"
        val markerEnd = "</script>"
        val startIndex = html.indexOf(markerStart)
        check(startIndex >= 0) { "preview states marker missing" }
        val jsonStart = startIndex + markerStart.length
        val endIndex = html.indexOf(markerEnd, jsonStart)
        check(endIndex > jsonStart) { "preview states closing marker missing" }

        val catalog = JSONObject(html.substring(jsonStart, endIndex).trim())

        assertEquals("390x844", catalog.getString("viewport"))
        assertTrue(catalog.has("monitor"))
        assertTrue(catalog.has("tunnel"))
        assertTrue(catalog.has("flash"))
        assertTrue(catalog.has("settings"))
        val monitorStates = catalog.getJSONObject("monitor").getJSONObject("states")
        val tunnelStates = catalog.getJSONObject("tunnel").getJSONObject("states")
        val flashStates = catalog.getJSONObject("flash").getJSONObject("states")
        assertTrue(monitorStates.has("runtime"))
        assertTrue(monitorStates.has("prototype"))
        assertTrue(monitorStates.has("evidence"))
        assertTrue(monitorStates.getJSONObject("runtime").getBoolean("primaryDisabled"))
        assertTrue(tunnelStates.has("runtime"))
        assertTrue(tunnelStates.has("prototype"))
        assertTrue(tunnelStates.getJSONObject("runtime").getBoolean("primaryDisabled"))
        assertTrue(flashStates.has("runtime"))
        assertTrue(flashStates.has("prototype"))
        assertTrue(flashStates.getJSONObject("runtime").getBoolean("primaryDisabled"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("endpointLabel"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("selectedDeviceLabel"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("baudLabel"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("statusMessage"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("devices"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("statusMetrics"))
        assertTrue(tunnelStates.getJSONObject("runtime").has("statusLines"))
        assertTrue(tunnelStates.getJSONObject("prototype").has("endpointLabel"))
        assertTrue(flashStates.getJSONObject("runtime").has("endpointLabel"))
        assertTrue(flashStates.getJSONObject("runtime").has("selectedDeviceLabel"))
        assertTrue(flashStates.getJSONObject("runtime").has("baudLabel"))
        assertTrue(flashStates.getJSONObject("runtime").has("statusMessage"))
        assertTrue(flashStates.getJSONObject("runtime").has("devices"))
        assertTrue(flashStates.getJSONObject("runtime").has("projectLabel"))
        assertTrue(flashStates.getJSONObject("runtime").has("projectError"))
        assertTrue(flashStates.getJSONObject("prototype").has("endpointLabel"))
        assertTrue(monitorStates.getJSONObject("runtime").has("selectedDeviceLabel"))
        assertTrue(monitorStates.getJSONObject("runtime").has("statusMessage"))
        assertTrue(monitorStates.getJSONObject("runtime").has("devices"))
        assertTrue(monitorStates.getJSONObject("expanded").getBoolean("dropdownExpanded"))
        assertTrue(tunnelStates.getJSONObject("expanded").getBoolean("dropdownExpanded"))
        assertTrue(flashStates.getJSONObject("expanded").getBoolean("dropdownExpanded"))
        assertTrue(catalog.getJSONObject("settings").has("title"))
        assertTrue(catalog.getJSONObject("settings").has("fieldLabel"))
        assertTrue(catalog.getJSONObject("settings").has("primaryAction"))
        assertTrue(!tunnelStates.getJSONObject("runtime").has("compactEndpointLabel"))
        assertTrue(!tunnelStates.getJSONObject("prototype").has("compactEndpointLabel"))
        assertTrue(!flashStates.getJSONObject("runtime").has("compactEndpointLabel"))
        assertTrue(!flashStates.getJSONObject("prototype").has("compactEndpointLabel"))
        assertEquals(
            "",
            monitorStates.getJSONObject("runtime").getString("selectedDeviceLabel")
        )
        assertEquals(
            "",
            tunnelStates.getJSONObject("emptySelection").getString("selectedDeviceLabel")
        )
        assertEquals(
            "",
            flashStates.getJSONObject("emptySelection").getString("selectedDeviceLabel")
        )
    }

    private fun locatePreviewHtml(): File {
        var current: File? = File(System.getProperty("user.dir"))
        repeat(5) {
            if (current?.resolve("settings.gradle.kts")?.exists() == true) {
                return current!!.resolve("preview/mobile/index.html")
            }
            current = current?.parentFile
        }
        error("Unable to locate repository root from ${System.getProperty("user.dir")}")
    }
}

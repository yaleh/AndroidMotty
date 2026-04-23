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

        assertTrue(appJs.contains("""<p>${'$'}{state.endpointLabel}</p>"""))
        assertFalse(appJs.contains("state.compactEndpointLabel && state.compactEndpointLabel !== state.endpointLabel"))
    }
}

package com.example.androidmotty.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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

    @Test
    fun `shell layout uses bounded window contract without top safe drawing inset`() {
        val repoRoot = locateRepoRoot()
        val mainActivitySource = repoRoot.resolve("app/src/main/java/com/example/androidmotty/MainActivity.kt").readText()
        val appShellSource = repoRoot.resolve("app/src/main/java/com/example/androidmotty/app/AppShell.kt").readText()

        assertTrue(!mainActivitySource.contains("enableEdgeToEdge()"))
        assertTrue(!appShellSource.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Top)"))
    }

    @Test
    fun `task page top rhythm is tighter than legacy post plan ten spacing`() {
        assertEquals(
            true,
            ShellLayoutSpec.taskPageVerticalPaddingDp < 18
        )
    }

    @Test
    fun `endpoint contract prefers compact host first label`() {
        assertEquals(
            "api.motty.local:8443",
            EndpointPresentation.compactLabel("https://api.motty.local:8443")
        )
    }

    @Test
    fun `endpoint contract falls back to no endpoint copy`() {
        assertEquals(
            "No endpoint configured",
            EndpointPresentation.compactLabel("")
        )
    }

    private fun locateRepoRoot(): File {
        var current: File? = File(System.getProperty("user.dir"))
        repeat(5) {
            if (current?.resolve("settings.gradle.kts")?.exists() == true) {
                return current!!
            }
            current = current?.parentFile
        }
        error("Unable to locate repository root from ${System.getProperty("user.dir")}")
    }
}

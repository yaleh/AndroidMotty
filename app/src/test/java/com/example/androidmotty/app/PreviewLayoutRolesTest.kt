package com.example.androidmotty.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewLayoutRolesTest {
    @Test
    fun `preview app normalizes shared serial card selection and route layout roles`() {
        val appJs = locatePreviewFile("app.js").readText()

        assertTrue(appJs.contains("const normalizeSerialState = (state) =>"))
        assertTrue(appJs.contains("selectedDevice = state.devices.find((device) => device.selected) || state.devices[0]"))
        assertTrue(appJs.contains("selectedDeviceLabel: state.devices?.length ? state.selectedDeviceLabel || selectedDevice.label : \"\""))
        assertTrue(appJs.contains("phone-shell phone-shell-monitor"))
        assertTrue(appJs.contains("phone-shell phone-shell-task phone-shell-tunnel"))
        assertTrue(appJs.contains("phone-shell phone-shell-task phone-shell-flash"))
        assertTrue(appJs.contains("monitor-workbench"))
        assertTrue(appJs.contains("monitor-console-scroll"))
    }

    @Test
    fun `preview styles define bounded monitor workbench and route specific shells`() {
        val styles = locatePreviewFile("styles.css").readText()

        assertTrue(styles.contains(".phone-shell-monitor {"))
        assertTrue(styles.contains("height: 100dvh;"))
        assertTrue(styles.contains(".phone-shell-tunnel,"))
        assertTrue(styles.contains(".phone-shell-flash {"))
        assertTrue(styles.contains(".monitor-workbench {"))
        assertTrue(styles.contains("grid-template-rows: minmax(0, 1fr) auto;"))
        assertTrue(styles.contains(".monitor-console-scroll {"))
        assertTrue(styles.contains("overflow-y: auto;"))
    }

    private fun locatePreviewFile(name: String): File {
        val repoRoot = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .take(6)
            .firstOrNull { it.resolve("settings.gradle.kts").exists() }
            ?: error("Unable to locate repository root from ${System.getProperty("user.dir")}")
        return repoRoot.resolve("preview/mobile/$name")
    }
}

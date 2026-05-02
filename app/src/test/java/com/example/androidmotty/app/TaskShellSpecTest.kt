package com.example.androidmotty.app

import com.example.androidmotty.app.navigation.*
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskShellSpecTest {
    @Test
    fun `task shell uses fixed dark palette without dynamic colors`() {
        assertTrue(TaskShellSpec.useDarkTheme)
        assertFalse(TaskShellSpec.allowDynamicColor)
        assertEquals("390x844", TaskShellSpec.reviewViewport)
    }

    @Test
    fun `task shell preview includes every canonical mobile screen`() {
        assertEquals(
            listOf("monitor", "tunnel", "flash", "settings"),
            TaskShellSpec.previewScreens
        )
    }

    @Test
    fun `compact base url label removes scheme and path noise`() {
        assertEquals("192.168.3.246:8765", compactBaseUrlLabel("http://192.168.3.246:8765"))
        assertEquals("api.motty.local:8443", compactBaseUrlLabel("https://api.motty.local:8443/service"))
        assertEquals("Not configured", compactBaseUrlLabel(null))
    }

    @Test
    fun `device card status message prefers explicit route message`() {
        assertEquals(
            "Monitor session active.",
            deviceCardStatusMessage(
                devices = listOf(testDevice()),
                selectedDevice = testDevice(),
                explicitMessage = "Monitor session active."
            )
        )
    }

    @Test
    fun `device card status message shows ready copy for permitted selected device`() {
        assertEquals(
            "Ready for selected device.",
            deviceCardStatusMessage(
                devices = listOf(testDevice(hasPermission = true)),
                selectedDevice = testDevice(hasPermission = true)
            )
        )
    }

    @Test
    fun `device card status message shows permission-required copy for pending selected device`() {
        assertEquals(
            "Permission required for selected device.",
            deviceCardStatusMessage(
                devices = listOf(testDevice(hasPermission = false)),
                selectedDevice = testDevice(hasPermission = false)
            )
        )
    }

    @Test
    fun `device card status message falls back to no-device copy when selection is empty`() {
        assertEquals(
            "No serial target detected.",
            deviceCardStatusMessage(
                devices = emptyList(),
                selectedDevice = null
            )
        )
    }

    private fun testDevice(hasPermission: Boolean = true): UsbSerialDevice {
        return UsbSerialDevice(
            deviceId = "usb0",
            displayName = "USB Serial",
            vendorId = 0x1234,
            productId = 0x5678,
            hasPermission = hasPermission
        )
    }
}

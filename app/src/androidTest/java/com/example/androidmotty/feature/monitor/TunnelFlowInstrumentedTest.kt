package com.example.androidmotty.feature.monitor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TunnelFlowInstrumentedTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun monitorScreenShowsTunnelAndFlashControls() {
        launchUsbMonitorScreen()

        assertTrue(device.hasObject(By.text("Open monitor")))
        assertTrue(device.hasObject(By.text("Open tunnel")))
        assertTrue(device.hasObject(By.text("Interactive Monitor")))
        assertTrue(device.hasObject(By.text("Shell input")))
    }

    @Test
    fun openTunnelReachesTunneling_afterManualUsbPermissionIfNeeded() {
        launchUsbMonitorScreen()
        device.findObject(By.text("Open tunnel"))?.click()

        val reachedTunneling = waitForText("State: Tunneling", 120_000)
        val permissionDenied = device.hasObject(By.text("USB permission denied"))
        val permissionDialogVisible = device.hasObject(By.textContains("access USB device")) ||
            device.hasObject(By.textContains("USB"))

        assertTrue(
            "Expected tunnel state to reach Tunneling. If a USB permission dialog appeared, approve it on-device during the test run. permissionDialogVisible=$permissionDialogVisible permissionDenied=$permissionDenied",
            reachedTunneling && !permissionDenied
        )
        assertTrue(device.hasObject(By.text("Owner: Tunnel")))
    }

    private fun launchUsbMonitorScreen() {
        if (device.hasObject(By.text("USB Monitor"))) {
            return
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand(
            "am start -W -n com.example.androidmotty/.MainActivity --es debug_route monitor"
        ).close()
        check(device.wait(Until.hasObject(By.text("USB Monitor")), 10_000)) {
            "USB Monitor screen did not appear after semantic launch."
        }
    }

    private fun waitForText(text: String, timeoutMillis: Long): Boolean =
        device.wait(Until.hasObject(By.text(text)), timeoutMillis)
}

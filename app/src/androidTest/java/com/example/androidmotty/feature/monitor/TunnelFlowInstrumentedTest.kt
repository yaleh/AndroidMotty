package com.example.androidmotty.feature.monitor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.androidmotty.app.navigation.AppDestination
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TunnelFlowInstrumentedTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun tunnelScreenShowsTunnelOnlyControls() {
        launchTaskScreen(AppDestination.Tunnel.route)

        assertTrue(device.hasObject(By.text("Serial target")))
        assertTrue(device.hasObject(By.text("Tunnel link")))
        assertTrue(device.hasObject(By.text("Start tunnel")))
        assertTrue(!device.hasObject(By.text("Shell input")))
    }

    @Test
    fun openTunnelReachesTunneling_afterManualUsbPermissionIfNeeded() {
        launchTaskScreen(AppDestination.Tunnel.route)
        assumeTrue(
            "Requires a discoverable USB serial device and operator-approved USB permission.",
            device.hasObject(By.text("USB Serial")) || device.hasObject(By.textContains("Debug Probe"))
        )
        device.findObject(By.text("Start tunnel"))?.click()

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

    private fun launchTaskScreen(route: String) {
        if (device.hasObject(By.text("Serial target"))) {
            return
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand(
            "am start -W -n com.example.androidmotty/.MainActivity --es debug_route $route"
        ).close()
        check(device.wait(Until.hasObject(By.text("Serial target")), 10_000)) {
            "Task screen did not appear after semantic launch."
        }
    }

    private fun waitForText(text: String, timeoutMillis: Long): Boolean =
        device.wait(Until.hasObject(By.text(text)), timeoutMillis)
}

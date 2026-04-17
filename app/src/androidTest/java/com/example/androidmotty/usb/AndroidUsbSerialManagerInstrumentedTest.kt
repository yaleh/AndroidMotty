package com.example.androidmotty.usb

import android.hardware.usb.UsbManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidUsbSerialManagerInstrumentedTest {
    @Ignore("Requires manual confirmation of the MIUI USB permission dialog on the attached device.")
    @Test
    fun discoversAndOpensAttachedUsbSerialDevice() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val usbManager = context.getSystemService(UsbManager::class.java)
        val manager = AndroidUsbSerialManager(context)
        val targetUid = context.applicationInfo.uid

        val devices = manager.discoverDevices()
        assertTrue("Expected at least one USB serial device", devices.isNotEmpty())

        val target = devices.firstOrNull { it.vendorId == 6790 && it.productId == 29987 } ?: devices.first()
        val granted = if (target.hasPermission) {
            true
        } else {
            val systemDevice = requireNotNull(
                usbManager.deviceList.values.firstOrNull { it.deviceId.toString() == target.deviceId }
            ) { "Target USB device disappeared before permission request" }

            val permissionRequest = async { manager.requestPermission(target) }
            repeat(300) {
                if (
                    permissionRequest.isCompleted ||
                    usbManager.hasPermission(systemDevice) ||
                    hasUsbPermissionInDumpsys(instrumentation, targetUid)
                ) {
                    return@repeat
                }
                delay(200)
            }

            val requestResult = withTimeoutOrNull(10_000) {
                permissionRequest.await()
            } ?: false

            requestResult ||
                usbManager.hasPermission(systemDevice) ||
                hasUsbPermissionInDumpsys(instrumentation, targetUid)
        }

        assertTrue("USB permission was not granted for ${target.displayName}", granted)

        manager.open(target, baudRate = 2_000_000).close()
    }

    private fun hasUsbPermissionInDumpsys(
        instrumentation: android.app.Instrumentation,
        uid: Int
    ): Boolean {
        val descriptor = instrumentation.uiAutomation.executeShellCommand("dumpsys usb")
        return FileInputStream(descriptor.fileDescriptor).bufferedReader().use { reader ->
            reader.readText().contains(uid.toString())
        }
    }
}

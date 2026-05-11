package com.example.androidmotty.tunnel

import com.example.androidmotty.usb.UsbSerialDevice
import com.example.androidmotty.usb.UsbSerialManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class NoPermissionRequestUsbSerialManagerTest {
    private val device = UsbSerialDevice(
        deviceId = "dev-1",
        displayName = "Test",
        vendorId = 0,
        productId = 0,
        hasPermission = false
    )
    private val delegate = mockk<UsbSerialManager>()
    private val subject = NoPermissionRequestUsbSerialManager(delegate)

    @Test
    fun `requestPermission always returns false`() = runTest {
        assertFalse(subject.requestPermission(device))
    }

    @Test
    fun `discoverDevices delegates to underlying manager`() = runTest {
        coEvery { delegate.discoverDevices() } returns listOf(device)
        assertEquals(listOf(device), subject.discoverDevices())
        coVerify(exactly = 1) { delegate.discoverDevices() }
    }
}

package com.example.androidmotty.usb

import android.hardware.usb.UsbManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class UsbDeviceRefreshControllerTest {
    @Test
    fun `refreshes when usb device is attached or detached`() = runTest {
        var refreshCalls = 0
        val controller = UsbDeviceRefreshController(
            coroutineScope = this,
            onRefresh = { refreshCalls += 1 }
        )

        controller.handleUsbAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
        controller.handleUsbAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        controller.handleUsbAction("ignored")
        advanceUntilIdle()

        assertEquals(2, refreshCalls)
    }

    @Test
    fun `refreshes when lifecycle resumes`() = runTest {
        var refreshCalls = 0
        val controller = UsbDeviceRefreshController(
            coroutineScope = this,
            onRefresh = { refreshCalls += 1 }
        )

        controller.onResume(FakeLifecycleOwner())
        advanceUntilIdle()

        assertEquals(1, refreshCalls)
    }
}

private class FakeLifecycleOwner : LifecycleOwner {
    override val lifecycle: Lifecycle
        get() = error("lifecycle is not used in this test")
}

package com.example.androidmotty.tunnel

import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class TunnelConnectStepTest {

    @Test
    fun `Bound state requires unbind before connect`() {
        assertEquals(
            TunnelConnectStep.Unbind,
            tunnelConnectNextStep(
                binding = ServiceBinding.Bound(mockk()),
                usbPermissionGranted = true,
                notificationPermissionGranted = true
            )
        )
    }

    @Test
    fun `Binding state requires unbind before connect`() {
        assertEquals(
            TunnelConnectStep.Unbind,
            tunnelConnectNextStep(
                binding = ServiceBinding.Binding,
                usbPermissionGranted = true,
                notificationPermissionGranted = true
            )
        )
    }

    @Test
    fun `Unbound with no USB permission requires USB permission`() {
        assertEquals(
            TunnelConnectStep.RequestUsbPermission,
            tunnelConnectNextStep(
                binding = ServiceBinding.Unbound,
                usbPermissionGranted = false,
                notificationPermissionGranted = true
            )
        )
    }

    @Test
    fun `Unbound with USB permission but no notification permission requires notification permission`() {
        assertEquals(
            TunnelConnectStep.RequestNotificationPermission,
            tunnelConnectNextStep(
                binding = ServiceBinding.Unbound,
                usbPermissionGranted = true,
                notificationPermissionGranted = false
            )
        )
    }

    @Test
    fun `Unbound with all permissions starts service`() {
        assertEquals(
            TunnelConnectStep.StartService,
            tunnelConnectNextStep(
                binding = ServiceBinding.Unbound,
                usbPermissionGranted = true,
                notificationPermissionGranted = true
            )
        )
    }

    @Test
    fun `Unbound with no USB permission takes priority over missing notification permission`() {
        assertEquals(
            TunnelConnectStep.RequestUsbPermission,
            tunnelConnectNextStep(
                binding = ServiceBinding.Unbound,
                usbPermissionGranted = false,
                notificationPermissionGranted = false
            )
        )
    }
}

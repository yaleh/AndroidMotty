package com.example.androidmotty.tunnel

enum class TunnelConnectStep {
    Unbind,
    RequestUsbPermission,
    RequestNotificationPermission,
    StartService
}

fun tunnelConnectNextStep(
    binding: ServiceBinding,
    usbPermissionGranted: Boolean,
    notificationPermissionGranted: Boolean
): TunnelConnectStep = when {
    binding !is ServiceBinding.Unbound -> TunnelConnectStep.Unbind
    !usbPermissionGranted -> TunnelConnectStep.RequestUsbPermission
    !notificationPermissionGranted -> TunnelConnectStep.RequestNotificationPermission
    else -> TunnelConnectStep.StartService
}

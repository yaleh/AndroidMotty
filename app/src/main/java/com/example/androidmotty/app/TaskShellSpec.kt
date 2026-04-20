package com.example.androidmotty.app

import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import java.util.Locale

object TaskShellSpec {
    const val reviewViewport = "390x844"
    const val useDarkTheme = true
    const val allowDynamicColor = false
    val previewScreens = listOf("monitor", "tunnel", "flash", "settings")
    const val title = "Field Console"
    const val serviceLabel = "Configured service"
}

internal fun formatDeviceIdentity(device: UsbSerialDevice?): String {
    if (device == null) return "No device selected"
    return buildString {
        append(device.displayName)
        append("  ")
        append(
            String.format(
                Locale.US,
                "%04X:%04X",
                device.vendorId,
                device.productId
            )
        )
    }
}

internal fun connectionSummary(
    owner: SessionOwner,
    connectionState: MonitorConnectionState
): String = "State: ${connectionState.name}  Owner: ${owner.name}"

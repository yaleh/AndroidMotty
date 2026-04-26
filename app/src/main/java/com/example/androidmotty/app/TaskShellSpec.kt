package com.example.androidmotty.app

import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import java.net.URI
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
        append(
            String.format(
                Locale.US,
                "%04X:%04X",
                device.vendorId,
                device.productId
            )
        )
        append(" ")
        append(formatDeviceDisplayName(device))
    }
}

internal fun formatDeviceDisplayName(device: UsbSerialDevice): String {
    return if (device.portCount > 1) {
        "${device.displayName} Port ${device.portIndex + 1}"
    } else {
        device.displayName
    }
}

internal fun resolveSelectedDeviceId(
    devices: List<UsbSerialDevice>,
    currentSelectedDeviceId: String?
): String? {
    return currentSelectedDeviceId
        ?.takeIf { selectedId -> devices.any { it.deviceId == selectedId } }
        ?: devices.firstOrNull()?.deviceId
}

internal fun connectionSummary(
    owner: SessionOwner,
    connectionState: MonitorConnectionState
): String = "State: ${connectionState.name}  Owner: ${owner.name}"

internal fun compactBaseUrlLabel(baseUrl: String?): String {
    if (baseUrl.isNullOrBlank()) return "Not configured"
    return runCatching {
        val uri = URI(baseUrl)
        val host = uri.host ?: return@runCatching baseUrl
        val port = if (uri.port > 0) ":${uri.port}" else ""
        "$host$port"
    }.getOrDefault(baseUrl)
}

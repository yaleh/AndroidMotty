package com.example.androidmotty.app.navigation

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

internal data class DeviceCardStatus(
    val message: String,
    val granted: Boolean
)

internal fun formatDeviceIdentity(device: UsbSerialDevice?): String {
    if (device == null) return ""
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

internal fun formatDeviceSupportLine(device: UsbSerialDevice): String {
    val permission = if (device.hasPermission) "granted" else "pending"
    return buildString {
        append(
            String.format(
                Locale.US,
                "VID:PID %04X:%04X",
                device.vendorId,
                device.productId
            )
        )
        append("   Permission ")
        append(permission)
        append("   Port ")
        append(device.portIndex + 1)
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

internal fun deviceCardStatus(
    devices: List<UsbSerialDevice>,
    selectedDevice: UsbSerialDevice?,
    explicitMessage: String? = null
): DeviceCardStatus {
    val message = explicitMessage?.trim().orEmpty()
    if (message.isNotEmpty()) {
        return DeviceCardStatus(message = message, granted = false)
    }
    if (devices.isEmpty() || selectedDevice == null) {
        return DeviceCardStatus(
            message = "No serial target detected.",
            granted = false
        )
    }
    return if (selectedDevice.hasPermission) {
        DeviceCardStatus(
            message = "Ready for selected device.",
            granted = true
        )
    } else {
        DeviceCardStatus(
            message = "Permission required for selected device.",
            granted = false
        )
    }
}

internal fun deviceCardStatusMessage(
    devices: List<UsbSerialDevice>,
    selectedDevice: UsbSerialDevice?,
    explicitMessage: String? = null
): String = deviceCardStatus(
    devices = devices,
    selectedDevice = selectedDevice,
    explicitMessage = explicitMessage
).message

internal fun compactBaseUrlLabel(baseUrl: String?): String {
    if (baseUrl.isNullOrBlank()) return "Not configured"
    return runCatching {
        val uri = URI(baseUrl)
        val host = uri.host ?: return@runCatching baseUrl
        val port = if (uri.port > 0) ":${uri.port}" else ""
        "$host$port"
    }.getOrDefault(baseUrl)
}

internal fun prototypeTunnelEndpointLabel(): String {
    return "https://api.motty.local:8443/tunnel/webesp-alpha"
}

internal fun prototypeFlashEndpointLabel(): String {
    return "https://api.motty.local:8443/project/release/rev-20260424"
}

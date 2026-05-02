package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.androidmotty.app.navigation.deviceCardStatus
import com.example.androidmotty.app.task.BaudRateSelector
import com.example.androidmotty.app.task.DeviceSelectorField
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SerialDiagnostics
import com.example.androidmotty.usb.UsbSerialDevice

@Composable
internal fun MonitorDevicePanel(
    state: MonitorSessionState,
    selectedDevice: UsbSerialDevice?,
    selectedDeviceId: String?,
    baudRateDraft: String,
    onBaudRateDraftChange: (String) -> Unit,
    baudEditable: Boolean,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val status = deviceCardStatus(
        devices = state.availableDevices,
        selectedDevice = selectedDevice,
        explicitMessage = state.errorMessage
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monitor_device_panel"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = "Device target",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .testTag("monitor_device_icon")
                )
                DeviceSelectorField(
                    devices = state.availableDevices,
                    selectedDevice = selectedDevice,
                    onSelectDevice = onSelectDevice,
                    tag = "monitor_device_selector",
                    modifier = Modifier.weight(1f)
                )
                MonitorBaudField(
                    value = baudRateDraft,
                    enabled = baudEditable,
                    onValueChange = onBaudRateDraftChange,
                    modifier = Modifier.weight(0.78f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonitorPermissionStatus(
                    granted = status.granted,
                    message = status.message
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("monitor_refresh_action")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh devices"
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monitor_serial_diagnostics"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                monitorSerialStatusLines(
                    connectionState = state.connectionState,
                    diagnostics = state.serialDiagnostics
                ).forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitorPermissionStatus(
    granted: Boolean,
    message: String
) {
    val accent = if (granted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (granted) "Permission granted" else "Permission pending",
            tint = accent,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = message,
            color = accent,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.3.sp)
        )
    }
}

@Composable
private fun MonitorBaudField(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BaudRateSelector(
        value = value,
        enabled = enabled,
        onValueChange = onValueChange,
        tag = "monitor_baud_input",
        modifier = modifier
    )
}

internal fun monitorConsolePlaceholder(state: MonitorSessionState): List<String> {
    return listOf(
        "Monitor ${state.connectionState.name.lowercase()}.",
        "Session owner: ${state.owner.name.lowercase()}.",
        "Waiting for serial output..."
    )
}

internal fun monitorSerialStatusLines(
    connectionState: MonitorConnectionState,
    diagnostics: SerialDiagnostics
): List<String> {
    val sessionLabel = diagnostics.sessionId?.toString() ?: "-"
    val portLabel = when {
        diagnostics.physicalDeviceId != null && diagnostics.portIndex != null ->
            "${diagnostics.physicalDeviceId}:${diagnostics.portIndex}"
        diagnostics.deviceId != null -> diagnostics.deviceId
        else -> "-"
    }
    val reconnectLabel = if (connectionState == MonitorConnectionState.ReconnectingTunnel) {
        "reconnecting"
    } else {
        "steady"
    }
    val readerLabel = if (diagnostics.readerActive) "active" else "idle"
    return listOf(
        "Session $sessionLabel | Port $portLabel | $reconnectLabel",
        "Reader $readerLabel | ${diagnostics.lastEvent ?: "No serial event"}"
    )
}

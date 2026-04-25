package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import com.example.androidmotty.app.MetricRow
import com.example.androidmotty.app.SelectableDeviceCard
import com.example.androidmotty.app.TaskPageFrame
import com.example.androidmotty.app.TaskPrimaryButton
import com.example.androidmotty.app.formatDeviceIdentity
import com.example.androidmotty.app.DebugDiagnostics
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import kotlinx.coroutines.launch

@Composable
fun UsbMonitorScreen(
    runtime: MonitorSessionRuntime,
    onBack: () -> Unit,
    selectedDeviceIdOverride: String? = null,
    onSelectedDeviceIdChange: ((String) -> Unit)? = null,
    baudRateDraft: String = "2000000",
    onBaudRateDraftChange: (String) -> Unit = {},
    baudEditable: Boolean = true,
    showPrimaryAction: Boolean = true
) {
    val scope = rememberCoroutineScope()
    val state by runtime.stateFlow.collectAsState()

    LaunchedEffect(state.owner, state.connectionState) {
        DebugDiagnostics.updateMonitorState(
            owner = state.owner.name,
            connectionState = state.connectionState.name
        )
    }

    UsbMonitorScreen(
        state = state,
        onBack = onBack,
        onRefresh = {
            scope.launch {
                runtime.refreshDevices()
            }
        },
        onConnect = { device ->
            val baudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 } ?: return@UsbMonitorScreen
            scope.launch {
                runtime.connectMonitor(device, baudRate = baudRate)
            }
        },
        onDisconnect = { runtime.disconnect() },
        onSendMonitorInput = { text ->
            scope.launch {
                runtime.sendMonitorInput(text)
            }
        },
        onClearMonitorHistory = {
            runtime.clearMonitorHistory()
        },
        onSetMonitorLineEnding = { lineEnding ->
            runtime.setMonitorLineEnding(lineEnding)
        },
        selectedDeviceIdOverride = selectedDeviceIdOverride,
        onSelectedDeviceIdChange = onSelectedDeviceIdChange,
        baudRateDraft = baudRateDraft,
        onBaudRateDraftChange = onBaudRateDraftChange,
        baudEditable = baudEditable,
        showPrimaryAction = showPrimaryAction
    )
}

@Composable
fun UsbMonitorScreen(
    state: MonitorSessionState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onConnect: (UsbSerialDevice) -> Unit,
    onDisconnect: () -> Unit,
    onSendMonitorInput: (String) -> Unit,
    onClearMonitorHistory: () -> Unit,
    onSetMonitorLineEnding: (MonitorLineEnding) -> Unit,
    selectedDeviceIdOverride: String? = null,
    onSelectedDeviceIdChange: ((String) -> Unit)? = null,
    baudRateDraft: String = "2000000",
    onBaudRateDraftChange: (String) -> Unit = {},
    baudEditable: Boolean = state.owner != SessionOwner.Monitor &&
        state.connectionState != MonitorConnectionState.Monitoring &&
        state.connectionState != MonitorConnectionState.Connecting,
    showPrimaryAction: Boolean = true
) {
    var monitorInputDraft by remember { mutableStateOf(TextFieldValue("")) }
    var localSelectedDeviceId by remember(state.availableDevices) {
        mutableStateOf(state.availableDevices.firstOrNull()?.deviceId)
    }
    val selectedDeviceId = selectedDeviceIdOverride ?: localSelectedDeviceId
    val onSelectDevice: (String) -> Unit = onSelectedDeviceIdChange ?: { localSelectedDeviceId = it }
    val selectedDevice = state.availableDevices.firstOrNull { it.deviceId == selectedDeviceId }
    val canDisconnect = state.connectionState == MonitorConnectionState.Monitoring ||
        state.connectionState == MonitorConnectionState.Connecting ||
        state.connectionState == MonitorConnectionState.Tunneling ||
        state.connectionState == MonitorConnectionState.Flashing ||
        state.connectionState == MonitorConnectionState.ReconnectingTunnel

    TaskPageFrame(
        title = "Monitor",
        subtitle = "Keep live serial work dense, readable, and local to the monitor task."
    ) {
        MonitorDevicePanel(
            state = state,
            selectedDevice = selectedDevice,
            selectedDeviceId = selectedDeviceId,
            baudRateDraft = baudRateDraft,
            onBaudRateDraftChange = onBaudRateDraftChange,
            baudEditable = baudEditable,
            onSelectDevice = onSelectDevice,
            onRefresh = onRefresh
        )
        MonitorConsolePanel(
            state = state,
            draft = monitorInputDraft,
            onDraftChange = { monitorInputDraft = it },
            onSend = {
                onSendMonitorInput(monitorInputDraft.text)
                monitorInputDraft = TextFieldValue("")
            },
            onClearHistory = {
                onClearMonitorHistory()
                monitorInputDraft = TextFieldValue("")
            },
            onSetLineEnding = onSetMonitorLineEnding
        )
        if (showPrimaryAction) {
            MonitorPrimaryAction(
                canDisconnect = canDisconnect,
                selectedDevice = selectedDevice,
                selectedBaudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 },
                onConnect = onConnect,
                onDisconnect = onDisconnect
            )
        }
    }
}

@Composable
internal fun MonitorPrimaryAction(
    canDisconnect: Boolean,
    selectedDevice: UsbSerialDevice?,
    selectedBaudRate: Int? = 2_000_000,
    onConnect: (UsbSerialDevice) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    TaskPrimaryButton(
        text = if (canDisconnect) "Disconnect" else "Connect",
        enabled = if (canDisconnect) true else selectedDevice != null && selectedBaudRate != null,
        destructive = canDisconnect,
        onClick = {
            if (canDisconnect) {
                onDisconnect()
            } else {
                selectedDevice?.let(onConnect)
            }
        },
        modifier = modifier.testTag("monitor_connect_action")
    )
}

@Composable
private fun MonitorDevicePanel(
    state: MonitorSessionState,
    selectedDevice: UsbSerialDevice?,
    selectedDeviceId: String?,
    baudRateDraft: String,
    onBaudRateDraftChange: (String) -> Unit,
    baudEditable: Boolean,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit
) {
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
                MonitorPanelField(
                    text = formatDeviceIdentity(selectedDevice),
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
                    granted = state.availableDevices.any { it.hasPermission }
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
            state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (state.availableDevices.isEmpty()) {
                Text(
                    text = "No serial target detected.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (state.availableDevices.size > 1 || !state.availableDevices.first().hasPermission) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.availableDevices.forEach { device ->
                        UsbDeviceCard(
                            device = device,
                            selected = selectedDeviceId == device.deviceId,
                            onSelect = { onSelectDevice(device.deviceId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitorPermissionStatus(granted: Boolean) {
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
            text = if (granted) "PERMISSION GRANTED" else "PERMISSION PENDING",
            color = accent,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp)
        )
    }
}

@Composable
private fun MonitorPanelField(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Open selector",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .testTag("monitor_selector_chevron")
                    .size(20.dp)
            )
        }
    }
}

@Composable
private fun MonitorBaudField(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { updated ->
                if (updated.all(Char::isDigit)) {
                    onValueChange(updated)
                }
            },
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monitor_baud_input"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }
}

@Composable
private fun MonitorConsolePanel(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onClearHistory: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    val canClearHistory = state.logs.isNotEmpty() || !state.lastMonitorSendError.isNullOrBlank()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monitor_console_surface"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onClearHistory,
                    enabled = canClearHistory,
                    modifier = Modifier.testTag("monitor_clear_history_action"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = "Clear monitor history",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear")
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .testTag("monitor_console_output"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.lastMonitorSendError?.takeIf { it.isNotBlank() }?.let { error ->
                    MonitorConsoleLine(
                        text = error,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (state.logs.isEmpty()) {
                    monitorConsolePlaceholder(state).forEach { line ->
                        MonitorConsoleLine(text = line, color = MaterialTheme.colorScheme.onSurface)
                    }
                } else {
                    state.logs.forEach { line ->
                        MonitorConsoleLine(
                            text = line,
                            color = when {
                                line.startsWith("[OK]") -> MaterialTheme.colorScheme.primary
                                line.startsWith("[ERR]") -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            MonitorInputSection(
                state = state,
                draft = draft,
                onDraftChange = onDraftChange,
                onSend = onSend,
                onSetLineEnding = onSetLineEnding
            )
        }
    }
}

@Composable
private fun MonitorConsoleLine(
    text: String,
    color: androidx.compose.ui.graphics.Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun MonitorInputSection(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    val controlsEnabled = state.canSendMonitorInput

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("monitor_console_footer"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = ">",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontFamily = FontFamily.Monospace
        )
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            enabled = controlsEnabled,
            modifier = Modifier
                .weight(1f)
                .testTag("monitor_console_input"),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace
            ),
            decorationBox = { innerTextField ->
                Box {
                    if (draft.text.isEmpty()) {
                        Text(
                            text = if (controlsEnabled) "Type command" else "Connect to send commands",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                    innerTextField()
                }
            }
        )
        Surface(
            onClick = { onSetLineEnding(nextMonitorLineEnding(state.monitorLineEnding)) },
            enabled = controlsEnabled,
            modifier = Modifier
                .width(68.dp)
                .testTag("monitor_line_ending_chip"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    state.monitorLineEnding.name,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
        Button(
            onClick = onSend,
            enabled = controlsEnabled && draft.text.isNotBlank(),
            modifier = Modifier
                .width(64.dp)
                .testTag("monitor_send_action"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send command"
            )
        }
    }
}

private fun monitorConsolePlaceholder(state: MonitorSessionState): List<String> {
    return listOf(
        "Monitor ${state.connectionState.name.lowercase()}.",
        "Session owner: ${state.owner.name.lowercase()}.",
        "Waiting for serial output..."
    )
}

internal fun nextMonitorLineEnding(current: MonitorLineEnding): MonitorLineEnding {
    return when (current) {
        MonitorLineEnding.None -> MonitorLineEnding.LF
        MonitorLineEnding.LF -> MonitorLineEnding.CRLF
        MonitorLineEnding.CRLF -> MonitorLineEnding.None
    }
}

@Composable
private fun UsbDeviceCard(
    device: UsbSerialDevice,
    selected: Boolean,
    onSelect: () -> Unit
) {
    SelectableDeviceCard(
        title = device.displayName,
        supporting = "VID:PID ${device.vendorId}:${device.productId}  Permission ${device.hasPermission}",
        selected = selected,
        actionLabel = if (selected) "Selected for monitor" else "Select for monitor",
        onClick = onSelect
    )
}

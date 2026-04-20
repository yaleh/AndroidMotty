package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.androidmotty.app.MetricRow
import com.example.androidmotty.app.SelectableDeviceCard
import com.example.androidmotty.app.TaskCard
import com.example.androidmotty.app.TaskHero
import com.example.androidmotty.app.TaskPageFrame
import com.example.androidmotty.app.TaskPrimaryButton
import com.example.androidmotty.app.connectionSummary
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
    onBack: () -> Unit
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
            scope.launch {
                runtime.connectMonitor(device, baudRate = 2_000_000)
            }
        },
        onDisconnect = { runtime.disconnect() },
        onSendMonitorInput = { text ->
            scope.launch {
                runtime.sendMonitorInput(text)
            }
        },
        onSetMonitorLineEnding = { lineEnding ->
            runtime.setMonitorLineEnding(lineEnding)
        }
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
    onSetMonitorLineEnding: (MonitorLineEnding) -> Unit
) {
    var monitorInputDraft by remember { mutableStateOf(TextFieldValue("")) }
    var selectedDeviceId by remember(state.availableDevices) {
        mutableStateOf(state.availableDevices.firstOrNull()?.deviceId)
    }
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
        TaskHero(title = "Monitor")
        TaskCard(
            title = "Serial target",
            subtitle = null
        ) {
            MetricRow(
                formatDeviceIdentity(selectedDevice),
                "Baud 2000000",
                if (state.availableDevices.any { it.hasPermission }) "Perm granted" else "Perm pending"
            )
            state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (state.availableDevices.isEmpty()) {
                Text("Attach an OTG serial adapter, then refresh.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.availableDevices.forEach { device ->
                        UsbDeviceCard(
                            device = device,
                            selected = selectedDeviceId == device.deviceId,
                            onSelect = { selectedDeviceId = device.deviceId }
                        )
                    }
                }
            }
            TaskPrimaryButton(
                text = if (canDisconnect) "Disconnect" else "Connect",
                enabled = if (canDisconnect) true else selectedDevice != null,
                onClick = {
                    if (canDisconnect) {
                        onDisconnect()
                    } else {
                        selectedDevice?.let(onConnect)
                    }
                }
            )
            TextButton(onClick = onRefresh) { Text("Refresh USB devices") }
        }
        TaskCard(
            title = "Console",
            subtitle = null
        ) {
            MonitorConsolePanel(
                state = state,
                draft = monitorInputDraft,
                onDraftChange = { monitorInputDraft = it },
                onSend = {
                    onSendMonitorInput(monitorInputDraft.text)
                    monitorInputDraft = TextFieldValue("")
                },
                onSetLineEnding = onSetMonitorLineEnding
            )
        }
    }
}

@Composable
private fun MonitorConsolePanel(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monitor_console_surface"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp)
                    .padding(horizontal = 18.dp, vertical = 18.dp)
                    .testTag("monitor_console_output"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
        style = MaterialTheme.typography.bodyLarge,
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
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("monitor_console_footer"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = ">",
            style = MaterialTheme.typography.titleMedium,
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
                            text = if (controlsEnabled) "Type command" else "Connect to",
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
        OutlinedButton(
            onClick = { onSetLineEnding(nextMonitorLineEnding(state.monitorLineEnding)) },
            enabled = controlsEnabled,
            modifier = Modifier.width(68.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(state.monitorLineEnding.name, fontFamily = FontFamily.Monospace)
        }
        Button(
            onClick = onSend,
            enabled = controlsEnabled && draft.text.isNotBlank(),
            modifier = Modifier.width(72.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text("TX", fontFamily = FontFamily.Monospace)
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

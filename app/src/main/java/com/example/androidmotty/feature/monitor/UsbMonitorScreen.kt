package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    var monitorInputDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "USB Monitor", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "State: ${state.connectionState.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Owner: ${state.owner.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        RowButtons(
            onRefresh = onRefresh,
            onDisconnect = onDisconnect,
            canDisconnect = state.connectionState == MonitorConnectionState.Monitoring ||
                state.connectionState == MonitorConnectionState.Connecting ||
                state.connectionState == MonitorConnectionState.Tunneling ||
                state.connectionState == MonitorConnectionState.Flashing ||
                state.connectionState == MonitorConnectionState.ReconnectingTunnel
        )
        state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (state.availableDevices.isEmpty()) {
            Text("No USB serial devices found. Attach an OTG serial adapter and refresh.")
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.availableDevices.forEach { device ->
                    UsbDeviceCard(
                        device = device,
                        onConnect = { onConnect(device) }
                    )
                }
            }
        }
        MonitorInputSection(
            state = state,
            draft = monitorInputDraft,
            onDraftChange = { monitorInputDraft = it },
            onSend = {
                onSendMonitorInput(monitorInputDraft)
                monitorInputDraft = ""
            },
            onSetLineEnding = onSetMonitorLineEnding
        )
        Text(text = "Monitor Log", style = MaterialTheme.typography.titleMedium)
        if (state.logs.isEmpty()) {
            Text("No serial output yet.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.logs.forEach { line ->
                    Text(line)
                }
            }
        }
    }
}

@Composable
private fun MonitorInputSection(
    state: MonitorSessionState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    val controlsEnabled = state.canSendMonitorInput

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Interactive Monitor", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Shell input") }
        )
        state.lastMonitorSendError?.takeIf { it.isNotBlank() }?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Line ending: ${state.monitorLineEnding.name}")
            OutlinedButton(
                onClick = { onSetLineEnding(MonitorLineEnding.None) },
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("No line ending")
            }
            OutlinedButton(
                onClick = { onSetLineEnding(MonitorLineEnding.LF) },
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("LF")
            }
            OutlinedButton(
                onClick = { onSetLineEnding(MonitorLineEnding.CRLF) },
                enabled = controlsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("CRLF")
            }
        }
        Button(
            onClick = onSend,
            enabled = controlsEnabled && draft.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Send")
        }
    }
}

@Composable
private fun RowButtons(
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    canDisconnect: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Refresh USB devices")
        }
        OutlinedButton(
            onClick = onDisconnect,
            enabled = canDisconnect,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Disconnect session")
        }
    }
}

@Composable
private fun UsbDeviceCard(
    device: UsbSerialDevice,
    onConnect: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(device.displayName, style = MaterialTheme.typography.titleMedium)
            Text("VID:PID ${device.vendorId}:${device.productId}")
            Text("Permission granted: ${device.hasPermission}")
            Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
                Text("Open monitor")
            }
        }
    }
}

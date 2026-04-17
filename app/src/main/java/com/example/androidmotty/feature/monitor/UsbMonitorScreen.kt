package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.UsbSerialDevice
import com.example.androidmotty.usb.UsbSerialManager
import kotlinx.coroutines.launch

@Composable
fun UsbMonitorScreen(
    manager: UsbSerialManager,
    onBack: () -> Unit
) {
    val runtime = remember(manager) { MonitorSessionRuntime(manager) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(runtime.state) }

    produceState(initialValue = Unit, key1 = manager) {
        runtime.refreshDevices()
        state = runtime.state
    }

    UsbMonitorScreen(
        state = state,
        onBack = onBack,
        onRefresh = {
            scope.launch {
                runtime.refreshDevices()
                state = runtime.state
            }
        },
        onConnect = { device ->
            scope.launch {
                runtime.connect(device, baudRate = 2_000_000)
                state = runtime.state
            }
        },
        onDisconnect = {
            runtime.disconnect()
            state = runtime.state
        }
    )
}

@Composable
fun UsbMonitorScreen(
    state: MonitorSessionState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onConnect: (UsbSerialDevice) -> Unit,
    onDisconnect: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "USB Monitor", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "State: ${state.connectionState.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        RowButtons(
            onBack = onBack,
            onRefresh = onRefresh,
            onDisconnect = onDisconnect,
            canDisconnect = state.connectionState == MonitorConnectionState.Monitoring ||
                state.connectionState == MonitorConnectionState.Connecting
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
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.availableDevices, key = { it.deviceId }) { device ->
                    UsbDeviceCard(device = device, onConnect = { onConnect(device) })
                }
            }
        }
        Text(text = "Monitor Log", style = MaterialTheme.typography.titleMedium)
        if (state.logs.isEmpty()) {
            Text("No serial output yet.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.logs) { line ->
                    Text(line)
                }
            }
        }
    }
}

@Composable
private fun RowButtons(
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    canDisconnect: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Back to projects")
        }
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

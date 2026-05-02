package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.androidmotty.app.debug.DebugDiagnostics
import com.example.androidmotty.app.navigation.resolveSelectedDeviceId
import com.example.androidmotty.app.task.ShellLayoutSpec
import com.example.androidmotty.app.task.TaskPrimaryButton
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
    var localSelectedDeviceId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.availableDevices) {
        localSelectedDeviceId = resolveSelectedDeviceId(state.availableDevices, localSelectedDeviceId)
    }
    val selectedDeviceId = resolveSelectedDeviceId(state.availableDevices, selectedDeviceIdOverride ?: localSelectedDeviceId)
    val onSelectDevice: (String) -> Unit = onSelectedDeviceIdChange ?: { localSelectedDeviceId = it }
    val selectedDevice = state.availableDevices.firstOrNull { it.deviceId == selectedDeviceId }
    val canDisconnect = state.connectionState == MonitorConnectionState.Monitoring ||
        state.connectionState == MonitorConnectionState.Connecting ||
        state.connectionState == MonitorConnectionState.Tunneling ||
        state.connectionState == MonitorConnectionState.Flashing ||
        state.connectionState == MonitorConnectionState.ReconnectingTunnel

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(ShellLayoutSpec.routePadding)
            .testTag("monitor_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
            onSetLineEnding = onSetMonitorLineEnding,
            modifier = Modifier.weight(1f)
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

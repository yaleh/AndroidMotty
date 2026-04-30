package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.example.androidmotty.app.BaudRateSelector
import com.example.androidmotty.app.DeviceSelectorField
import com.example.androidmotty.app.TaskPrimaryButton
import com.example.androidmotty.app.resolveSelectedDeviceId
import com.example.androidmotty.app.ShellLayoutSpec
import com.example.androidmotty.app.DebugDiagnostics
import com.example.androidmotty.app.deviceCardStatus
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SerialDiagnostics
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

@Composable
private fun MonitorConsolePanel(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onClearHistory: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit,
    modifier: Modifier = Modifier
) {
    val canClearHistory = state.logs.isNotEmpty() || !state.lastMonitorSendError.isNullOrBlank()
    val outputScrollState = rememberScrollState()
    var previousOutputSignature by remember {
        mutableStateOf(
            MonitorOutputSignature(
                logCount = state.logs.size,
                lastLogLine = state.logs.lastOrNull(),
                lastError = state.lastMonitorSendError
            )
        )
    }
    var previousScrollValue by remember { mutableStateOf(0) }
    var previousMaxScrollValue by remember { mutableStateOf(0) }

    LaunchedEffect(outputScrollState.value, outputScrollState.maxValue) {
        previousScrollValue = outputScrollState.value
        previousMaxScrollValue = outputScrollState.maxValue
    }

    LaunchedEffect(state.logs, state.lastMonitorSendError) {
        val currentOutputSignature = MonitorOutputSignature(
            logCount = state.logs.size,
            lastLogLine = state.logs.lastOrNull(),
            lastError = state.lastMonitorSendError
        )
        if (currentOutputSignature != previousOutputSignature) {
            val shouldAutoScroll = shouldAutoScrollMonitorOutput(
                previousScrollValue = previousScrollValue,
                previousMaxScrollValue = previousMaxScrollValue
            )
            previousOutputSignature = currentOutputSignature
            if (shouldAutoScroll) {
                withFrameNanos { }
                outputScrollState.scrollTo(outputScrollState.maxValue)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("monitor_console_surface"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(outputScrollState)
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
                canClearHistory = canClearHistory,
                onClearHistory = onClearHistory,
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
    canClearHistory: Boolean,
    onClearHistory: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    val controlsEnabled = state.canSendMonitorInput

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("monitor_console_footer"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monitor_console_input_row"),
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monitor_console_controls_row"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { onSetLineEnding(nextMonitorLineEnding(state.monitorLineEnding)) },
                enabled = controlsEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("monitor_line_ending_chip"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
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
    }
}

private fun monitorConsolePlaceholder(state: MonitorSessionState): List<String> {
    return listOf(
        "Monitor ${state.connectionState.name.lowercase()}.",
        "Session owner: ${state.owner.name.lowercase()}.",
        "Waiting for serial output..."
    )
}

private fun monitorSerialStatusLines(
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

internal fun nextMonitorLineEnding(current: MonitorLineEnding): MonitorLineEnding {
    return when (current) {
        MonitorLineEnding.None -> MonitorLineEnding.LF
        MonitorLineEnding.LF -> MonitorLineEnding.CRLF
        MonitorLineEnding.CRLF -> MonitorLineEnding.None
    }
}

private data class MonitorOutputSignature(
    val logCount: Int,
    val lastLogLine: String?,
    val lastError: String?
)

private const val MonitorConsoleAutoScrollThresholdPx = 32

internal fun shouldAutoScrollMonitorOutput(
    previousScrollValue: Int,
    previousMaxScrollValue: Int,
    thresholdPx: Int = MonitorConsoleAutoScrollThresholdPx
): Boolean {
    return isMonitorOutputNearBottom(
        scrollValue = previousScrollValue,
        maxScrollValue = previousMaxScrollValue,
        thresholdPx = thresholdPx
    )
}

internal fun isMonitorOutputNearBottom(
    scrollValue: Int,
    maxScrollValue: Int,
    thresholdPx: Int = MonitorConsoleAutoScrollThresholdPx
): Boolean {
    if (maxScrollValue <= 0) return true
    return maxScrollValue - scrollValue <= thresholdPx
}

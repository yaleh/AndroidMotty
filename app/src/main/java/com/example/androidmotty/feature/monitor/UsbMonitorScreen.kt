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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.androidmotty.data.api.TunnelClient
import com.example.androidmotty.app.DebugDiagnostics
import com.example.androidmotty.feature.projects.ProjectDataSource
import com.example.androidmotty.feature.projects.ProjectListPresenter
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.usb.FirmwareArtifactSource
import com.example.androidmotty.usb.FlashProgrammer
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import com.example.androidmotty.usb.UsbSerialManager
import kotlinx.coroutines.launch

@Composable
fun UsbMonitorScreen(
    manager: UsbSerialManager,
    tunnelClient: TunnelClient,
    projectRepository: ProjectDataSource,
    firmwareArtifactSource: FirmwareArtifactSource,
    flashProgrammer: FlashProgrammer,
    baseUrl: String,
    onBack: () -> Unit
) {
    val runtime = remember(manager, tunnelClient, firmwareArtifactSource, flashProgrammer) {
        MonitorSessionRuntime(
            manager = manager,
            tunnelClient = tunnelClient,
            firmwareArtifactSource = firmwareArtifactSource,
            flashProgrammer = flashProgrammer
        )
    }
    val projectPresenter = remember(projectRepository) { ProjectListPresenter(projectRepository) }
    val scope = rememberCoroutineScope()
    val state by runtime.stateFlow.collectAsState()
    val projectState by produceState(initialValue = ProjectListUiState(), key1 = baseUrl) {
        value = projectPresenter.load(baseUrl)
    }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(projectState.projects) {
        if (selectedProjectId == null || projectState.projects.none { it.id == selectedProjectId }) {
            selectedProjectId = projectState.projects.firstOrNull()?.id
        }
    }

    LaunchedEffect(state.owner, state.connectionState) {
        DebugDiagnostics.updateMonitorState(
            owner = state.owner.name,
            connectionState = state.connectionState.name
        )
    }

    val selectedProject = projectState.projects.firstOrNull { it.id == selectedProjectId }

    produceState(initialValue = Unit, key1 = manager) {
        runtime.refreshDevices()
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
        onConnectTunnel = { device ->
            scope.launch {
                runtime.connectTunnel(device, baseUrl, baudRate = 115200)
            }
        },
        onDisconnect = { runtime.disconnect() },
        projectState = projectState,
        selectedProjectId = selectedProjectId,
        onSelectProject = { selectedProjectId = it.id },
        onStartFlash = { device ->
            val project = selectedProject ?: return@UsbMonitorScreen
            scope.launch {
                runtime.startFlash(device, baseUrl, project, baudRate = project.baudRate)
            }
        },
        onCancelFlash = { runtime.cancelFlash() },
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
    onConnectTunnel: (UsbSerialDevice) -> Unit,
    onDisconnect: () -> Unit,
    projectState: ProjectListUiState,
    selectedProjectId: String?,
    onSelectProject: (ProjectSummary) -> Unit,
    onStartFlash: (UsbSerialDevice) -> Unit,
    onCancelFlash: () -> Unit,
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
            onBack = onBack,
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
                        owner = state.owner,
                        canFlash = selectedProjectId != null,
                        onConnect = { onConnect(device) },
                        onConnectTunnel = { onConnectTunnel(device) },
                        onStartFlash = { onStartFlash(device) }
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
        if (state.owner != SessionOwner.Monitor) {
            FlashSection(
                state = state,
                projectState = projectState,
                selectedProjectId = selectedProjectId,
                onSelectProject = onSelectProject,
                onCancelFlash = onCancelFlash
            )
        }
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
    owner: SessionOwner,
    canFlash: Boolean,
    onConnect: () -> Unit,
    onConnectTunnel: () -> Unit,
    onStartFlash: () -> Unit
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
            OutlinedButton(
                onClick = onConnectTunnel,
                enabled = owner != SessionOwner.Monitor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open tunnel")
            }
            OutlinedButton(
                onClick = onStartFlash,
                enabled = canFlash && owner == SessionOwner.None,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Flash selected project")
            }
        }
    }
}

@Composable
private fun FlashSection(
    state: MonitorSessionState,
    projectState: ProjectListUiState,
    selectedProjectId: String?,
    onSelectProject: (ProjectSummary) -> Unit,
    onCancelFlash: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Flash", style = MaterialTheme.typography.titleMedium)
        when {
            projectState.isLoading -> Text("Loading project artifacts...")
            projectState.errorMessage != null -> Text(
                text = projectState.errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.error
            )
            projectState.projects.isEmpty() -> Text("No projects available for flashing.")
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    projectState.projects.forEach { project ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium)
                                Text("Chip: ${project.chip}")
                                Text("Artifacts: ${project.firmwareCount}")
                                OutlinedButton(
                                    onClick = { onSelectProject(project) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (selectedProjectId == project.id) {
                                            "Selected for flashing"
                                        } else {
                                            "Select for flashing"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        state.flashProgress?.let { progress ->
            Text("Flash phase: ${progress.phase}")
            Text("Flash progress: ${progress.percent}%")
            progress.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                Text("Detail: $detail")
            }
        }
        OutlinedButton(
            onClick = onCancelFlash,
            enabled = state.owner == SessionOwner.Flash || state.connectionState == MonitorConnectionState.Flashing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel flash")
        }
    }
}

package com.example.androidmotty.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.androidmotty.feature.projects.ProjectDataSource
import com.example.androidmotty.feature.projects.ProjectListPresenter
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.usb.FlashProgress
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.TunnelDiagnostics
import com.example.androidmotty.usb.UsbSerialDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun TunnelTaskPage(
    devices: List<UsbSerialDevice>,
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onStartTunnel: (UsbSerialDevice, Int) -> Unit,
    onDisconnect: () -> Unit,
    tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle
) {
    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }
    var baudRateDraft by rememberSaveable { mutableStateOf("2000000") }
    val selectedDevice = devices.firstOrNull { it.deviceId == selectedDeviceId }
    val baudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 }

    TaskPageFrame(
        title = "Tunnel",
        subtitle = "Tunnel target: ${selectedDevice?.displayName ?: "No device selected"}",
        lockedMessage = lockedMessage
    ) {
        TaskDeviceSelectorSection(
            taskName = "Tunnel",
            devices = devices,
            selectedDeviceId = selectedDeviceId,
            onSelectDevice = { selectedDeviceId = it }
        )
        OutlinedTextField(
            value = baudRateDraft,
            onValueChange = { baudRateDraft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Baud rate") },
            isError = baudRate == null,
            supportingText = {
                Text(
                    if (baudRate == null) {
                        "Enter a positive baud rate"
                    } else {
                        "Tunnel serial speed"
                    }
                )
            }
        )
        Button(
            onClick = {
                val device = selectedDevice ?: return@Button
                val selectedBaudRate = baudRate ?: return@Button
                onStartTunnel(device, selectedBaudRate)
            },
            enabled = selectedDevice != null && baudRate != null && owner == SessionOwner.None,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start tunnel")
        }
        TunnelDiagnosticsSection(tunnelDiagnostics = tunnelDiagnostics)
        OutlinedButton(
            onClick = onDisconnect,
            enabled = owner == SessionOwner.Tunnel || connectionState == MonitorConnectionState.ReconnectingTunnel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Disconnect tunnel")
        }
        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Refresh USB devices")
        }
    }
}

@Composable
private fun TunnelDiagnosticsSection(tunnelDiagnostics: TunnelDiagnostics) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Tunnel diagnostics", style = MaterialTheme.typography.titleMedium)
            Text("Inbound frames: ${tunnelDiagnostics.inboundFrames}")
            Text("Inbound bytes: ${tunnelDiagnostics.inboundBytes}")
            Text("Outbound frames: ${tunnelDiagnostics.outboundFrames}")
            Text("Outbound bytes: ${tunnelDiagnostics.outboundBytes}")
            Text("Last event: ${tunnelDiagnostics.lastEvent ?: "No tunnel activity yet"}")
            tunnelDiagnostics.lastError?.takeIf { it.isNotBlank() }?.let { error ->
                Text(
                    "Last error: $error",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
internal fun FlashTaskPage(
    runtime: MonitorSessionRuntime,
    projectRepository: ProjectDataSource,
    baseUrl: String,
    scope: CoroutineScope,
    devices: List<UsbSerialDevice>,
    flashProgress: FlashProgress?,
    errorMessage: String?,
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle
) {
    val presenter = remember(projectRepository) { ProjectListPresenter(projectRepository) }
    val projectState by produceState(initialValue = ProjectListUiState(), key1 = baseUrl) {
        value = presenter.load(baseUrl)
    }
    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDevice = devices.firstOrNull { it.deviceId == selectedDeviceId }
    val selectedProject = projectState.projects.firstOrNull { it.id == selectedProjectId }

    FlashTaskPage(
        devices = devices,
        projectState = projectState,
        selectedProjectId = selectedProjectId,
        flashProgress = flashProgress,
        errorMessage = errorMessage,
        lockedMessage = taskNavigationLockedMessage(owner),
        onRefresh = {
            scope.launch {
                runtime.refreshDevices()
            }
        },
        onStartFlash = {
            val device = selectedDevice ?: return@FlashTaskPage
            val project = selectedProject ?: return@FlashTaskPage
            scope.launch {
                runtime.startFlash(device, baseUrl, project, baudRate = project.baudRate)
            }
        },
        onCancelFlash = { runtime.cancelFlash() },
        onSelectProject = { selectedProjectId = it.id },
        owner = owner,
        connectionState = connectionState,
        selectedDeviceId = selectedDeviceId,
        onSelectDevice = { selectedDeviceId = it }
    )
}

@Composable
internal fun FlashTaskPage(
    devices: List<UsbSerialDevice>,
    projectState: ProjectListUiState,
    selectedProjectId: String?,
    flashProgress: FlashProgress?,
    errorMessage: String?,
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onStartFlash: () -> Unit,
    onCancelFlash: () -> Unit,
    onSelectProject: (ProjectSummary) -> Unit,
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    selectedDeviceId: String? = null,
    onSelectDevice: (String) -> Unit = {}
) {
    val selectedProject = projectState.projects.firstOrNull { it.id == selectedProjectId }
    val selectedDevice = devices.firstOrNull { it.deviceId == selectedDeviceId }

    TaskPageFrame(
        title = "Flash",
        subtitle = "Flash target: ${selectedDevice?.displayName ?: "No device selected"}",
        lockedMessage = lockedMessage
    ) {
        Text(
            "Selected project: ${selectedProject?.name ?: "No project selected"}",
            style = MaterialTheme.typography.bodyLarge
        )
        FlashProjectSection(
            projectState = projectState,
            selectedProjectId = selectedProjectId,
            onSelectProject = onSelectProject
        )
        TaskDeviceSelectorSection(
            taskName = "Flash",
            devices = devices,
            selectedDeviceId = selectedDeviceId,
            onSelectDevice = onSelectDevice
        )
        flashProgress?.let { progress ->
            Text("Flash phase: ${progress.phase}")
            Text("Flash progress: ${progress.percent}%")
            progress.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                Text("Detail: $detail")
            }
        }
        errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Button(
            onClick = onStartFlash,
            enabled = selectedDevice != null && selectedProject != null && owner == SessionOwner.None,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start flash")
        }
        OutlinedButton(
            onClick = onCancelFlash,
            enabled = owner == SessionOwner.Flash || connectionState == MonitorConnectionState.Flashing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel flash")
        }
        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Refresh USB devices")
        }
    }
}

@Composable
private fun TaskPageFrame(
    title: String,
    subtitle: String,
    lockedMessage: String?,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge)
        lockedMessage?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        content()
    }
}

@Composable
private fun TaskDeviceSelectorSection(
    taskName: String,
    devices: List<UsbSerialDevice>,
    selectedDeviceId: String?,
    onSelectDevice: (String) -> Unit
) {
    if (devices.isEmpty()) {
        Text("No USB serial devices found. Attach an OTG serial adapter and refresh.")
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        devices.forEach { device ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(device.displayName, style = MaterialTheme.typography.titleMedium)
                    Text("VID:PID ${device.vendorId}:${device.productId}")
                    Text("Permission granted: ${device.hasPermission}")
                    OutlinedButton(
                        onClick = { onSelectDevice(device.deviceId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (selectedDeviceId == device.deviceId) {
                                "$taskName uses ${device.displayName}"
                            } else {
                                "Select ${device.displayName} for $taskName"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashProjectSection(
    projectState: ProjectListUiState,
    selectedProjectId: String?,
    onSelectProject: (ProjectSummary) -> Unit
) {
    when {
        projectState.isLoading -> Text("Loading project artifacts...")
        projectState.errorMessage != null -> Text(
            projectState.errorMessage.orEmpty(),
            color = MaterialTheme.colorScheme.error
        )
        projectState.projects.isEmpty() -> Text("No projects available for flashing.")
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

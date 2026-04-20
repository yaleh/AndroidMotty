package com.example.androidmotty.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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

    TunnelTaskPage(
        devices = devices,
        lockedMessage = lockedMessage,
        onRefresh = onRefresh,
        onStartTunnel = onStartTunnel,
        onDisconnect = onDisconnect,
        tunnelDiagnostics = tunnelDiagnostics,
        owner = owner,
        connectionState = connectionState,
        selectedDeviceId = selectedDeviceId,
        onSelectDevice = { selectedDeviceId = it }
    )
}

@Composable
internal fun TunnelTaskPage(
    devices: List<UsbSerialDevice>,
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onStartTunnel: (UsbSerialDevice, Int) -> Unit,
    onDisconnect: () -> Unit,
    tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    selectedDeviceId: String? = null,
    onSelectDevice: (String) -> Unit = {}
) {
    var baudRateDraft by rememberSaveable { mutableStateOf("2000000") }
    val selectedDevice = devices.firstOrNull { it.deviceId == selectedDeviceId }
    val baudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 }

    TaskPageFrame(
        title = "Tunnel",
        subtitle = "Route the selected serial session into the MOTTY websocket transport."
    ) {
        TaskHero(title = "Tunnel")
        TaskCard(
            title = "Serial target",
            subtitle = lockedMessage ?: connectionSummary(owner, connectionState)
        ) {
            MetricRow(
                formatDeviceIdentity(selectedDevice),
                "Baud ${baudRateDraft}",
                if (owner == SessionOwner.None) "Unlocked" else "Locked"
            )
            TaskDeviceSelectorSection(
                taskName = "Tunnel",
                devices = devices,
                selectedDeviceId = selectedDeviceId,
                onSelectDevice = onSelectDevice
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
        }
        TaskCard(
            title = "Tunnel link",
            subtitle = null
        ) {
            TunnelDiagnosticsSection(tunnelDiagnostics = tunnelDiagnostics)
            TaskPrimaryButton(
                text = "Start tunnel",
                enabled = selectedDevice != null && baudRate != null && owner == SessionOwner.None,
                onClick = {
                    val device = selectedDevice ?: return@TaskPrimaryButton
                    val selectedBaudRate = baudRate ?: return@TaskPrimaryButton
                    onStartTunnel(device, selectedBaudRate)
                }
            )
            TaskSecondaryButton(
                text = "Disconnect tunnel",
                enabled = owner == SessionOwner.Tunnel || connectionState == MonitorConnectionState.ReconnectingTunnel,
                onClick = onDisconnect
            )
            TaskSecondaryButton(text = "Refresh USB devices", onClick = onRefresh)
        }
    }
}

@Composable
private fun TunnelDiagnosticsSection(tunnelDiagnostics: TunnelDiagnostics) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricRow(
            "In ${tunnelDiagnostics.inboundFrames}/${tunnelDiagnostics.inboundBytes}B",
            "Out ${tunnelDiagnostics.outboundFrames}/${tunnelDiagnostics.outboundBytes}B"
        )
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
        subtitle = "Compact the project, target, and progress story into one mobile execution surface."
    ) {
        TaskHero(title = "Flash")
        TaskCard(
            title = "Serial target",
            subtitle = lockedMessage ?: connectionSummary(owner, connectionState)
        ) {
            MetricRow(
                formatDeviceIdentity(selectedDevice),
                selectedProject?.chip?.uppercase() ?: "No project",
                if (selectedProject == null) "Pending" else "Ready"
            )
            TaskDeviceSelectorSection(
                taskName = "Flash",
                devices = devices,
                selectedDeviceId = selectedDeviceId,
                onSelectDevice = onSelectDevice
            )
        }
        TaskCard(
            title = "Project readiness",
            subtitle = "Selected project: ${selectedProject?.name ?: "No project selected"}"
        ) {
            FlashProjectSection(
                projectState = projectState,
                selectedProjectId = selectedProjectId,
                onSelectProject = onSelectProject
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
            TaskPrimaryButton(
                text = "Start flash",
                enabled = selectedDevice != null && selectedProject != null && owner == SessionOwner.None,
                onClick = onStartFlash
            )
            TaskSecondaryButton(
                text = "Cancel flash",
                enabled = owner == SessionOwner.Flash || connectionState == MonitorConnectionState.Flashing,
                onClick = onCancelFlash
            )
            TaskSecondaryButton(text = "Refresh USB devices", onClick = onRefresh)
        }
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
            SelectableDeviceCard(
                title = device.displayName,
                supporting = "VID:PID ${device.vendorId}:${device.productId}  Perm ${device.hasPermission}",
                selected = selectedDeviceId == device.deviceId,
                actionLabel = if (selectedDeviceId == device.deviceId) {
                    "$taskName uses ${device.displayName}"
                } else {
                    "Select ${device.displayName} for $taskName"
                },
                onClick = { onSelectDevice(device.deviceId) }
            )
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
                SelectableDeviceCard(
                    title = project.name,
                    supporting = "Chip ${project.chip}  Artifacts ${project.firmwareCount}",
                    selected = selectedProjectId == project.id,
                    actionLabel = if (selectedProjectId == project.id) {
                        "Selected for flashing"
                    } else {
                        "Select for flashing"
                    },
                    onClick = { onSelectProject(project) }
                )
            }
        }
    }
}

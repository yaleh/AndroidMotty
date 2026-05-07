package com.example.androidmotty.app.task

import com.example.androidmotty.app.shell.AppShell
import com.example.androidmotty.app.debug.ScreenReviewState
import com.example.androidmotty.app.flash.FlashProjectSelection
import com.example.androidmotty.app.flash.LocalFlashPackageUiState
import com.example.androidmotty.app.navigation.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.androidmotty.feature.projects.ProjectDataSource
import com.example.androidmotty.feature.projects.ProjectListPresenter
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.data.api.TunnelSessionDto
import com.example.androidmotty.usb.FlashProgress
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.TunnelDiagnostics
import com.example.androidmotty.usb.TunnelEventEntry
import com.example.androidmotty.usb.UsbSerialDevice
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PackageDownloadUiState(
    val isDownloading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

internal object EndpointPresentation {
    fun compactLabel(endpointLabel: String): String {
        val normalized = endpointLabel.trim()
        if (normalized.isBlank()) return "No endpoint configured"
        return runCatching {
            val uri = URI(normalized)
            val host = uri.host ?: return normalized
            val port = if (uri.port >= 0) ":${uri.port}" else ""
            "$host$port"
        }.getOrDefault(normalized)
    }
}

@Composable
internal fun TunnelTaskPage(
    devices: List<UsbSerialDevice>,
    endpointLabel: String,
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onEditEndpoint: () -> Unit,
    onStartTunnel: (UsbSerialDevice, Int) -> Unit,
    onDisconnect: () -> Unit,
    tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    tunnelSession: TunnelSessionDto? = null,
    onClearTunnelEvents: () -> Unit = {},
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    showPrimaryAction: Boolean = true
) {
    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(devices.firstOrNull()?.deviceId) }
    var baudRateDraft by rememberSaveable { mutableStateOf("2000000") }

    TunnelTaskPage(
        devices = devices,
        endpointLabel = endpointLabel,
        lockedMessage = lockedMessage,
        onRefresh = onRefresh,
        onEditEndpoint = onEditEndpoint,
        onStartTunnel = onStartTunnel,
        onDisconnect = onDisconnect,
        tunnelDiagnostics = tunnelDiagnostics,
        tunnelSession = tunnelSession,
        onClearTunnelEvents = onClearTunnelEvents,
        owner = owner,
        connectionState = connectionState,
        selectedDeviceId = selectedDeviceId,
        onSelectDevice = { selectedDeviceId = it },
        baudRateDraft = baudRateDraft,
        onBaudRateDraftChange = { baudRateDraft = it },
        showPrimaryAction = showPrimaryAction
    )
}

@Composable
internal fun TunnelTaskPage(
    devices: List<UsbSerialDevice>,
    endpointLabel: String,
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onEditEndpoint: () -> Unit = {},
    onStartTunnel: (UsbSerialDevice, Int) -> Unit,
    onDisconnect: () -> Unit,
    tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    tunnelSession: TunnelSessionDto? = null,
    onClearTunnelEvents: () -> Unit = {},
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    selectedDeviceId: String? = null,
    onSelectDevice: (String) -> Unit = {},
    baudRateDraft: String = "2000000",
    onBaudRateDraftChange: (String) -> Unit = {},
    showPrimaryAction: Boolean = true
) {
    val effectiveSelectedDeviceId = resolveSelectedDeviceId(devices, selectedDeviceId)
    val selectedDevice = devices.firstOrNull { it.deviceId == effectiveSelectedDeviceId }
    val baudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 }
    val actionModel = AppShell.tunnelPrimaryActionModel(
        selectedDevice = selectedDevice,
        selectedBaudRate = baudRate,
        owner = owner,
        connectionState = connectionState
    )

    TaskPageFrame(
        title = "Tunnel",
        subtitle = "Bridge the selected serial device into the configured MOTTY tunnel."
    ) {
        CompactDevicePanel(
            tag = "tunnel_device_panel",
            devices = devices,
            selectedDevice = selectedDevice,
            selectedDeviceId = effectiveSelectedDeviceId,
            baudRateDraft = baudRateDraft,
            onBaudRateDraftChange = onBaudRateDraftChange,
            baudEditable = owner != SessionOwner.Tunnel &&
                connectionState != MonitorConnectionState.Tunneling &&
                connectionState != MonitorConnectionState.ReconnectingTunnel,
            baudTag = "tunnel_baud_input",
            explicitStatusMessage = lockedMessage,
            onSelectDevice = onSelectDevice,
            onRefresh = onRefresh
        )
        EndpointContextPanel(
            endpointLabel = endpointLabel,
            onEditEndpoint = onEditEndpoint,
            modifier = Modifier.testTag("tunnel_endpoint_panel")
        )
        TunnelInfoPanel(
            tunnelSession = tunnelSession,
            modifier = Modifier.testTag("tunnel_info_panel")
        )
        TunnelStatusPanel(
            tunnelDiagnostics = tunnelDiagnostics,
            onClearTunnelEvents = onClearTunnelEvents,
            modifier = Modifier.testTag("tunnel_status_panel")
        )
        if (showPrimaryAction) {
            TaskPrimaryButton(
                text = actionModel.text,
                enabled = actionModel.enabled,
                destructive = actionModel.text == "Disconnect",
                modifier = Modifier.testTag("tunnel_primary_action"),
                onClick = {
                    if (actionModel.text == "Disconnect") {
                        onDisconnect()
                    } else {
                        val device = selectedDevice ?: return@TaskPrimaryButton
                        val selectedBaudRate = baudRate ?: return@TaskPrimaryButton
                        onStartTunnel(device, selectedBaudRate)
                    }
                }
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
    onEditEndpoint: () -> Unit = {},
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    showPrimaryAction: Boolean = true
) {
    val presenter = remember(projectRepository) { ProjectListPresenter(projectRepository) }
    val projectState by produceState(initialValue = ProjectListUiState(), key1 = baseUrl) {
        value = presenter.load(baseUrl)
    }
    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(devices.firstOrNull()?.deviceId) }
    var selection by remember { mutableStateOf<FlashProjectSelection?>(null) }
    var baudRateDraft by rememberSaveable { mutableStateOf("2000000") }
    LaunchedEffect(projectState.projects) {
        selection = AppShell.resolveFlashSelection(
            currentSelection = selection,
            projects = projectState.projects,
            reviewState = ScreenReviewState.Runtime
        )
    }
    LaunchedEffect(selection, projectState.projects) {
        baudRateDraft = when (val current = selection) {
            is FlashProjectSelection.Local -> when (val packageState = current.packageState) {
                is LocalFlashPackageUiState.Ready -> packageState.flashPackage.baudRate.toString()
                else -> baudRateDraft
            }
            is FlashProjectSelection.Remote -> {
                projectState.projects.firstOrNull { it.id == current.projectId }?.baudRate?.toString() ?: baudRateDraft
            }
            null -> baudRateDraft
        }
    }

    FlashTaskPage(
        devices = devices,
        endpointLabel = baseUrl,
        projectState = projectState,
        selection = selection,
        flashProgress = flashProgress,
        errorMessage = errorMessage,
        onEditEndpoint = onEditEndpoint,
        lockedMessage = taskNavigationLockedMessage(owner),
        onRefresh = {
            scope.launch {
                runtime.refreshDevices()
            }
        },
        onRefreshProjects = {},
        onStartFlash = {
            val device = devices.firstOrNull { it.deviceId == selectedDeviceId } ?: return@FlashTaskPage
            val projectId = (selection as? FlashProjectSelection.Remote)?.projectId ?: return@FlashTaskPage
            val project = projectState.projects.firstOrNull { it.id == projectId } ?: return@FlashTaskPage
            val selectedBaudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 } ?: return@FlashTaskPage
            scope.launch {
                runtime.startFlash(device, baseUrl, project, baudRate = selectedBaudRate)
            }
        },
        onCancelFlash = { runtime.cancelFlash() },
        onSelectProject = { selection = FlashProjectSelection.Remote(it.id) },
        onSelectLocalPackage = {},
        owner = owner,
        connectionState = connectionState,
        selectedDeviceId = selectedDeviceId,
        onSelectDevice = { selectedDeviceId = it },
        baudRateDraft = baudRateDraft,
        onBaudRateDraftChange = { baudRateDraft = it },
        showPrimaryAction = showPrimaryAction
    )
}

@Composable
internal fun FlashTaskPage(
    devices: List<UsbSerialDevice>,
    endpointLabel: String,
    projectState: ProjectListUiState,
    selectedProjectId: String?,
    flashProgress: FlashProgress?,
    errorMessage: String?,
    onEditEndpoint: () -> Unit = {},
    packageDownloadState: PackageDownloadUiState = PackageDownloadUiState(),
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onRefreshProjects: () -> Unit = {},
    onStartFlash: () -> Unit,
    onDownloadPackage: () -> Unit = {},
    onCancelFlash: () -> Unit,
    onSelectProject: (ProjectSummary) -> Unit,
    onOpenSourcePicker: () -> Unit = {},
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    selectedDeviceId: String? = null,
    onSelectDevice: (String) -> Unit = {},
    baudRateDraft: String = "2000000",
    onBaudRateDraftChange: (String) -> Unit = {},
    showPrimaryAction: Boolean = true
) {
    FlashTaskPage(
        devices = devices,
        endpointLabel = endpointLabel,
        projectState = projectState,
        selection = selectedProjectId?.let(FlashProjectSelection::Remote),
        flashProgress = flashProgress,
        errorMessage = errorMessage,
        onEditEndpoint = onEditEndpoint,
        packageDownloadState = packageDownloadState,
        lockedMessage = lockedMessage,
        onRefresh = onRefresh,
        onRefreshProjects = onRefreshProjects,
        onStartFlash = onStartFlash,
        onDownloadPackage = onDownloadPackage,
        onCancelFlash = onCancelFlash,
        onSelectProject = onSelectProject,
        onSelectLocalPackage = {},
        onOpenSourcePicker = onOpenSourcePicker,
        owner = owner,
        connectionState = connectionState,
        selectedDeviceId = selectedDeviceId,
        onSelectDevice = onSelectDevice,
        baudRateDraft = baudRateDraft,
        onBaudRateDraftChange = onBaudRateDraftChange,
        showPrimaryAction = showPrimaryAction
    )
}

@Composable
internal fun FlashTaskPage(
    devices: List<UsbSerialDevice>,
    endpointLabel: String,
    projectState: ProjectListUiState,
    selection: FlashProjectSelection?,
    flashProgress: FlashProgress?,
    errorMessage: String?,
    onEditEndpoint: () -> Unit = {},
    packageDownloadState: PackageDownloadUiState = PackageDownloadUiState(),
    lockedMessage: String?,
    onRefresh: () -> Unit,
    onRefreshProjects: () -> Unit = {},
    onStartFlash: () -> Unit,
    onDownloadPackage: () -> Unit = {},
    onCancelFlash: () -> Unit,
    onSelectProject: (ProjectSummary) -> Unit,
    onSelectLocalPackage: () -> Unit,
    onOpenSourcePicker: () -> Unit = {},
    owner: SessionOwner = SessionOwner.None,
    connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    selectedDeviceId: String? = null,
    onSelectDevice: (String) -> Unit = {},
    baudRateDraft: String = "2000000",
    onBaudRateDraftChange: (String) -> Unit = {},
    showPrimaryAction: Boolean = true
) {
    val selectedProject = projectState.projects.firstOrNull {
        it.id == (selection as? FlashProjectSelection.Remote)?.projectId
    }
    val localPackageState = (selection as? FlashProjectSelection.Local)?.packageState
    val effectiveSelectedDeviceId = resolveSelectedDeviceId(devices, selectedDeviceId)
    val selectedDevice = devices.firstOrNull { it.deviceId == effectiveSelectedDeviceId }
    val selectedBaudRate = baudRateDraft.toIntOrNull()?.takeIf { it > 0 }
    val actionModel = AppShell.flashPrimaryActionModel(
        selectedDevice = selectedDevice,
        selectedBaudRate = selectedBaudRate,
        isFlashReady = selectedProject?.isFlashReady == true ||
            localPackageState is LocalFlashPackageUiState.Ready,
        owner = owner,
        connectionState = connectionState
    )

    TaskPageFrame(
        title = "Flash",
        subtitle = "Keep project readiness, artifact visibility, and execution status inside one task surface."
    ) {
        CompactDevicePanel(
            tag = "flash_device_panel",
            devices = devices,
            selectedDevice = selectedDevice,
            selectedDeviceId = effectiveSelectedDeviceId,
            baudRateDraft = baudRateDraft,
            onBaudRateDraftChange = onBaudRateDraftChange,
            baudEditable = owner != SessionOwner.Flash &&
                connectionState != MonitorConnectionState.Flashing,
            baudTag = "flash_baud_input",
            explicitStatusMessage = lockedMessage,
            onSelectDevice = onSelectDevice,
            onRefresh = onRefresh
        )
        EndpointContextPanel(
            endpointLabel = endpointLabel,
            onEditEndpoint = onEditEndpoint,
            modifier = Modifier.testTag("flash_endpoint_panel")
        )
        FlashProjectPanel(
            projectState = projectState,
            selection = selection,
            selectedProject = selectedProject,
            localPackageState = localPackageState,
            flashProgress = flashProgress,
            errorMessage = errorMessage,
            packageDownloadState = packageDownloadState,
            onOpenSourcePicker = onOpenSourcePicker,
            onDownloadPackage = onDownloadPackage,
            onRefreshProjects = onRefreshProjects,
            modifier = Modifier.testTag("flash_project_panel")
        )
        if (showPrimaryAction) {
            TaskPrimaryButton(
                text = actionModel.text,
                enabled = actionModel.enabled,
                destructive = actionModel.text == "Cancel flash",
                modifier = Modifier.testTag("flash_primary_action"),
                onClick = {
                    if (actionModel.text == "Cancel flash") {
                        onCancelFlash()
                    } else {
                        onStartFlash()
                    }
                }
            )
        }
    }
}

@Composable
private fun CompactDevicePanel(
    tag: String,
    devices: List<UsbSerialDevice>,
    selectedDevice: UsbSerialDevice?,
    selectedDeviceId: String?,
    baudRateDraft: String,
    onBaudRateDraftChange: (String) -> Unit,
    baudEditable: Boolean,
    baudTag: String,
    explicitStatusMessage: String?,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val status = deviceCardStatus(
        devices = devices,
        selectedDevice = selectedDevice,
        explicitMessage = explicitStatusMessage
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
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
                    modifier = Modifier.size(24.dp)
                )
                DeviceSelectorField(
                    devices = devices,
                    selectedDevice = selectedDevice,
                    onSelectDevice = onSelectDevice,
                    tag = tag.replace("_panel", "_selector"),
                    modifier = Modifier.weight(1f)
                )
                CompactBaudField(
                    value = baudRateDraft,
                    onValueChange = onBaudRateDraftChange,
                    enabled = baudEditable,
                    tag = baudTag,
                    modifier = Modifier.weight(0.72f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactPermissionStatus(
                    granted = status.granted,
                    message = status.message
                )
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh devices"
                    )
                }
            }
        }
    }
}

@Composable
internal fun DeviceSelectorField(
    devices: List<UsbSerialDevice>,
    selectedDevice: UsbSerialDevice?,
    onSelectDevice: (String) -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        CompactPanelField(
            text = formatDeviceIdentity(selectedDevice),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag),
            onClick = {
                if (devices.isNotEmpty()) {
                    expanded = true
                }
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(320.dp)
        ) {
            devices.forEach { device ->
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = formatDeviceDisplayName(device),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = formatDeviceSupportLine(device),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectDevice(device.deviceId)
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactBaudField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    tag: String,
    modifier: Modifier = Modifier
) {
    BaudRateSelector(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        tag = tag,
        modifier = modifier
    )
}

@Composable
private fun CompactPanelField(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = if (onClick == null) {
            modifier
        } else {
            modifier.clickable(onClick = onClick)
        },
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
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Open selector",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactPermissionStatus(
    granted: Boolean,
    message: String
) {
    val accent = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
private fun EndpointContextPanel(
    endpointLabel: String,
    onEditEndpoint: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fullEndpointLabel = endpointLabel.trim()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.SettingsEthernet,
                contentDescription = "Service endpoint",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = fullEndpointLabel.ifBlank { "No endpoint configured" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onEditEndpoint,
                modifier = Modifier.testTag("endpoint_edit_action")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Edit endpoint"
                )
            }
        }
    }
}

@Composable
private fun TunnelInfoPanel(
    tunnelSession: TunnelSessionDto?,
    modifier: Modifier = Modifier
) {
    if (tunnelSession == null) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val title = tunnelSession.slavePath.ifBlank { tunnelSession.tunnelId.take(8) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (expanded) {
                    Text(
                        text = "Copy All",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable {
                                val text = buildString {
                                    appendLine("Tunnel ID: ${tunnelSession.tunnelId}")
                                    appendLine("Link Path: ${tunnelSession.linkPath}")
                                    appendLine("Slave Path: ${tunnelSession.slavePath}")
                                    appendLine("Created: ${dateFormat.format(Date((tunnelSession.createdAt * 1000).toLong()))}")
                                    appendLine("State: ${tunnelSession.state}")
                                }
                                clipboardManager.setText(AnnotatedString(text.trimEnd()))
                            }
                            .padding(start = 8.dp)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ArrowDropDown else Icons.Filled.ArrowDropDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TunnelInfoRow("Tunnel ID", tunnelSession.tunnelId)
                    TunnelInfoRow("Link Path", tunnelSession.linkPath.ifBlank { "—" })
                    TunnelInfoRow("Slave Path", tunnelSession.slavePath.ifBlank { "—" })
                    TunnelInfoRow("Created", dateFormat.format(Date((tunnelSession.createdAt * 1000).toLong())))
                    TunnelInfoRow("State", tunnelSession.state)
                }
            }
        }
    }
}

@Composable
private fun TunnelInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(90.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TunnelStatusPanel(
    tunnelDiagnostics: TunnelDiagnostics,
    onClearTunnelEvents: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val events = tunnelDiagnostics.events
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LaunchedEffect(events.size) {
        if (events.isNotEmpty()) listState.animateScrollToItem(events.size - 1)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricRow(
                "In ${tunnelDiagnostics.inboundFrames}/${tunnelDiagnostics.inboundBytes}B",
                "Out ${tunnelDiagnostics.outboundFrames}/${tunnelDiagnostics.outboundBytes}B"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Events",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Copy",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable {
                            val text = events.joinToString("\n") { entry ->
                                val ts = timeFormat.format(Date(entry.tsMs))
                                val prefix = if (entry.level == TunnelEventEntry.Level.ERROR) "ERROR " else ""
                                "[$ts] $prefix${entry.message}"
                            }
                            clipboardManager.setText(AnnotatedString(text))
                        }
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { onClearTunnelEvents() }
                        .padding(start = 8.dp)
                )
            }
            if (events.isEmpty()) {
                Text(
                    text = "No tunnel activity yet",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(events) { entry ->
                        val color = when (entry.level) {
                            TunnelEventEntry.Level.ERROR -> MaterialTheme.colorScheme.error
                            TunnelEventEntry.Level.WARN -> MaterialTheme.colorScheme.onSurfaceVariant
                            TunnelEventEntry.Level.INFO -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = "${timeFormat.format(Date(entry.tsMs))} ${entry.message}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = color
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashProjectPanel(
    projectState: ProjectListUiState,
    selection: FlashProjectSelection?,
    selectedProject: ProjectSummary?,
    localPackageState: LocalFlashPackageUiState?,
    flashProgress: FlashProgress?,
    errorMessage: String?,
    packageDownloadState: PackageDownloadUiState,
    onOpenSourcePicker: () -> Unit,
    onDownloadPackage: () -> Unit,
    onRefreshProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = "Project selector",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                CompactPanelField(
                    text = when {
                        selectedProject != null -> selectedProject.name
                        localPackageState is LocalFlashPackageUiState.Ready -> {
                            "Local: ${localPackageState.flashPackage.packageName}"
                        }
                        localPackageState is LocalFlashPackageUiState.Picking -> "Selecting local package..."
                        localPackageState is LocalFlashPackageUiState.Validating -> "Validating local package..."
                        localPackageState is LocalFlashPackageUiState.Invalid -> "Local package invalid"
                        projectState.projects.isEmpty() -> "No project available"
                        else -> "Select project"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("flash_project_selector_field"),
                    onClick = onOpenSourcePicker
                )
                IconButton(
                    onClick = onRefreshProjects,
                    modifier = Modifier.testTag("flash_project_refresh_action")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh projects"
                    )
                }
            }
            when {
                projectState.isLoading -> {
                    Text("Loading project artifacts...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                projectState.errorMessage != null -> {
                    Text(
                        projectState.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                localPackageState is LocalFlashPackageUiState.Ready -> {
                    val flashPackage = localPackageState.flashPackage
                    FlashProgressPanel(
                        flashProgress = flashProgress,
                        errorMessage = errorMessage,
                        modifier = Modifier.testTag("flash_progress_panel")
                    )
                    Text(
                        "Artifacts: ${flashPackage.firmware.size}    Erase: ${flashPackage.erase}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusLine(text = "Local package: ${flashPackage.packageName}")
                    StatusLine(text = "Project: ${flashPackage.projectName}")
                    StatusLine(
                        text = AppShell.flashTargetSummary(
                            chip = flashPackage.chip,
                            family = flashPackage.family ?: flashPackage.assets.family,
                            baudRate = flashPackage.baudRate
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        flashPackage.firmware.forEach { artifact ->
                            FirmwareArtifactLine(
                                label = artifact.name,
                                file = artifact.file,
                                addr = artifact.addr
                            )
                        }
                    }
                }
                localPackageState is LocalFlashPackageUiState.Picking -> {
                    Text("Waiting for local package selection...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                localPackageState is LocalFlashPackageUiState.Validating -> {
                    Text("Validating local package...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                localPackageState is LocalFlashPackageUiState.Invalid -> {
                    Text(
                        text = localPackageState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                selectedProject == null -> {
                    if (projectState.projects.isNotEmpty()) {
                        Text("Select project", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    AppShell.flashBlockedMessage(selectedProject)?.let { blockedMessage ->
                        Text(
                            blockedMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp)
                        )
                    }
                    Text(
                        "Artifacts: ${selectedProject.firmwareCount}    Erase: ${selectedProject.erase}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlashProgressPanel(
                        flashProgress = flashProgress,
                        errorMessage = errorMessage,
                        modifier = Modifier.testTag("flash_progress_panel")
                    )
                    StatusLine(
                        text = "Package: ${selectedProject.packageInfo.filename}",
                    )
                    StatusLine(
                        text = AppShell.flashTargetSummary(
                            chip = selectedProject.chip,
                            family = selectedProject.family,
                            baudRate = selectedProject.baudRate
                        )
                    )
                    selectedProject.revision?.takeIf { it.isNotBlank() }?.let { revision ->
                        StatusLine(text = "Revision: $revision")
                    }
                    if (!selectedProject.packageInfo.available && selectedProject.packageInfo.reason.isNotBlank()) {
                        Text(
                            text = selectedProject.packageInfo.reason,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TaskSecondaryButton(
                        text = if (packageDownloadState.isDownloading) {
                            "Downloading package..."
                        } else {
                            "Download package"
                        },
                        enabled = selectedProject.packageInfo.available && !packageDownloadState.isDownloading,
                        modifier = Modifier.testTag("flash_download_package_action"),
                        onClick = onDownloadPackage
                    )
                    packageDownloadState.statusMessage?.takeIf { it.isNotBlank() }?.let { message ->
                        StatusLine(text = message)
                    }
                    packageDownloadState.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedProject.firmware.forEach { artifact ->
                            FirmwareArtifactLine(
                                label = artifact.name,
                                file = artifact.file,
                                addr = artifact.addr,
                                sizeBytes = artifact.sizeBytes,
                                modifiedAt = artifact.modifiedAt,
                                sha256 = artifact.sha256
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirmwareArtifactLine(
    label: String,
    file: String,
    addr: String?,
    sizeBytes: Long? = null,
    modifiedAt: String? = null,
    sha256: String? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(text = file, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = addr ?: "-",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            sizeBytes?.let { bytes ->
                Text(
                    text = "Size ${formatArtifactBytes(bytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            modifiedAt?.takeIf { it.isNotBlank() }?.let { updatedAt ->
                Text(
                    text = "Updated $updatedAt",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sha256?.takeIf { it.isNotBlank() }?.let { digest ->
                Text(
                    text = "SHA256 $digest",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatArtifactBytes(sizeBytes: Long): String {
    return "${sizeBytes} B"
}

@Composable
private fun FlashProgressPanel(
    flashProgress: FlashProgress?,
    errorMessage: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (flashProgress == null) {
                StatusLine(text = errorMessage ?: "Waiting for flash run")
            } else {
                LinearProgressIndicator(
                    progress = { flashProgress.percent.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                StatusLine(
                    text = buildString {
                        append(flashProgress.phase.replaceFirstChar { it.uppercase() })
                        append(" ${flashProgress.percent}%")
                        flashProgress.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                            append(" · ")
                            append(detail)
                        }
                    }
                )
            }
            errorMessage?.takeIf { it.isNotBlank() && flashProgress != null }?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatusLine(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

package com.example.androidmotty.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.androidmotty.data.api.CachedFirmwareArtifactSource
import com.example.androidmotty.data.api.FileBinaryAssetCache
import com.example.androidmotty.data.api.FirmwareArtifactDownloader
import com.example.androidmotty.data.api.OkHttpTunnelClient
import com.example.androidmotty.data.api.HttpMottyApi
import com.example.androidmotty.config.ServiceConfig
import com.example.androidmotty.config.ServiceConfigStore
import com.example.androidmotty.feature.monitor.MonitorPrimaryAction
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.feature.projects.ProjectRepository
import com.example.androidmotty.usb.Bl61xFlashProgrammer
import com.example.androidmotty.usb.AndroidUsbSerialManager
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import okhttp3.OkHttpClient
import kotlinx.coroutines.launch

object AppShell {
    fun startDestination(baseUrl: String?, debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()): String {
        debugLaunchRequest.route?.let { return it }
        return if (baseUrl.isNullOrBlank()) {
            AppDestination.Config.route
        } else {
            AppDestination.Monitor.route
        }
    }

    fun effectiveBaseUrl(
        persistedBaseUrl: String?,
        debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()
    ): String? = debugLaunchRequest.baseUrlOverride ?: persistedBaseUrl
}

@Composable
fun AppShell(
    serviceConfigStore: ServiceConfigStore,
    debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()
) {
    val navController = rememberNavController()
    val navBackStackEntry = navController.currentBackStackEntryAsState()
    val context = LocalContext.current
    val persistedBaseUrl = remember { mutableStateOf(serviceConfigStore.loadBaseUrl()) }
    val currentBaseUrl = remember {
        mutableStateOf(
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = persistedBaseUrl.value,
                debugLaunchRequest = debugLaunchRequest
            )
        )
    }
    val httpClient = remember { OkHttpClient() }
    val projectRepository = remember {
        ProjectRepository(api = HttpMottyApi(client = httpClient))
    }
    val usbSerialManager = remember { AndroidUsbSerialManager(context = context) }
    val tunnelClient = remember { OkHttpTunnelClient(httpClient) }
    val firmwareArtifactSource = remember {
        CachedFirmwareArtifactSource(
            FirmwareArtifactDownloader(
                fetcher = com.example.androidmotty.data.api.OkHttpBinaryAssetFetcher(httpClient),
                cache = FileBinaryAssetCache(context.cacheDir.resolve("firmware-artifacts"))
            )
        )
    }
    val flashProgrammer = remember { Bl61xFlashProgrammer() }
    val runtime = remember(usbSerialManager, tunnelClient, firmwareArtifactSource, flashProgrammer) {
        MonitorSessionRuntime(
            manager = usbSerialManager,
            tunnelClient = tunnelClient,
            firmwareArtifactSource = firmwareArtifactSource,
            flashProgrammer = flashProgrammer
        )
    }
    val runtimeState by runtime.stateFlow.collectAsState()
    val scope = rememberCoroutineScope()
    val effectiveBaseUrlSource = if (debugLaunchRequest.baseUrlOverride != null) {
        "debug_override"
    } else {
        "persisted"
    }

    LaunchedEffect(
        debugLaunchRequest.route,
        debugLaunchRequest.baseUrlOverride,
        persistedBaseUrl.value
    ) {
        currentBaseUrl.value = AppShell.effectiveBaseUrl(
            persistedBaseUrl = persistedBaseUrl.value,
            debugLaunchRequest = debugLaunchRequest
        )
        debugLaunchRequest.route?.let { route ->
            if (navController.currentDestination?.route != route) {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(navBackStackEntry.value?.destination?.route, currentBaseUrl.value, effectiveBaseUrlSource) {
        DebugDiagnostics.updateRoute(
            currentRoute = navBackStackEntry.value?.destination?.route,
            effectiveBaseUrl = currentBaseUrl.value,
            effectiveBaseUrlSource = effectiveBaseUrlSource
        )
    }

    LaunchedEffect(runtimeState.tunnelDiagnostics) {
        val diagnostics = runtimeState.tunnelDiagnostics
        DebugDiagnostics.updateTunnelState(
            inboundFrames = diagnostics.inboundFrames,
            inboundBytes = diagnostics.inboundBytes,
            outboundFrames = diagnostics.outboundFrames,
            outboundBytes = diagnostics.outboundBytes,
            lastEvent = diagnostics.lastEvent,
            lastError = diagnostics.lastError
        )
    }

    LaunchedEffect(runtime) {
        runtime.refreshDevices()
    }

    NavHost(
        navController = navController,
        startDestination = AppShell.startDestination(currentBaseUrl.value, debugLaunchRequest)
    ) {
        composable(AppDestination.Config.route) {
            ServiceConfigRoute(
                initialValue = currentBaseUrl.value.orEmpty(),
                onSave = { baseUrl ->
                    serviceConfigStore.saveBaseUrl(baseUrl)
                    persistedBaseUrl.value = baseUrl
                    currentBaseUrl.value = baseUrl
                    navController.navigate(AppDestination.Monitor.route) {
                        popUpTo(AppDestination.Config.route) { inclusive = true }
                    }
                }
            )
        }
        composable(AppDestination.Monitor.route) {
            val monitorState = if (debugLaunchRequest.monitorReviewState == MonitorReviewState.Prototype) {
                prototypeMonitorReviewState()
            } else {
                runtimeState
            }
            val selectedMonitorDeviceId = remember(monitorState.availableDevices) {
                mutableStateOf(monitorState.availableDevices.firstOrNull()?.deviceId)
            }
            val selectedMonitorDevice = monitorState.availableDevices.firstOrNull {
                it.deviceId == selectedMonitorDeviceId.value
            }
            val canDisconnectMonitor = monitorState.connectionState == MonitorConnectionState.Monitoring ||
                monitorState.connectionState == MonitorConnectionState.Connecting ||
                monitorState.connectionState == MonitorConnectionState.Tunneling ||
                monitorState.connectionState == MonitorConnectionState.Flashing ||
                monitorState.connectionState == MonitorConnectionState.ReconnectingTunnel
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = runtimeState.owner,
                baseUrl = currentBaseUrl.value,
                onOpenSettings = {
                    navController.navigate(AppDestination.Config.route) {
                        launchSingleTop = true
                    }
                },
                onNavigate = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                },
                bottomAction = {
                    MonitorPrimaryAction(
                        canDisconnect = canDisconnectMonitor,
                        selectedDevice = selectedMonitorDevice,
                        onConnect = { device ->
                            if (debugLaunchRequest.monitorReviewState != MonitorReviewState.Prototype) {
                                scope.launch {
                                    runtime.connectMonitor(device, baudRate = 2_000_000)
                                }
                            }
                        },
                        onDisconnect = {
                            if (debugLaunchRequest.monitorReviewState != MonitorReviewState.Prototype) {
                                runtime.disconnect()
                            }
                        }
                    )
                }
            ) {
                if (debugLaunchRequest.monitorReviewState == MonitorReviewState.Prototype) {
                    UsbMonitorScreen(
                        state = monitorState,
                        onBack = {},
                        onRefresh = {},
                        onConnect = { _ -> },
                        onDisconnect = {},
                        onSendMonitorInput = {},
                        onSetMonitorLineEnding = { _ -> },
                        selectedDeviceIdOverride = selectedMonitorDeviceId.value,
                        onSelectedDeviceIdChange = { selectedMonitorDeviceId.value = it },
                        baudLabel = "115200",
                        showPrimaryAction = false
                    )
                } else {
                    UsbMonitorScreen(
                        runtime = runtime,
                        onBack = {},
                        selectedDeviceIdOverride = selectedMonitorDeviceId.value,
                        onSelectedDeviceIdChange = { selectedMonitorDeviceId.value = it },
                        showPrimaryAction = false
                    )
                }
            }
        }
        composable(AppDestination.Tunnel.route) {
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = runtimeState.owner,
                baseUrl = currentBaseUrl.value,
                onOpenSettings = {
                    navController.navigate(AppDestination.Config.route) {
                        launchSingleTop = true
                    }
                },
                onNavigate = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            ) {
                TunnelTaskPage(
                    devices = runtimeState.availableDevices,
                    lockedMessage = taskNavigationLockedMessage(runtimeState.owner),
                    onRefresh = {
                        scope.launch {
                            runtime.refreshDevices()
                        }
                    },
                    onStartTunnel = { device, baudRate ->
                        scope.launch {
                            runtime.connectTunnel(device, currentBaseUrl.value.orEmpty(), baudRate = baudRate)
                        }
                    },
                    onDisconnect = { runtime.disconnect() },
                    tunnelDiagnostics = runtimeState.tunnelDiagnostics,
                    owner = runtimeState.owner,
                    connectionState = runtimeState.connectionState
                )
            }
        }
        composable(AppDestination.Flash.route) {
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = runtimeState.owner,
                baseUrl = currentBaseUrl.value,
                onOpenSettings = {
                    navController.navigate(AppDestination.Config.route) {
                        launchSingleTop = true
                    }
                },
                onNavigate = { route ->
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            ) {
                FlashTaskPage(
                    runtime = runtime,
                    projectRepository = projectRepository,
                    baseUrl = currentBaseUrl.value.orEmpty(),
                    scope = scope,
                    devices = runtimeState.availableDevices,
                    flashProgress = runtimeState.flashProgress,
                    errorMessage = runtimeState.errorMessage,
                    owner = runtimeState.owner,
                    connectionState = runtimeState.connectionState
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskDestinationScaffold(
    currentRoute: String?,
    sessionOwner: SessionOwner,
    baseUrl: String?,
    onOpenSettings: () -> Unit,
    onNavigate: (String) -> Unit,
    bottomAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                bottomAction?.let { action ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .testTag("task_bottom_action_zone")
                    ) {
                        action()
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .navigationBarsPadding(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 0.dp,
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            TaskNavVisual(AppDestination.Monitor.route, "Monitor", Icons.Filled.MonitorHeart),
                            TaskNavVisual(AppDestination.Tunnel.route, "Tunnel", Icons.Filled.VpnKey),
                            TaskNavVisual(AppDestination.Flash.route, "Flash", Icons.Filled.FlashOn),
                            TaskNavVisual(AppDestination.Config.route, "Settings", Icons.Filled.Settings)
                        ).forEach { item ->
                            val enabled = if (item.route == AppDestination.Config.route) {
                                true
                            } else {
                                taskNavigationItemState(
                                    destination = when (item.route) {
                                        AppDestination.Monitor.route -> AppDestination.Monitor
                                        AppDestination.Tunnel.route -> AppDestination.Tunnel
                                        else -> AppDestination.Flash
                                    },
                                    currentRoute = currentRoute,
                                    sessionOwner = sessionOwner
                                ).enabled
                            }
                            TaskNavigationPill(
                                label = item.label,
                                icon = item.icon,
                                selected = currentRoute == item.route,
                                enabled = enabled,
                                onClick = {
                                    if (item.route == AppDestination.Config.route) {
                                        onOpenSettings()
                                    } else {
                                        onNavigate(item.route)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                taskNavigationLockedMessage(sessionOwner)?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
                content()
            }
        }
    }
}

private fun prototypeMonitorReviewState(): MonitorSessionState {
    return MonitorSessionState(
        availableDevices = listOf(
            UsbSerialDevice(
                deviceId = "prototype-usb",
                displayName = "bl616",
                vendorId = 0x1A86,
                productId = 0x7523,
                hasPermission = true
            )
        ),
        connectionState = MonitorConnectionState.Idle,
        owner = SessionOwner.None,
        logs = listOf(
            "MOTTY v1.0.0 initializing...",
            "[OK] Serial connection established.",
            "Target: 1A86:7523 bl616 @ 115200 baud",
            "Waiting for device output..."
        ),
        monitorLineEnding = MonitorLineEnding.CRLF,
        canSendMonitorInput = false
    )
}

private data class TaskNavVisual(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
private fun TaskNavigationPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background = MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = background,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(30.dp)
                    .height(4.dp)
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary else contentColor.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(999.dp)
                    )
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.height(22.dp)
            )
            Text(
                text = label.uppercase(),
                color = contentColor,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun TaskPlaceholder(
    title: String,
    message: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ServiceConfigRoute(
    initialValue: String,
    onSave: (String) -> Unit
) {
    val valueState = rememberSaveable { mutableStateOf(initialValue) }
    val normalized = ServiceConfig.normalizeBaseUrl(valueState.value)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TaskHero(
            title = "Settings"
        )
        TaskCard(
            title = "Service endpoint",
            subtitle = null
        ) {
            OutlinedTextField(
                value = valueState.value,
                onValueChange = { valueState.value = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Base URL") },
                supportingText = {
                    Text(normalized ?: "Enter a valid http(s) URL such as ${ServiceConfig.DEFAULT_BASE_URL}")
                },
                isError = normalized == null
            )
            TaskPrimaryButton(
                text = "Save and continue",
                enabled = normalized != null,
                onClick = { normalized?.let(onSave) }
            )
        }
    }
}

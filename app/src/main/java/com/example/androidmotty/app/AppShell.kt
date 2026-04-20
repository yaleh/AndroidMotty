package com.example.androidmotty.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.feature.projects.ProjectRepository
import com.example.androidmotty.usb.Bl61xFlashProgrammer
import com.example.androidmotty.usb.AndroidUsbSerialManager
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.SessionOwner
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
                UsbMonitorScreen(
                    runtime = runtime,
                    onBack = {}
                )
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
    content: @Composable () -> Unit
) {
    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = compactBaseUrlLabel(baseUrl),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onOpenSettings) {
                        Text("Config")
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                listOf(AppDestination.Monitor, AppDestination.Tunnel, AppDestination.Flash).forEach { destination ->
                    val itemState = taskNavigationItemState(destination, currentRoute, sessionOwner)
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = { if (itemState.enabled) onNavigate(destination.route) },
                        enabled = itemState.enabled,
                        icon = {},
                        label = { Text(destination.route.replaceFirstChar { it.uppercase() }) }
                    )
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

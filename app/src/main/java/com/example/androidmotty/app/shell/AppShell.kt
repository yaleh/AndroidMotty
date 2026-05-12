package com.example.androidmotty.app.shell

import com.example.androidmotty.app.AndroidProjectPackageDocumentWriter
import com.example.androidmotty.app.debug.*
import com.example.androidmotty.app.navigation.*
import com.example.androidmotty.app.task.*

import com.example.androidmotty.app.flash.AndroidLocalFlashPackageImporter
import com.example.androidmotty.app.flash.FlashProjectSelection
import com.example.androidmotty.app.flash.LocalFlashPackageImporter
import com.example.androidmotty.app.flash.LocalFlashPackageParser
import com.example.androidmotty.app.flash.LocalFlashPackageUiState

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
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
import androidx.core.content.ContextCompat
import android.util.Log
import com.example.androidmotty.data.api.CachedFirmwareArtifactSource
import com.example.androidmotty.data.api.FileBinaryAssetCache
import com.example.androidmotty.data.api.FirmwareArtifactDownloader
import com.example.androidmotty.data.api.OkHttpTunnelClient
import com.example.androidmotty.data.api.TunnelHttpClientFactory
import com.example.androidmotty.data.api.HttpMottyApi
import com.example.androidmotty.data.api.HttpProjectPackageApi
import com.example.androidmotty.data.api.ProjectPackageDownloader
import com.example.androidmotty.data.api.ProjectPackageDownloadException
import com.example.androidmotty.data.api.isSupportedFlashTarget
import com.example.androidmotty.config.ServiceConfig
import com.example.androidmotty.config.ServiceConfigStore
import com.example.androidmotty.feature.monitor.MonitorPrimaryAction
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
import com.example.androidmotty.feature.projects.ProjectListPresenter
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectRepository
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.tunnel.ServiceBinding
import com.example.androidmotty.tunnel.TunnelConnectStep
import com.example.androidmotty.tunnel.TunnelForegroundService
import com.example.androidmotty.tunnel.TunnelServiceBinder
import com.example.androidmotty.tunnel.tunnelConnectNextStep
import com.example.androidmotty.usb.Bl61xFlashProgrammer
import com.example.androidmotty.usb.AndroidUsbSerialManager
import com.example.androidmotty.usb.EspFlashProgrammer
import com.example.androidmotty.data.api.TunnelSessionDto
import com.example.androidmotty.usb.FlashProgress
import com.example.androidmotty.usb.FamilyAwareFlashProgrammerFactory
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionRuntime
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.TunnelDiagnostics
import com.example.androidmotty.usb.TunnelEventEntry
import com.example.androidmotty.usb.UsbDeviceRefreshController
import com.example.androidmotty.usb.UsbSerialDevice
import kotlinx.coroutines.launch

object AppShell {
    data class TaskActionModel(
        val text: String,
        val enabled: Boolean
    )

    data class PackageDownloadRequest(
        val project: ProjectSummary,
        val suggestedFilename: String
    )

    sealed interface PackageDocumentSelection {
        data object Cancelled : PackageDocumentSelection

        data class Selected(
            val request: PackageDownloadRequest,
            val destinationUri: Uri
        ) : PackageDocumentSelection
    }

    fun startDestination(baseUrl: String?, debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()): String {
        debugLaunchRequest.route?.let { return it }
        return AppDestination.Monitor.route
    }

    fun effectiveBaseUrl(
        persistedBaseUrl: String?,
        debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()
    ): String = debugLaunchRequest.baseUrlOverride
        ?: persistedBaseUrl?.let(ServiceConfig::normalizeBaseUrl)
        ?: ServiceConfig.DEFAULT_BASE_URL

    fun effectiveBaseUrlSource(
        persistedBaseUrl: String?,
        debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()
    ): String {
        if (debugLaunchRequest.baseUrlOverride != null) return "debug_override"
        if (persistedBaseUrl?.let(ServiceConfig::normalizeBaseUrl) != null) return "persisted"
        return "default"
    }

    fun createPackageDownloadRequest(project: ProjectSummary?): PackageDownloadRequest? {
        project ?: return null
        val filename = project.packageInfo.filename.ifBlank { "${project.id}-firmware.zip" }
        return PackageDownloadRequest(
            project = project,
            suggestedFilename = filename
        )
    }

    fun resolvePackageDownloadDocumentSelection(
        request: PackageDownloadRequest,
        destinationUri: Uri?
    ): PackageDocumentSelection {
        return if (destinationUri == null) {
            PackageDocumentSelection.Cancelled
        } else {
            PackageDocumentSelection.Selected(
                request = request,
                destinationUri = destinationUri
            )
        }
    }

    fun packageDownloadSuccessState(savedDisplayName: String): PackageDownloadUiState {
        return PackageDownloadUiState(statusMessage = "Saved package as $savedDisplayName")
    }

    fun packageDownloadCancelledState(): PackageDownloadUiState = PackageDownloadUiState()

    fun createFlashProgrammerFactory() = FamilyAwareFlashProgrammerFactory(
        bouffaloProgrammer = Bl61xFlashProgrammer(),
        espressifProgrammer = EspFlashProgrammer()
    )

    fun flashTargetSummary(
        chip: String,
        family: String?,
        baudRate: Int
    ): String {
        return "Chip: $chip    Family: ${family ?: "unknown"}    Baud: $baudRate"
    }

    fun flashBlockedMessage(project: ProjectSummary): String? {
        if (project.isFlashReady) return null
        if (!isSupportedFlashTarget(project.family, project.chip)) {
            return "Unsupported flash target on this Android build: family=${project.family ?: "unknown"} chip=${project.chip}"
        }
        return "Flash blocked: firmware metadata is incomplete for native Android flashing"
    }

    fun tunnelPrimaryActionModel(
        selectedDevice: UsbSerialDevice?,
        selectedBaudRate: Int?,
        owner: SessionOwner,
        connectionState: MonitorConnectionState
    ): TaskActionModel {
        val canDisconnect = owner == SessionOwner.Tunnel ||
            connectionState == MonitorConnectionState.Tunneling ||
            connectionState == MonitorConnectionState.ReconnectingTunnel
        return if (canDisconnect) {
            TaskActionModel(
                text = "Disconnect",
                enabled = true
            )
        } else {
            TaskActionModel(
                text = "Connect",
                enabled = selectedDevice != null &&
                    selectedBaudRate != null &&
                    owner != SessionOwner.Flash
            )
        }
    }

    fun flashPrimaryActionModel(
        selectedDevice: UsbSerialDevice?,
        selectedBaudRate: Int?,
        isFlashReady: Boolean,
        owner: SessionOwner,
        connectionState: MonitorConnectionState
    ): TaskActionModel {
        val canCancel = owner == SessionOwner.Flash ||
            connectionState == MonitorConnectionState.Flashing
        return if (canCancel) {
            TaskActionModel(
                text = "Cancel flash",
                enabled = true
            )
        } else {
            TaskActionModel(
                text = "Start flash",
                enabled = selectedDevice != null &&
                    selectedBaudRate != null &&
                    isFlashReady &&
                    owner != SessionOwner.Tunnel
            )
        }
    }

    fun resolveFlashSelection(
        currentSelection: FlashProjectSelection?,
        projects: List<ProjectSummary>,
        reviewState: ScreenReviewState,
        requestedProjectId: String? = null
    ): FlashProjectSelection? {
        if (!requestedProjectId.isNullOrBlank()) {
            if (projects.isNotEmpty()) {
                projects.firstOrNull { it.id == requestedProjectId }?.let { requestedProject ->
                    return FlashProjectSelection.Remote(requestedProject.id)
                }
            }
            val validCurrentRemote = (currentSelection as? FlashProjectSelection.Remote)
                ?.takeIf { currentRemote -> projects.any { it.id == currentRemote.projectId } }
            if (validCurrentRemote != null) {
                return validCurrentRemote
            }
            return currentSelection?.takeIf { it is FlashProjectSelection.Local }
        }
        if (currentSelection is FlashProjectSelection.Local && reviewState != ScreenReviewState.Prototype) {
            return currentSelection
        }
        if (projects.isEmpty()) return null
        if (reviewState == ScreenReviewState.Prototype) {
            return FlashProjectSelection.Remote(projects.first().id)
        }
        val remoteSelection = currentSelection as? FlashProjectSelection.Remote
        val selectedId = remoteSelection?.projectId
            ?.takeIf { projectId -> projects.any { it.id == projectId } }
            ?: projects.first().id
        return FlashProjectSelection.Remote(selectedId)
    }

    suspend fun resolveLocalPackageImportResult(
        currentSelection: FlashProjectSelection?,
        pickedUri: Uri?,
        importer: LocalFlashPackageImporter
    ): FlashProjectSelection? {
        if (pickedUri == null) return currentSelection
        return runCatching {
            FlashProjectSelection.Local(
                LocalFlashPackageUiState.Ready(importer.import(pickedUri))
            )
        }.getOrElse { error ->
            FlashProjectSelection.Local(
                LocalFlashPackageUiState.Invalid(
                    packageName = pickedUri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':'),
                    message = error.message ?: "Local package import failed"
                )
            )
        }
    }
}

@Composable
fun AppShell(
    serviceConfigStore: ServiceConfigStore,
    debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()
) {
    val navController = rememberNavController()
    val navBackStackEntry = navController.currentBackStackEntryAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val persistedBaseUrl = remember { mutableStateOf(serviceConfigStore.loadBaseUrl()) }
    val endpointHistory = remember { mutableStateOf(serviceConfigStore.loadBaseUrlHistory()) }
    val currentBaseUrl = remember {
        mutableStateOf(
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = persistedBaseUrl.value,
                debugLaunchRequest = debugLaunchRequest
            )
        )
    }
    val httpClient = remember { TunnelHttpClientFactory.create() }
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
    val projectPackageDownloader = remember {
        ProjectPackageDownloader(
            api = HttpProjectPackageApi(httpClient)
        )
    }
    val projectPackageApi = remember {
        HttpProjectPackageApi(httpClient)
    }
    val projectPackageDocumentWriter = remember {
        AndroidProjectPackageDocumentWriter(context.contentResolver)
    }
    val localFlashPackageImporter = remember {
        AndroidLocalFlashPackageImporter(
            contentResolver = context.contentResolver,
            importRootDir = context.cacheDir.resolve("local-flash-packages"),
            parser = LocalFlashPackageParser()
        )
    }
    val localFlashPackageParser = remember { LocalFlashPackageParser() }
    val flashProgrammer = remember { Bl61xFlashProgrammer() }
    val flashProgrammerFactory = remember { AppShell.createFlashProgrammerFactory() }
    val runtime = remember(usbSerialManager, tunnelClient, firmwareArtifactSource, flashProgrammer, flashProgrammerFactory) {
        MonitorSessionRuntime(
            manager = usbSerialManager,
            tunnelClient = tunnelClient,
            mottyApi = HttpMottyApi(client = httpClient),
            firmwareArtifactSource = firmwareArtifactSource,
            flashProgrammer = flashProgrammer,
            flashProgrammerFactory = flashProgrammerFactory
        )
    }
    val runtimeState by runtime.stateFlow.collectAsState()
    var serviceBinding by remember { mutableStateOf<ServiceBinding>(ServiceBinding.Unbound) }
    val effectiveState by when (val b = serviceBinding) {
        is ServiceBinding.Bound -> b.binder.stateFlow
        else -> runtime.stateFlow
    }.collectAsState()
    val serviceConnection = remember {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                serviceBinding = ServiceBinding.Bound(binder as TunnelServiceBinder)
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                serviceBinding = ServiceBinding.Unbound
            }
        }
    }

    val scope = rememberCoroutineScope()

    fun startTunnelService(ctx: Context, deviceId: String, baseUrl: String, baudRate: Int) {
        val intent = Intent(ctx, TunnelForegroundService::class.java).apply {
            putExtra(TunnelForegroundService.EXTRA_DEVICE_ID, deviceId)
            putExtra(TunnelForegroundService.EXTRA_BASE_URL, baseUrl)
            putExtra(TunnelForegroundService.EXTRA_BAUD_RATE, baudRate)
        }
        serviceBinding = ServiceBinding.Binding
        ctx.startForegroundService(intent)
        ctx.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    var pendingTunnelStart by remember { mutableStateOf<Triple<String, String, Int>?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingTunnelStart?.let { (deviceId, baseUrl, baudRate) ->
            startTunnelService(context, deviceId, baseUrl, baudRate)
        }
        pendingTunnelStart = null
    }

    fun connectTunnelViaService(deviceId: String, baseUrl: String, baudRate: Int) {
        scope.launch {
            // Unbind from any stale service to prevent double-bind (root cause of intermittent connect)
            if (serviceBinding !is ServiceBinding.Unbound) {
                runCatching { context.unbindService(serviceConnection) }
                serviceBinding = ServiceBinding.Unbound
            }

            val device = runtimeState.availableDevices.firstOrNull { it.deviceId == deviceId }
            val usbGranted = device == null || device.hasPermission ||
                usbSerialManager.requestPermission(device)

            val notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

            when (tunnelConnectNextStep(ServiceBinding.Unbound, usbGranted, notifGranted)) {
                TunnelConnectStep.StartService ->
                    startTunnelService(context, deviceId, baseUrl, baudRate)
                TunnelConnectStep.RequestNotificationPermission -> {
                    pendingTunnelStart = Triple(deviceId, baseUrl, baudRate)
                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                TunnelConnectStep.RequestUsbPermission,
                TunnelConnectStep.Unbind -> Unit
            }
        }
    }

    fun disconnectTunnel() {
        when (val b = serviceBinding) {
            is ServiceBinding.Bound -> {
                b.binder.disconnect()
                runCatching { context.unbindService(serviceConnection) }
                serviceBinding = ServiceBinding.Unbound
            }
            else -> runtime.disconnect()
        }
    }
    val usbRefreshController = remember(runtime, scope) {
        UsbDeviceRefreshController(
            coroutineScope = scope,
            onRefresh = { runtime.refreshDevices() }
        )
    }
    val effectiveBaseUrlSource = AppShell.effectiveBaseUrlSource(
        persistedBaseUrl = persistedBaseUrl.value,
        debugLaunchRequest = debugLaunchRequest
    )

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

    LaunchedEffect(effectiveState.tunnelDiagnostics) {
        val diagnostics = effectiveState.tunnelDiagnostics
        DebugDiagnostics.updateTunnelState(
            inboundFrames = diagnostics.inboundFrames,
            inboundBytes = diagnostics.inboundBytes,
            outboundFrames = diagnostics.outboundFrames,
            outboundBytes = diagnostics.outboundBytes
        )
    }

    LaunchedEffect(runtime) {
        runtime.refreshDevices()
    }

    DisposableEffect(context, lifecycleOwner, usbRefreshController) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                usbRefreshController.handleUsbAction(intent?.action)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            UsbDeviceRefreshController.intentFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleOwner.lifecycle.addObserver(usbRefreshController)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(usbRefreshController)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    DisposableEffect(context) {
        onDispose {
            if (serviceBinding !is ServiceBinding.Unbound) {
                runCatching { context.unbindService(serviceConnection) }
            }
            runtime.disconnect()
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppShell.startDestination(currentBaseUrl.value, debugLaunchRequest)
    ) {
        composable(AppDestination.Config.route) {
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = effectiveState.owner,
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
                ServiceConfigRoute(
                    initialValue = currentBaseUrl.value.orEmpty(),
                    endpointHistory = endpointHistory.value,
                    onSave = { baseUrl ->
                        serviceConfigStore.saveBaseUrl(baseUrl)
                        endpointHistory.value = serviceConfigStore.loadBaseUrlHistory()
                        persistedBaseUrl.value = baseUrl
                        currentBaseUrl.value = baseUrl
                        navController.navigate(AppDestination.Monitor.route) {
                            popUpTo(AppDestination.Config.route) { inclusive = true }
                        }
                    }
                )
            }
        }
        composable(AppDestination.Monitor.route) {
            val isMonitorReviewState = debugLaunchRequest.monitorReviewState != null &&
                debugLaunchRequest.monitorReviewState != MonitorReviewState.Runtime
            val monitorState = when (debugLaunchRequest.monitorReviewState) {
                MonitorReviewState.Prototype -> prototypeMonitorReviewState()
                MonitorReviewState.Evidence -> evidenceMonitorReviewState()
                else -> runtimeState
            }
            val selectedMonitorDeviceId = rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(monitorState.availableDevices) {
                selectedMonitorDeviceId.value = resolveSelectedDeviceId(
                    monitorState.availableDevices,
                    selectedMonitorDeviceId.value
                )
            }
            val selectedMonitorDevice = monitorState.availableDevices.firstOrNull {
                it.deviceId == selectedMonitorDeviceId.value
            }
            val monitorBaudDraft = rememberSaveable(debugLaunchRequest.monitorReviewState) {
                mutableStateOf(
                    if (debugLaunchRequest.monitorReviewState == MonitorReviewState.Prototype) {
                        "115200"
                    } else {
                        "2000000"
                    }
                )
            }
            val selectedMonitorBaudRate = monitorBaudDraft.value.toIntOrNull()?.takeIf { it > 0 }
            LaunchedEffect(
                debugLaunchRequest.debugNonce,
                debugLaunchRequest.monitorAction,
                monitorState.availableDevices
            ) {
                if (isMonitorReviewState) return@LaunchedEffect
                when (debugLaunchRequest.monitorAction) {
                    "connect" -> {
                        val targetDevice = monitorState.availableDevices.resolveDebugMonitorDevice(
                            portIndex = debugLaunchRequest.monitorPortIndex,
                            selectedDevice = selectedMonitorDevice
                        ) ?: return@LaunchedEffect
                        selectedMonitorDeviceId.value = targetDevice.deviceId
                        val baudRate = debugLaunchRequest.monitorBaudRate
                            ?.takeIf { it > 0 }
                            ?: selectedMonitorBaudRate
                            ?: return@LaunchedEffect
                        runtime.connectMonitor(targetDevice, baudRate = baudRate)
                    }

                    "send" -> {
                        debugLaunchRequest.monitorLineEnding
                            ?.toMonitorLineEndingOrNull()
                            ?.let(runtime::setMonitorLineEnding)
                        val command = debugLaunchRequest.monitorCommand ?: return@LaunchedEffect
                        runtime.sendMonitorInput(command)
                    }
                }
            }
            val canDisconnectMonitor = monitorState.connectionState == MonitorConnectionState.Monitoring ||
                monitorState.connectionState == MonitorConnectionState.Connecting ||
                monitorState.connectionState == MonitorConnectionState.Tunneling ||
                monitorState.connectionState == MonitorConnectionState.Flashing ||
                monitorState.connectionState == MonitorConnectionState.ReconnectingTunnel
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = effectiveState.owner,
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
                bottomAction = if (debugLaunchRequest.monitorReviewState == MonitorReviewState.Evidence) {
                    null
                } else {
                    {
                        MonitorPrimaryAction(
                            canDisconnect = canDisconnectMonitor,
                            selectedDevice = selectedMonitorDevice,
                            selectedBaudRate = selectedMonitorBaudRate,
                            onConnect = { device ->
                                if (!isMonitorReviewState) {
                                    val baudRate = selectedMonitorBaudRate ?: return@MonitorPrimaryAction
                                    scope.launch {
                                        runtime.connectMonitor(device, baudRate = baudRate)
                                    }
                                }
                            },
                            onDisconnect = {
                                if (!isMonitorReviewState) {
                                    runtime.disconnect()
                                }
                            }
                        )
                    }
                }
            ) {
                if (isMonitorReviewState) {
                    UsbMonitorScreen(
                        state = monitorState,
                        onBack = {},
                        onRefresh = {},
                        onConnect = { _ -> },
                        onDisconnect = {},
                        onSendMonitorInput = {},
                        onClearMonitorHistory = {},
                        onSetMonitorLineEnding = { _ -> },
                        selectedDeviceIdOverride = selectedMonitorDeviceId.value,
                        onSelectedDeviceIdChange = { selectedMonitorDeviceId.value = it },
                        baudRateDraft = monitorBaudDraft.value,
                        onBaudRateDraftChange = { monitorBaudDraft.value = it },
                        baudEditable = false,
                        showPrimaryAction = false
                    )
                } else {
                    UsbMonitorScreen(
                        runtime = runtime,
                        onBack = {},
                        selectedDeviceIdOverride = selectedMonitorDeviceId.value,
                        onSelectedDeviceIdChange = { selectedMonitorDeviceId.value = it },
                        baudRateDraft = monitorBaudDraft.value,
                        onBaudRateDraftChange = { monitorBaudDraft.value = it },
                        baudEditable = monitorState.owner != SessionOwner.Monitor &&
                            monitorState.connectionState != MonitorConnectionState.Monitoring &&
                            monitorState.connectionState != MonitorConnectionState.Connecting,
                        showPrimaryAction = false
                    )
                }
            }
        }
        composable(AppDestination.Tunnel.route) {
            val tunnelState = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                prototypeTunnelReviewState()
            } else {
                effectiveState
            }
            val selectedTunnelDeviceId = rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(tunnelState.availableDevices) {
                selectedTunnelDeviceId.value = resolveSelectedDeviceId(
                    tunnelState.availableDevices,
                    selectedTunnelDeviceId.value
                )
            }
            val tunnelBaudDraft = rememberSaveable(debugLaunchRequest.tunnelReviewState) {
                mutableStateOf(
                    if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        "115200"
                    } else {
                        "2000000"
                    }
                )
            }
            val selectedTunnelDevice = tunnelState.availableDevices.firstOrNull {
                it.deviceId == selectedTunnelDeviceId.value
            }
            val selectedTunnelBaudRate = tunnelBaudDraft.value.toIntOrNull()?.takeIf { it > 0 }
            val tunnelActionModel = AppShell.tunnelPrimaryActionModel(
                selectedDevice = selectedTunnelDevice,
                selectedBaudRate = selectedTunnelBaudRate,
                owner = tunnelState.owner,
                connectionState = tunnelState.connectionState
            )
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = effectiveState.owner,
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
                    TaskPrimaryButton(
                        text = tunnelActionModel.text,
                        enabled = tunnelActionModel.enabled,
                        destructive = tunnelActionModel.text == "Disconnect",
                        modifier = Modifier.testTag("tunnel_primary_action")
                    ) {
                        if (debugLaunchRequest.tunnelReviewState != ScreenReviewState.Prototype) {
                            if (tunnelActionModel.text == "Disconnect") {
                                disconnectTunnel()
                            } else {
                                val device = selectedTunnelDevice ?: return@TaskPrimaryButton
                                val baudRate = selectedTunnelBaudRate ?: return@TaskPrimaryButton
                                connectTunnelViaService(device.deviceId, currentBaseUrl.value.orEmpty(), baudRate)
                            }
                        }
                    }
                }
            ) {
                TunnelTaskPage(
                    devices = tunnelState.availableDevices,
                    endpointLabel = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        prototypeTunnelEndpointLabel()
                    } else {
                        currentBaseUrl.value.orEmpty()
                    },
                    lockedMessage = taskNavigationLockedMessageForRoute(
                        currentRoute = AppDestination.Tunnel.route,
                        sessionOwner = tunnelState.owner
                    ),
                    onRefresh = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        {
                            scope.launch {
                                runtime.refreshDevices()
                            }
                        }
                    },
                    onStartTunnel = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        { _, _ -> }
                    } else {
                        { device, baudRate ->
                            connectTunnelViaService(device.deviceId, currentBaseUrl.value.orEmpty(), baudRate)
                        }
                    },
                    onEditEndpoint = {
                        navController.navigate(AppDestination.Config.route) {
                            launchSingleTop = true
                        }
                    },
                    onDisconnect = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        { disconnectTunnel() }
                    },
                    tunnelDiagnostics = tunnelState.tunnelDiagnostics,
                    tunnelSession = tunnelState.tunnelSession,
                    onClearTunnelEvents = if (debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        { runtime.clearTunnelEvents() }
                    },
                    owner = tunnelState.owner,
                    connectionState = tunnelState.connectionState,
                    selectedDeviceId = selectedTunnelDeviceId.value,
                    onSelectDevice = { selectedTunnelDeviceId.value = it },
                    baudRateDraft = tunnelBaudDraft.value,
                    onBaudRateDraftChange = { tunnelBaudDraft.value = it },
                    showPrimaryAction = false
                )
            }
        }
        composable(AppDestination.Flash.route) {
            val flashState = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                prototypeFlashReviewState()
            } else {
                runtimeState
            }
            val flashProjectRefreshVersion = remember { mutableStateOf(0) }
            val flashProjectRepositoryState = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                prototypeFlashProjectState()
            } else {
                null
            }
            val flashProjectState by produceState(
                initialValue = flashProjectRepositoryState ?: ProjectListUiState(),
                key1 = currentBaseUrl.value,
                key2 = debugLaunchRequest.flashReviewState,
                key3 = flashProjectRefreshVersion.value
            ) {
                value = flashProjectRepositoryState ?: presenterLoadProjects(
                    presenter = ProjectListPresenter(projectRepository),
                    baseUrl = currentBaseUrl.value.orEmpty()
                )
            }
            val selectedFlashDeviceId = rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(flashState.availableDevices) {
                selectedFlashDeviceId.value = resolveSelectedDeviceId(
                    flashState.availableDevices,
                    selectedFlashDeviceId.value
                )
            }
            val flashSelection = remember { mutableStateOf<FlashProjectSelection?>(null) }
            val selectedFlashProjectId = (flashSelection.value as? FlashProjectSelection.Remote)?.projectId
            val selectedLocalPackage = (flashSelection.value as? FlashProjectSelection.Local)?.packageState
            var packageDownloadState by remember(currentBaseUrl.value, selectedFlashProjectId, selectedLocalPackage) {
                mutableStateOf(PackageDownloadUiState())
            }
            val showFlashSourcePicker = rememberSaveable { mutableStateOf(false) }
            val localImportGeneration = remember { mutableStateOf(0) }
            val pendingPackageDownload = remember { mutableStateOf<AppShell.PackageDownloadRequest?>(null) }
            val flashAutostartPending = rememberSaveable(
                debugLaunchRequest.debugNonce,
                debugLaunchRequest.flashProjectId,
                debugLaunchRequest.flashAutostart
            ) {
                mutableStateOf(debugLaunchRequest.flashAutostart)
            }
            val localPackagePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { pickedUri ->
                val importRequestId = localImportGeneration.value
                scope.launch {
                    val currentSelection = flashSelection.value
                    if (pickedUri != null) {
                        flashSelection.value = FlashProjectSelection.Local(LocalFlashPackageUiState.Validating)
                    }
                    val resolved = AppShell.resolveLocalPackageImportResult(
                        currentSelection = currentSelection,
                        pickedUri = pickedUri,
                        importer = localFlashPackageImporter
                    )
                    if (localImportGeneration.value == importRequestId) {
                        flashSelection.value = resolved
                    }
                }
            }
            val packageSaveLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { destinationUri ->
                val request = pendingPackageDownload.value ?: return@rememberLauncherForActivityResult
                pendingPackageDownload.value = null
                when (val selection = AppShell.resolvePackageDownloadDocumentSelection(request, destinationUri)) {
                    AppShell.PackageDocumentSelection.Cancelled -> {
                        packageDownloadState = AppShell.packageDownloadCancelledState()
                    }
                    is AppShell.PackageDocumentSelection.Selected -> {
                        scope.launch {
                            packageDownloadState = PackageDownloadUiState(isDownloading = true)
                            packageDownloadState = runCatching {
                                val downloaded = projectPackageDownloader.download(
                                    baseUrl = currentBaseUrl.value.orEmpty(),
                                    project = selection.request.project
                                )
                                val saved = projectPackageDocumentWriter.write(
                                    destinationUri = selection.destinationUri,
                                    filename = downloaded.filename,
                                    bytes = downloaded.bytes
                                )
                                AppShell.packageDownloadSuccessState(saved.displayName)
                            }.getOrElse { error ->
                                val message = when (error) {
                                    is ProjectPackageDownloadException.Unavailable -> {
                                        selection.request.project.packageInfo.reason.ifBlank {
                                            error.message ?: "Package unavailable"
                                        }
                                    }
                                    else -> error.message ?: "Package save failed"
                                }
                                PackageDownloadUiState(errorMessage = message)
                            }
                        }
                    }
                }
            }
            LaunchedEffect(flashProjectState.projects, debugLaunchRequest.flashReviewState) {
                flashSelection.value = AppShell.resolveFlashSelection(
                    currentSelection = flashSelection.value,
                    projects = flashProjectState.projects,
                    reviewState = debugLaunchRequest.flashReviewState ?: ScreenReviewState.Runtime,
                    requestedProjectId = debugLaunchRequest.flashProjectId
                )
            }
            val selectedFlashDevice = flashState.availableDevices.firstOrNull {
                it.deviceId == selectedFlashDeviceId.value
            }
            val selectedFlashProject = flashProjectState.projects.firstOrNull { it.id == selectedFlashProjectId }
            val flashBaudDraft = rememberSaveable(
                debugLaunchRequest.flashReviewState,
                selectedFlashProjectId,
                selectedLocalPackage
            ) {
                mutableStateOf(
                    when (val selection = selectedLocalPackage) {
                        is LocalFlashPackageUiState.Ready -> selection.flashPackage.baudRate.toString()
                        else -> selectedFlashProject?.baudRate?.toString() ?: "2000000"
                    }
                )
            }
            val flashReady = (selectedFlashProject != null && selectedFlashProject.isFlashReady) ||
                selectedLocalPackage is LocalFlashPackageUiState.Ready
            val selectedFlashBaudRate = flashBaudDraft.value.toIntOrNull()?.takeIf { it > 0 }
            LaunchedEffect(
                flashAutostartPending.value,
                selectedFlashProjectId,
                selectedFlashProject?.isFlashReady,
                selectedFlashDevice?.deviceId,
                selectedFlashBaudRate,
                flashState.owner,
                flashState.connectionState,
                flashReady
            ) {
                Log.i(
                    "AndroidMottyDebug",
                    "flash_autostart_eval pending=${flashAutostartPending.value} requestedProjectId=${debugLaunchRequest.flashProjectId.orEmpty()} selectedProjectId=${selectedFlashProjectId.orEmpty()} selectedDeviceId=${selectedFlashDevice?.deviceId.orEmpty()} flashReady=$flashReady owner=${flashState.owner} connectionState=${flashState.connectionState} projectCount=${flashProjectState.projects.size} deviceCount=${flashState.availableDevices.size}"
                )
                if (!flashAutostartPending.value) return@LaunchedEffect
                if (!debugLaunchRequest.flashAutostart) return@LaunchedEffect
                val device = selectedFlashDevice ?: return@LaunchedEffect
                if (flashState.owner != SessionOwner.None) return@LaunchedEffect
                if (flashState.connectionState != MonitorConnectionState.Idle) return@LaunchedEffect
                val projectId = debugLaunchRequest.flashProjectId
                val selectedProject = selectedFlashProject
                if (selectedProject != null) {
                    if (!projectId.isNullOrBlank() && selectedProject.id != projectId) {
                        return@LaunchedEffect
                    }
                    val baudRate = selectedFlashBaudRate ?: selectedProject.baudRate
                    if (!selectedProject.isFlashReady) return@LaunchedEffect
                    Log.i(
                        "AndroidMottyDebug",
                        "flash_autostart_start projectId=${selectedProject.id} deviceId=${device.deviceId} baudRate=$baudRate baseUrl=${currentBaseUrl.value.orEmpty()} mode=project"
                    )
                    flashAutostartPending.value = false
                    scope.launch {
                        runtime.startFlash(
                            device = device,
                            baseUrl = currentBaseUrl.value.orEmpty(),
                            project = selectedProject,
                            baudRate = baudRate
                        )
                    }
                    return@LaunchedEffect
                }
                if (projectId.isNullOrBlank()) return@LaunchedEffect
                Log.i(
                    "AndroidMottyDebug",
                    "flash_autostart_download_start projectId=$projectId deviceId=${device.deviceId} baseUrl=${currentBaseUrl.value.orEmpty()} mode=package"
                )
                flashAutostartPending.value = false
                scope.launch {
                    runCatching {
                        val packageBytes = projectPackageApi.downloadPackage(
                            baseUrl = currentBaseUrl.value.orEmpty(),
                            projectId = projectId
                        )
                        val flashPackage = localFlashPackageParser.parse(
                            packageName = "$projectId-firmware.zip",
                            bytes = packageBytes
                        )
                        Log.i(
                            "AndroidMottyDebug",
                            "flash_autostart_download_ok projectId=$projectId packageName=${flashPackage.packageName} erase=${flashPackage.erase} baudRate=${flashPackage.baudRate}"
                        )
                        runtime.startFlash(
                            device = device,
                            assets = flashPackage.assets,
                            eraseMode = flashPackage.erase,
                            baudRate = flashPackage.baudRate
                        )
                    }.onFailure { error ->
                        Log.e(
                            "AndroidMottyDebug",
                            "flash_autostart_download_failed projectId=$projectId error=${error.message}",
                            error
                        )
                    }
                }
            }
            val flashActionModel = AppShell.flashPrimaryActionModel(
                selectedDevice = selectedFlashDevice,
                selectedBaudRate = selectedFlashBaudRate,
                isFlashReady = flashReady,
                owner = flashState.owner,
                connectionState = flashState.connectionState
            )
            TaskDestinationScaffold(
                currentRoute = navBackStackEntry.value?.destination?.route,
                sessionOwner = flashState.owner,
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
                    TaskPrimaryButton(
                        text = flashActionModel.text,
                        enabled = flashActionModel.enabled,
                        destructive = flashActionModel.text == "Cancel flash",
                        modifier = Modifier.testTag("flash_primary_action")
                    ) {
                        if (debugLaunchRequest.flashReviewState != ScreenReviewState.Prototype) {
                            if (flashActionModel.text == "Cancel flash") {
                                runtime.cancelFlash()
                            } else {
                                val device = selectedFlashDevice ?: return@TaskPrimaryButton
                                scope.launch {
                                    when (val selection = selectedLocalPackage) {
                                        is LocalFlashPackageUiState.Ready -> {
                                            runtime.startFlash(
                                                device = device,
                                                assets = selection.flashPackage.assets,
                                                eraseMode = selection.flashPackage.erase,
                                                baudRate = selectedFlashBaudRate ?: return@launch
                                            )
                                        }
                                        else -> {
                                            val project = selectedFlashProject ?: return@launch
                                            runtime.startFlash(
                                                device = device,
                                                baseUrl = currentBaseUrl.value.orEmpty(),
                                                project = project,
                                                baudRate = selectedFlashBaudRate ?: return@launch
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) {
                FlashTaskPage(
                    devices = flashState.availableDevices,
                    endpointLabel = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                        prototypeFlashEndpointLabel()
                    } else {
                        currentBaseUrl.value.orEmpty()
                    },
                    projectState = flashProjectState,
                    selection = flashSelection.value,
                    flashProgress = flashState.flashProgress,
                    errorMessage = flashState.errorMessage,
                    onEditEndpoint = {
                        navController.navigate(AppDestination.Config.route) {
                            launchSingleTop = true
                        }
                    },
                    packageDownloadState = packageDownloadState,
                    lockedMessage = taskNavigationLockedMessageForRoute(
                        currentRoute = AppDestination.Flash.route,
                        sessionOwner = flashState.owner
                    ),
                    onRefresh = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        {
                            scope.launch {
                                runtime.refreshDevices()
                            }
                        }
                    },
                    onRefreshProjects = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        {
                            flashProjectRefreshVersion.value += 1
                        }
                    },
                    onStartFlash = {},
                    onDownloadPackage = {
                        if (debugLaunchRequest.flashReviewState != ScreenReviewState.Prototype) {
                            val project = selectedFlashProject
                            if (project != null) {
                                val request = AppShell.createPackageDownloadRequest(project) ?: return@FlashTaskPage
                                pendingPackageDownload.value = request
                                packageSaveLauncher.launch(request.suggestedFilename)
                            }
                        }
                    },
                    onCancelFlash = if (debugLaunchRequest.flashReviewState == ScreenReviewState.Prototype) {
                        {}
                    } else {
                        { runtime.cancelFlash() }
                    },
                    onSelectProject = {
                        localImportGeneration.value += 1
                        flashSelection.value = FlashProjectSelection.Remote(it.id)
                    },
                    onSelectLocalPackage = {
                        localImportGeneration.value += 1
                        localPackagePicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onOpenSourcePicker = { showFlashSourcePicker.value = true },
                    owner = flashState.owner,
                    connectionState = flashState.connectionState,
                    selectedDeviceId = selectedFlashDeviceId.value,
                    onSelectDevice = { selectedFlashDeviceId.value = it },
                    baudRateDraft = flashBaudDraft.value,
                    onBaudRateDraftChange = { flashBaudDraft.value = it },
                    showPrimaryAction = false
                )
                if (showFlashSourcePicker.value) {
                    FlashSourcePickerSheet(
                        projects = flashProjectState.projects,
                        selection = flashSelection.value,
                        onDismiss = { showFlashSourcePicker.value = false },
                        onSelectProject = {
                            showFlashSourcePicker.value = false
                            localImportGeneration.value += 1
                            flashSelection.value = FlashProjectSelection.Remote(it.id)
                        },
                        onSelectLocalPackage = {
                            showFlashSourcePicker.value = false
                            localImportGeneration.value += 1
                            localPackagePicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlashSourcePickerSheet(
    projects: List<ProjectSummary>,
    selection: FlashProjectSelection?,
    onDismiss: () -> Unit,
    onSelectProject: (ProjectSummary) -> Unit,
    onSelectLocalPackage: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        FlashSourcePickerContent(
            projects = projects,
            selection = selection,
            onSelectProject = onSelectProject,
            onSelectLocalPackage = onSelectLocalPackage
        )
    }
}

@Composable
internal fun FlashSourcePickerContent(
    projects: List<ProjectSummary>,
    selection: FlashProjectSelection?,
    onSelectProject: (ProjectSummary) -> Unit,
    onSelectLocalPackage: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .padding(horizontal = 20.dp)
            .testTag("flash_source_picker_project_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item("title") {
            Text(
                text = "Select package source",
                style = MaterialTheme.typography.titleMedium
            )
        }
        items(projects, key = { it.id }) { project ->
            SelectableDeviceCard(
                title = project.name,
                supporting = "Chip ${project.chip}  Artifacts ${project.firmwareCount}",
                selected = (selection as? FlashProjectSelection.Remote)?.projectId == project.id,
                actionLabel = if ((selection as? FlashProjectSelection.Remote)?.projectId == project.id) {
                    "Selected"
                } else {
                    "Select project"
                },
                onClick = { onSelectProject(project) }
            )
        }
        item("divider") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        }
        item("local-package") {
            SelectableDeviceCard(
                title = "Local package...",
                supporting = "Use a standard MOTTY firmware package zip",
                selected = selection is FlashProjectSelection.Local,
                actionLabel = if (selection is FlashProjectSelection.Local) {
                    "Selected"
                } else {
                    "Choose file"
                },
                onClick = onSelectLocalPackage
            )
        }
        item("bottom-spacer") {
            Spacer(modifier = Modifier.height(12.dp))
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
                .statusBarsPadding()
                .testTag("task_content_host")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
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
                displayName = "BL616 primary port",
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

private fun List<UsbSerialDevice>.resolveDebugMonitorDevice(
    portIndex: Int?,
    selectedDevice: UsbSerialDevice?
): UsbSerialDevice? {
    return portIndex?.let { requestedPortIndex ->
        firstOrNull { it.portIndex == requestedPortIndex }
    } ?: selectedDevice ?: firstOrNull()
}

private fun String.toMonitorLineEndingOrNull(): MonitorLineEnding? {
    return when (uppercase()) {
        MonitorLineEnding.None.name.uppercase() -> MonitorLineEnding.None
        MonitorLineEnding.LF.name.uppercase() -> MonitorLineEnding.LF
        MonitorLineEnding.CR.name.uppercase() -> MonitorLineEnding.CR
        MonitorLineEnding.CRLF.name.uppercase() -> MonitorLineEnding.CRLF
        else -> null
    }
}

private fun evidenceMonitorReviewState(): MonitorSessionState {
    return MonitorSessionState(
        availableDevices = listOf(
            UsbSerialDevice(
                deviceId = "evidence-usb",
                displayName = "bl616",
                vendorId = 0x1A86,
                productId = 0x7523,
                hasPermission = true
            )
        ),
        connectionState = MonitorConnectionState.Monitoring,
        owner = SessionOwner.Monitor,
        logs = listOf(
            "MOTTY v1.0.0 initializing...",
            "[OK] Serial connection established.",
            "clear-history should only reset visible monitor output"
        ),
        monitorLineEnding = MonitorLineEnding.CRLF,
        canSendMonitorInput = true
    )
}

private fun prototypeTunnelReviewState(): MonitorSessionState {
    val now = System.currentTimeMillis()
    return MonitorSessionState(
        availableDevices = listOf(
            UsbSerialDevice(
                deviceId = "prototype-tunnel-usb",
                displayName = "BL616 data port",
                vendorId = 0x1A86,
                productId = 0x7523,
                hasPermission = true
            )
        ),
        connectionState = MonitorConnectionState.ReconnectingTunnel,
        owner = SessionOwner.Tunnel,
        tunnelSession = TunnelSessionDto(
            tunnelId = "abc123def456",
            wsUrl = "/tunnel/abc123def456",
            state = "active",
            linkPath = "tunnels/abc123def456/tty",
            slavePath = "/dev/pts/5",
            createdAt = (now / 1000.0) - 60.0
        ),
        tunnelDiagnostics = TunnelDiagnostics(
            inboundFrames = 4,
            inboundBytes = 128,
            outboundFrames = 3,
            outboundBytes = 96,
            events = listOf(
                TunnelEventEntry(tsMs = now - 60_000, level = TunnelEventEntry.Level.INFO, message = "Session created: abc123def456"),
                TunnelEventEntry(tsMs = now - 59_000, level = TunnelEventEntry.Level.INFO, message = "Tunnel connected"),
                TunnelEventEntry(tsMs = now - 58_000, level = TunnelEventEntry.Level.INFO, message = "DTR=1 RTS=0"),
                TunnelEventEntry(tsMs = now - 30_000, level = TunnelEventEntry.Level.WARN, message = "Reconnecting tunnel..."),
                TunnelEventEntry(tsMs = now - 29_000, level = TunnelEventEntry.Level.ERROR, message = "Tunnel error: timeout")
            )
        )
    )
}

private fun prototypeFlashReviewState(): MonitorSessionState {
    return MonitorSessionState(
        availableDevices = listOf(
            UsbSerialDevice(
                deviceId = "prototype-flash-usb",
                displayName = "LC-BL616 USB CDC ECM Port 2",
                vendorId = 0x1A86,
                productId = 0x7523,
                hasPermission = true
            )
        ),
        connectionState = MonitorConnectionState.Flashing,
        owner = SessionOwner.Flash,
        flashProgress = FlashProgress(
            phase = "write",
            percent = 62,
            detail = "0x2300"
        )
    )
}

private fun prototypeFlashProjectState(): ProjectListUiState {
    return ProjectListUiState(
        isLoading = false,
        projects = listOf(
            ProjectSummary(
                id = "rev-20260424",
                name = "bl616-main_v1.2",
                chip = "bl616",
                erase = "chip erase",
                baudRate = 115_200,
                revision = "rev-20260424",
                packageInfo = ProjectPackageSummary(
                    available = true,
                    filename = "bl616-main_v1.2-rev-20260424.zip",
                    reason = ""
                ),
                isFlashReady = true,
                firmware = listOf(
                    ProjectFirmwareSummary(
                        name = "Boot2",
                        file = "boot2_bl616_isp_release_v8.1.8.bin",
                        addr = "0x0"
                    ),
                    ProjectFirmwareSummary(
                        name = "Partition",
                        file = "partition.bin",
                        addr = "0x00E000"
                    ),
                    ProjectFirmwareSummary(
                        name = "Application",
                        file = "application.bin",
                        addr = "0x010000"
                    )
                ),
                firmwareCount = 3
            )
        )
    )
}

private suspend fun presenterLoadProjects(
    presenter: ProjectListPresenter,
    baseUrl: String
): ProjectListUiState {
    return presenter.load(baseUrl)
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
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                textAlign = TextAlign.Center,
                maxLines = 1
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
internal fun ServiceConfigRoute(
    initialValue: String,
    endpointHistory: List<String> = emptyList(),
    onSave: (String) -> Unit
) {
    val valueState = rememberSaveable { mutableStateOf(initialValue) }
    val normalized = ServiceConfig.normalizeBaseUrl(valueState.value)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(ShellLayoutSpec.routePadding)
            .testTag("service_config_route"),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_endpoint_input"),
                label = { Text("Base URL") },
                supportingText = {
                    Text(normalized ?: "Enter a valid http(s) URL such as ${ServiceConfig.DEFAULT_BASE_URL}")
                },
                isError = normalized == null
            )
            Text(
                text = "Default fallback: ${ServiceConfig.DEFAULT_BASE_URL}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Reachability depends on device networking or port forwarding.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (endpointHistory.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Recent endpoints", style = MaterialTheme.typography.titleSmall)
                    endpointHistory.forEach { endpoint ->
                        TaskSecondaryButton(
                            text = endpoint,
                            modifier = Modifier.testTag("service_endpoint_history_item"),
                            onClick = { valueState.value = endpoint }
                        )
                    }
                }
            }
            TaskPrimaryButton(
                text = "Save and continue",
                enabled = normalized != null,
                modifier = Modifier.testTag("service_endpoint_save"),
                onClick = { normalized?.let(onSave) }
            )
        }
    }
}

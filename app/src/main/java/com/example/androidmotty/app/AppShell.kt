package com.example.androidmotty.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.androidmotty.feature.projects.ProjectListScreen
import com.example.androidmotty.feature.projects.ProjectRepository
import com.example.androidmotty.usb.Bl61xFlashProgrammer
import com.example.androidmotty.usb.AndroidUsbSerialManager
import okhttp3.OkHttpClient

object AppShell {
    fun startDestination(baseUrl: String?, debugLaunchRequest: DebugLaunchRequest = DebugLaunchRequest()): String {
        debugLaunchRequest.route?.let { return it }
        return if (baseUrl.isNullOrBlank()) {
            AppDestination.Config.route
        } else {
            AppDestination.Projects.route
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
                    navController.navigate(AppDestination.Projects.route) {
                        popUpTo(AppDestination.Config.route) { inclusive = true }
                    }
                }
            )
        }
        composable(AppDestination.Projects.route) {
            ProjectListScreen(
                baseUrl = currentBaseUrl.value.orEmpty(),
                repository = projectRepository,
                onOpenMonitor = {
                    navController.navigate(AppDestination.Monitor.route) {
                        launchSingleTop = true
                    }
                },
                onEditBaseUrl = {
                    navController.navigate(AppDestination.Config.route) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(AppDestination.Monitor.route) {
            UsbMonitorScreen(
                manager = usbSerialManager,
                tunnelClient = tunnelClient,
                projectRepository = projectRepository,
                firmwareArtifactSource = firmwareArtifactSource,
                flashProgrammer = flashProgrammer,
                baseUrl = currentBaseUrl.value.orEmpty(),
                onBack = { navController.popBackStack() }
            )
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
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "MOTTY Service", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Configure the base URL used for project discovery and tunnel sessions.",
            style = MaterialTheme.typography.bodyMedium
        )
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
        Button(
            onClick = { normalized?.let(onSave) },
            enabled = normalized != null
        ) {
            Text("Save and continue")
        }
    }
}

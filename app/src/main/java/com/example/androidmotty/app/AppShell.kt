package com.example.androidmotty.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.androidmotty.data.api.HttpMottyApi
import com.example.androidmotty.config.ServiceConfigStore
import com.example.androidmotty.feature.config.ServiceConfigScreen
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.feature.projects.ProjectListScreen
import com.example.androidmotty.feature.projects.ProjectRepository
import com.example.androidmotty.usb.AndroidUsbSerialManager
import okhttp3.OkHttpClient

object AppShell {
    fun startDestination(baseUrl: String?): String {
        return if (baseUrl.isNullOrBlank()) {
            AppDestination.Config.route
        } else {
            AppDestination.Projects.route
        }
    }
}

@Composable
fun AppShell(serviceConfigStore: ServiceConfigStore) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val currentBaseUrl = remember { mutableStateOf(serviceConfigStore.loadBaseUrl()) }
    val projectRepository = remember {
        ProjectRepository(api = HttpMottyApi(client = OkHttpClient()))
    }
    val usbSerialManager = remember { AndroidUsbSerialManager(context = context) }

    NavHost(
        navController = navController,
        startDestination = AppShell.startDestination(currentBaseUrl.value)
    ) {
        composable(AppDestination.Config.route) {
            ServiceConfigScreen(
                initialValue = currentBaseUrl.value.orEmpty(),
                onSave = { baseUrl ->
                    serviceConfigStore.saveBaseUrl(baseUrl)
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
                onBack = { navController.popBackStack() }
            )
        }
    }
}

package com.example.androidmotty.usb

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import org.junit.Rule
import org.junit.Test

class UsbMonitorScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rendersEmptyStateWhenNoUsbDevicesFound() {
        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onConnectTunnel = { _ -> },
                onDisconnect = {},
                projectState = ProjectListUiState(isLoading = false),
                selectedProjectId = null,
                onSelectProject = {},
                onStartFlash = { _ -> },
                onCancelFlash = {}
            )
        }

        composeRule.onNodeWithText("No USB serial devices found. Attach an OTG serial adapter and refresh.")
            .assertIsDisplayed()
    }

    @Test
    fun rendersLogsAndErrorState() {
        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(
                    connectionState = MonitorConnectionState.Error,
                    logs = listOf("boot ok", "rx 0x41"),
                    errorMessage = "USB permission denied"
                ),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onConnectTunnel = { _ -> },
                onDisconnect = {},
                projectState = ProjectListUiState(isLoading = false),
                selectedProjectId = null,
                onSelectProject = {},
                onStartFlash = { _ -> },
                onCancelFlash = {}
            )
        }

        composeRule.onNodeWithText("State: Error").assertIsDisplayed()
        composeRule.onNodeWithText("USB permission denied").assertIsDisplayed()
        composeRule.onNodeWithText("boot ok").assertIsDisplayed()
        composeRule.onNodeWithText("rx 0x41").assertIsDisplayed()
    }
}

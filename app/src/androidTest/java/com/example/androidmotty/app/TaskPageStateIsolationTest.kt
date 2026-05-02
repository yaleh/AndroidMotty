package com.example.androidmotty.app

import com.example.androidmotty.app.task.*
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TaskPageStateIsolationTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    @Test
    fun tunnelAndFlashKeepSelectedDeviceStateLocalToTheirOwnPages() {
        val devices = listOf(
            UsbSerialDevice(
                deviceId = "a",
                displayName = "Debug Probe A",
                vendorId = 0x1234,
                productId = 0x5678,
                hasPermission = true
            ),
            UsbSerialDevice(
                deviceId = "b",
                displayName = "Debug Probe B",
                vendorId = 0x1234,
                productId = 0x5679,
                hasPermission = true
            )
        )

        composeRule.setContent {
            var showTunnel by remember { mutableStateOf(true) }
            var tunnelSelectedDeviceId by remember { mutableStateOf<String?>(null) }
            var flashSelectedDeviceId by remember { mutableStateOf<String?>(null) }
            Column {
                TextButton(onClick = { showTunnel = true }) { Text("Show tunnel") }
                TextButton(onClick = { showTunnel = false }) { Text("Show flash") }
                if (showTunnel) {
                    TunnelTaskPage(
                        devices = devices,
                        endpointLabel = "https://api.motty.local:8443",
                        lockedMessage = null,
                        onRefresh = {},
                        onStartTunnel = { _: UsbSerialDevice, _: Int -> },
                        onDisconnect = {},
                        selectedDeviceId = tunnelSelectedDeviceId,
                        onSelectDevice = { tunnelSelectedDeviceId = it }
                    )
                } else {
                    FlashTaskPage(
                        devices = devices,
                        endpointLabel = "https://api.motty.local:8443",
                        projectState = ProjectListUiState(isLoading = false),
                        selectedProjectId = null,
                        flashProgress = null,
                        errorMessage = null,
                        lockedMessage = null,
                        onRefresh = {},
                        onStartFlash = {},
                        onCancelFlash = {},
                        onSelectProject = {},
                        owner = SessionOwner.None,
                        connectionState = MonitorConnectionState.Idle,
                        selectedDeviceId = flashSelectedDeviceId,
                        onSelectDevice = { flashSelectedDeviceId = it }
                    )
                }
            }
        }

        // Device selector is collapsed when no device is selected — open it first.
        composeRule.onNodeWithTag("tunnel_device_selector").performClick()
        composeRule.onNodeWithText("Debug Probe B").performClick()
        // After selection the header shows "VID:PID DisplayName" (e.g. "1234:5678 Debug Probe B").
        assertTrue(composeRule.onAllNodesWithText("Debug Probe B", substring = true).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithText("Show flash").performClick()
        composeRule.onNodeWithTag("flash_device_selector").performClick()
        composeRule.onNodeWithText("Debug Probe A").performClick()
        assertTrue(composeRule.onAllNodesWithText("Debug Probe A", substring = true).fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithText("Show tunnel").performClick()
        assertTrue(composeRule.onAllNodesWithText("Debug Probe B", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}

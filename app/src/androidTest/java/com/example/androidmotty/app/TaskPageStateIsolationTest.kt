package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Rule
import org.junit.Test

class TaskPageStateIsolationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
            Column {
                TunnelTaskPage(
                    devices = devices,
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {}
                )
                FlashTaskPage(
                    devices = devices,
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
                    selectedDeviceId = null,
                    onSelectDevice = {}
                )
            }
        }

        composeRule.onNodeWithText("Select Debug Probe B for Tunnel").performClick()
        composeRule.onNodeWithText("Tunnel target: Debug Probe B").assertIsDisplayed()
        composeRule.onNodeWithText("Flash target: No device selected").assertIsDisplayed()

        composeRule.onNodeWithText("Select Debug Probe A for Flash").performClick()
        composeRule.onNodeWithText("Flash target: Debug Probe A").assertIsDisplayed()
        composeRule.onNodeWithText("Tunnel target: Debug Probe B").assertIsDisplayed()
    }
}

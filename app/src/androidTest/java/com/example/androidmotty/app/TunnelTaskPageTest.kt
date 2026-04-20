package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TunnelTaskPageTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tunnelPageShowsTunnelOnlyControls() {
        composeRule.setContent {
            AndroidMottyTheme {
                TunnelTaskPage(
                    devices = listOf(
                        UsbSerialDevice(
                            deviceId = "usb0",
                            displayName = "USB Serial",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        )
                    ),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithText("Tunnel").assertIsDisplayed()
        composeRule.onNodeWithText("Serial target").assertIsDisplayed()
        composeRule.onNodeWithText("Tunnel link").assertIsDisplayed()
        composeRule.onNodeWithText("Start tunnel").assertIsDisplayed()
        composeRule.onNodeWithText("Disconnect tunnel").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh USB devices").assertIsDisplayed()
        composeRule.onNodeWithText("Baud rate").assertIsDisplayed()
        composeRule.onNodeWithText("2000000").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Keep the transport controls dense and task-local.")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Shell input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Start flash").fetchSemanticsNodes().isEmpty())
    }
}

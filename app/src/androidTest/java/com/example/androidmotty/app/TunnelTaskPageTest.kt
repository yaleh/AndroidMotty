package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.TunnelDiagnostics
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
                    endpointLabel = "http://transformer.jx.lrfz.com:8765",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    tunnelDiagnostics = TunnelDiagnostics(
                        inboundFrames = 12,
                        inboundBytes = 992,
                        outboundFrames = 10,
                        outboundBytes = 744,
                        lastEvent = "WebSocket opened",
                        lastError = "timeout"
                    ),
                    owner = SessionOwner.Tunnel,
                    connectionState = MonitorConnectionState.ReconnectingTunnel
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_endpoint_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_status_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_primary_action").assertIsDisplayed()
        composeRule.onNodeWithText("http://transformer.jx.lrfz.com:8765").assertIsDisplayed()
        composeRule.onNodeWithText("2000000").assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSION GRANTED").assertIsDisplayed()
        composeRule.onNodeWithText("WebSocket opened").assertIsDisplayed()
        composeRule.onNodeWithText("timeout").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("transformer.jx.lrfz.com:8765").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Tunnel link").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Disconnect tunnel").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Refresh USB devices").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Baud rate").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Keep the transport controls dense and task-local.")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Shell input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Start flash").fetchSemanticsNodes().isEmpty())
    }
}

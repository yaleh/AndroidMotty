package com.example.androidmotty.usb

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SessionOwner
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                onDisconnect = {},
                onSendMonitorInput = {},
                onSetMonitorLineEnding = {}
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
                onDisconnect = {},
                onSendMonitorInput = {},
                onSetMonitorLineEnding = {}
            )
        }

        composeRule.onNodeWithText("State: Error").assertIsDisplayed()
        composeRule.onNodeWithText("USB permission denied").assertIsDisplayed()
        composeRule.onNodeWithText("boot ok").assertIsDisplayed()
        composeRule.onNodeWithText("rx 0x41").assertIsDisplayed()
    }

    @Test
    fun enablesMonitorInputControlsWhenMonitorOwnsSession() {
        var sentText: String? = null

        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(
                    connectionState = MonitorConnectionState.Monitoring,
                    owner = SessionOwner.Monitor,
                    canSendMonitorInput = true
                ),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onDisconnect = {},
                onSendMonitorInput = { sentText = it },
                onSetMonitorLineEnding = {}
            )
        }

        composeRule.onNodeWithText("Shell input").assertIsDisplayed()
        composeRule.onNodeWithText("Send").assertIsNotEnabled()
        composeRule.onNodeWithText("Shell input").performTextInput("help")
        composeRule.onNodeWithText("Send").assertIsEnabled()
        composeRule.onNodeWithText("Send").performClick()

        assertEquals("help", sentText)
        composeRule.onNodeWithText("LF").assertIsDisplayed()
    }

    @Test
    fun disablesMonitorInputControlsOutsideMonitorOwnership() {
        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(
                    connectionState = MonitorConnectionState.Tunneling,
                    owner = SessionOwner.Tunnel,
                    canSendMonitorInput = false
                ),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onDisconnect = {},
                onSendMonitorInput = {},
                onSetMonitorLineEnding = {}
            )
        }

        composeRule.onNodeWithText("Shell input").assertIsNotEnabled()
        composeRule.onNodeWithText("Send").assertIsNotEnabled()
        composeRule.onNodeWithText("No line ending").assertIsNotEnabled()
        composeRule.onNodeWithText("LF").assertIsNotEnabled()
        composeRule.onNodeWithText("CRLF").assertIsNotEnabled()
    }

    @Test
    fun hidesFlashSectionWhileMonitorOwnsSession() {
        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(
                    connectionState = MonitorConnectionState.Monitoring,
                    owner = SessionOwner.Monitor,
                    canSendMonitorInput = true
                ),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onDisconnect = {},
                onSendMonitorInput = {},
                onSetMonitorLineEnding = {}
            )
        }

        composeRule.onNodeWithText("Interactive Monitor").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Selected for flashing").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun monitorPageDoesNotExposeTunnelOrFlashPrimaryActions() {
        composeRule.setContent {
            UsbMonitorScreen(
                state = MonitorSessionState(
                    availableDevices = listOf(
                        UsbSerialDevice(
                            deviceId = "usb0",
                            displayName = "USB Serial",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        )
                    ),
                    connectionState = MonitorConnectionState.Idle,
                    owner = SessionOwner.None
                ),
                onBack = {},
                onRefresh = {},
                onConnect = { _ -> },
                onDisconnect = {},
                onSendMonitorInput = {},
                onSetMonitorLineEnding = {}
            )
        }

        assertTrue(composeRule.onAllNodesWithText("Open tunnel").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Flash selected project").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isEmpty())
    }
}

package com.example.androidmotty.usb

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.androidmotty.ui.theme.AndroidMottyTheme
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
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithText("Serial target").assertIsDisplayed()
        composeRule.onNodeWithText("Baud 2000000").assertIsDisplayed()
        composeRule.onNodeWithText("Perm pending").assertIsDisplayed()
        composeRule.onNodeWithText("Connect").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("Attach an OTG serial adapter, then refresh.")
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Lead with the target card, then keep session and log controls compact.")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun rendersLogsAndErrorState() {
        composeRule.setContent {
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithText("Console").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Session status").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Live log").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Interactive Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Line ending: LF").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_console_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_output").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithText(">").assertIsDisplayed()
        composeRule.onNodeWithText("Perm pending").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("State: Error").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Owner: None").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("USB permission denied").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("boot ok").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("rx 0x41").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun enablesMonitorInputControlsWhenMonitorOwnsSession() {
        var sentText: String? = null

        composeRule.setContent {
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_output").assertIsDisplayed()
        composeRule.onNodeWithText(">").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_input").assertIsDisplayed()
        composeRule.onNodeWithText("Console").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Interactive Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("State: Monitoring").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Owner: Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("TX").assertIsNotEnabled()
        composeRule.onNodeWithTag("monitor_console_input").performTextInput("help")
        composeRule.onNodeWithText("TX").assertIsEnabled()
        composeRule.onNodeWithText("TX").performClick()

        assertEquals("help", sentText)
        composeRule.onNodeWithText("LF").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("No line ending").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun disablesMonitorInputControlsOutsideMonitorOwnership() {
        composeRule.setContent {
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_input").assertIsNotEnabled()
        assertTrue(composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("TX").assertIsNotEnabled()
        composeRule.onNodeWithText("LF").assertIsNotEnabled()
        assertTrue(composeRule.onAllNodesWithText("No line ending").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("CRLF").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun hidesFlashSectionWhileMonitorOwnsSession() {
        composeRule.setContent {
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithText("Console").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Selected for flashing").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun monitorPageDoesNotExposeTunnelOrFlashPrimaryActions() {
        composeRule.setContent {
            AndroidMottyTheme {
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
        }

        composeRule.onNodeWithText("Connect").assertIsDisplayed().assertIsEnabled()
        assertTrue(composeRule.onAllNodesWithText("Open tunnel").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Flash selected project").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isEmpty())
    }
}

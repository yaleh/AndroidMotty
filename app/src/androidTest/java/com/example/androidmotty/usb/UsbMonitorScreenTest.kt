package com.example.androidmotty.usb

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.example.androidmotty.app.HostedComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.app.assertContainsColor
import com.example.androidmotty.feature.monitor.UsbMonitorScreen
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionState
import com.example.androidmotty.usb.SerialDiagnostics
import com.example.androidmotty.usb.SessionOwner
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbMonitorScreenTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    private var destructiveColor: Color = Color.Unspecified

    @Test
    fun rendersEmptyStateWhenNoUsbDevicesFound() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                UsbMonitorScreen(
                    state = MonitorSessionState(),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_device_icon").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_device_selector").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Console").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("2000000").assertIsDisplayed()
        composeRule.onNodeWithText("No serial target detected.").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PERMISSION PENDING").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_refresh_action").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Refresh USB devices").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_connect_action").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("CONNECT").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Connect").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("No device selected").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Lead with the target card, then keep session and log controls compact.")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun rendersLogsAndErrorState() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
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
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Console").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Session status").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Live log").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Interactive Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Line ending: LF").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_console_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_output").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_connect_action").assertIsDisplayed()
        composeRule.onNodeWithText("CONNECT").assertIsDisplayed()
        composeRule.onNodeWithText(">").assertIsDisplayed()
        composeRule.onNodeWithText("USB permission denied").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PERMISSION PENDING").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("State: Error").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Owner: None").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("boot ok").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("rx 0x41").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun exposesCompactSerialDiagnosticsForLiveSessionDebugging() {
        composeRule.setContent {
            AndroidMottyTheme {
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        connectionState = MonitorConnectionState.ReconnectingTunnel,
                        owner = SessionOwner.Tunnel,
                        serialDiagnostics = SerialDiagnostics(
                            sessionId = 7,
                            physicalDeviceId = "2002",
                            portIndex = 0,
                            lastEvent = "monitor_reader_read",
                            readerActive = true
                        )
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_serial_diagnostics").assertIsDisplayed()
        composeRule.onNodeWithText("Session 7 | Port 2002:0 | reconnecting").assertIsDisplayed()
        composeRule.onNodeWithText("Reader active | monitor_reader_read").assertIsDisplayed()
    }

    @Test
    fun enablesMonitorInputControlsWhenMonitorOwnsSession() {
        var sentText: String? = null

        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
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
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_output").assertIsDisplayed()
        composeRule.onNodeWithText(">").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_input").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Console").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Interactive Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("State: Monitoring").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Owner: Monitor").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("TX").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_line_ending_chip").assertIsEnabled()
        composeRule.onNodeWithTag("monitor_send_action").assertIsNotEnabled()
        composeRule.onNodeWithTag("monitor_console_input").performTextInput("help")
        composeRule.onNodeWithTag("monitor_send_action").assertIsEnabled()
        composeRule.onNodeWithTag("monitor_send_action").performClick()

        assertEquals("help", sentText)
        composeRule.onNodeWithText("LF").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("No line ending").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun disablesMonitorInputControlsOutsideMonitorOwnership() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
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
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_console_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_input").assertIsNotEnabled()
        assertTrue(composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("TX").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_send_action").assertIsNotEnabled()
        composeRule.onNodeWithTag("monitor_line_ending_chip").assertIsNotEnabled()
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
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("Console").fetchSemanticsNodes().isEmpty())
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
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_connect_action").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("CONNECT").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Open tunnel").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Flash selected project").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun monitorPageDistinguishesSiblingPortsInSelectionUi() {
        composeRule.setContent {
            AndroidMottyTheme {
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        availableDevices = listOf(
                            UsbSerialDevice(
                                deviceId = "usb0:0",
                                physicalDeviceId = "usb0",
                                portIndex = 0,
                                portCount = 2,
                                displayName = "Dual CDC",
                                vendorId = 0x1234,
                                productId = 0x5678,
                                hasPermission = true
                            ),
                            UsbSerialDevice(
                                deviceId = "usb0:1",
                                physicalDeviceId = "usb0",
                                portIndex = 1,
                                portCount = 2,
                                displayName = "Dual CDC",
                                vendorId = 0x1234,
                                productId = 0x5678,
                                hasPermission = true
                            )
                        )
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {},
                    selectedDeviceIdOverride = "usb0:1",
                    onSelectedDeviceIdChange = {}
                )
            }
        }

        composeRule.onNodeWithText("1234:5678 Dual CDC Port 2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Dual CDC Port 1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("monitor_device_selector").performClick()
        composeRule.onNodeWithText("Dual CDC Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("Dual CDC Port 2").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 2").assertIsDisplayed()
    }

    @Test
    fun monitorPageExposesCommonBaudSelectorWhenIdle() {
        var baudDraft = "2000000"
        composeRule.setContent {
            AndroidMottyTheme {
                var localBaudDraft by remember { mutableStateOf(baudDraft) }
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
                        )
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {},
                    baudRateDraft = localBaudDraft,
                    onBaudRateDraftChange = {
                        localBaudDraft = it
                        baudDraft = it
                    }
                )
            }
        }

        composeRule.onNodeWithTag("monitor_baud_input").assertIsEnabled()
        composeRule.onNodeWithTag("monitor_baud_input").performClick()
        composeRule.onNodeWithText("115200").performClick()
        composeRule.runOnIdle {
            assertEquals("115200", baudDraft)
        }
    }

    @Test
    fun monitorPagePreservesNonPresetBaudInSelector() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("1500000") }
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
                        )
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {},
                    baudRateDraft = baudDraft,
                    onBaudRateDraftChange = { baudDraft = it }
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("monitor_baud_input").performClick()
        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun monitorPageLocksBaudEditingWhileMonitorOwnsSession() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                destructiveColor = androidx.compose.material3.MaterialTheme.colorScheme.error
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        connectionState = MonitorConnectionState.Monitoring,
                        owner = SessionOwner.Monitor,
                        availableDevices = listOf(
                            UsbSerialDevice(
                                deviceId = "usb0",
                                displayName = "USB Serial",
                                vendorId = 0x1234,
                                productId = 0x5678,
                                hasPermission = true
                            )
                        )
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {},
                    baudRateDraft = baudDraft,
                    onBaudRateDraftChange = { baudDraft = it }
                )
            }
        }

        composeRule.onNodeWithTag("monitor_baud_input").assertIsNotEnabled()
    }

    @Test
    fun monitorDisconnectActionUsesDestructiveColor() {
        composeRule.setContent {
            AndroidMottyTheme {
                Box(Modifier.navigationBarsPadding()) {
                    destructiveColor = androidx.compose.material3.MaterialTheme.colorScheme.error
                    UsbMonitorScreen(
                        state = MonitorSessionState(
                            connectionState = MonitorConnectionState.Monitoring,
                            owner = SessionOwner.Monitor,
                            availableDevices = listOf(
                                UsbSerialDevice(
                                    deviceId = "usb0",
                                    displayName = "USB Serial",
                                    vendorId = 0x1234,
                                    productId = 0x5678,
                                    hasPermission = true
                                )
                            ),
                            canSendMonitorInput = true
                        ),
                        onBack = {},
                        onRefresh = {},
                        onConnect = { _ -> },
                        onDisconnect = {},
                        onSendMonitorInput = {},
                        onClearMonitorHistory = {},
                        onSetMonitorLineEnding = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("monitor_connect_action").assertContainsColor(destructiveColor)
    }

    @Test
    fun exposesClearHistoryActionForVisibleConsoleOutput() {
        var cleared = 0

        composeRule.setContent {
            AndroidMottyTheme {
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        connectionState = MonitorConnectionState.Monitoring,
                        owner = SessionOwner.Monitor,
                        logs = listOf("boot ok"),
                        canSendMonitorInput = true
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = { cleared += 1 },
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_clear_history_action").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("monitor_clear_history_action").performClick()

        assertEquals(1, cleared)
    }

    @Test
    fun monitorConsoleOwnsScrollWhileDeviceAndFooterStayFixed() {
        composeRule.setContent {
            AndroidMottyTheme {
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        connectionState = MonitorConnectionState.Monitoring,
                        owner = SessionOwner.Monitor,
                        logs = (1..80).map { "rx line $it" },
                        canSendMonitorInput = true
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_output").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_input_row").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_console_controls_row").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_connect_action").assertIsDisplayed()

        composeRule.onNodeWithTag("monitor_console_output")
            .assert(hasScrollAction())
        composeRule.onNodeWithTag("monitor_screen")
            .assert(isNotScrollable())

        val deviceTop = composeRule.onNodeWithTag("monitor_device_panel").getUnclippedBoundsInRoot().top
        val inputTop = composeRule.onNodeWithTag("monitor_console_input_row").getUnclippedBoundsInRoot().top
        val controlsTop = composeRule.onNodeWithTag("monitor_console_controls_row").getUnclippedBoundsInRoot().top
        val actionTop = composeRule.onNodeWithTag("monitor_connect_action").getUnclippedBoundsInRoot().top
        val outputBounds = composeRule.onNodeWithTag("monitor_console_output").getUnclippedBoundsInRoot()

        assertTrue(outputBounds.top > deviceTop)
        assertTrue(inputTop > outputBounds.top)
        assertTrue(controlsTop > inputTop)
        assertTrue(actionTop > controlsTop)
    }

    @Test
    fun monitorClearActionLivesInFooterControlsBelowInput() {
        composeRule.setContent {
            AndroidMottyTheme {
                UsbMonitorScreen(
                    state = MonitorSessionState(
                        connectionState = MonitorConnectionState.Monitoring,
                        owner = SessionOwner.Monitor,
                        logs = listOf("boot ok"),
                        canSendMonitorInput = true
                    ),
                    onBack = {},
                    onRefresh = {},
                    onConnect = { _ -> },
                    onDisconnect = {},
                    onSendMonitorInput = {},
                    onClearMonitorHistory = {},
                    onSetMonitorLineEnding = {}
                )
            }
        }

        composeRule.onNodeWithTag("monitor_console_controls_row").assertIsDisplayed()
        composeRule.onNodeWithTag("monitor_clear_history_action").assertIsDisplayed()

        val outputBottom = composeRule.onNodeWithTag("monitor_console_output").getUnclippedBoundsInRoot().bottom
        val inputTop = composeRule.onNodeWithTag("monitor_console_input_row").getUnclippedBoundsInRoot().top
        val controlsTop = composeRule.onNodeWithTag("monitor_console_controls_row").getUnclippedBoundsInRoot().top
        val clearTop = composeRule.onNodeWithTag("monitor_clear_history_action").getUnclippedBoundsInRoot().top

        assertTrue(inputTop >= outputBottom)
        assertTrue(controlsTop >= inputTop)
        assertTrue(clearTop >= controlsTop)
    }

    private fun hasScrollAction(): SemanticsMatcher {
        return SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)
    }

    private fun isNotScrollable(): SemanticsMatcher {
        return SemanticsMatcher("is not scrollable") { node ->
            !node.config.contains(SemanticsActions.ScrollBy)
        }
    }
}

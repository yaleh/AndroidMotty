package com.example.androidmotty.app

import com.example.androidmotty.app.task.*
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.data.api.TunnelSessionDto
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.TunnelDiagnostics
import com.example.androidmotty.usb.TunnelEventEntry
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TunnelTaskPageTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    private var destructiveColor: Color = Color.Unspecified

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
                        events = listOf(
                            TunnelEventEntry(tsMs = 0L, level = TunnelEventEntry.Level.INFO, message = "WebSocket opened"),
                            TunnelEventEntry(tsMs = 1L, level = TunnelEventEntry.Level.ERROR, message = "timeout")
                        )
                    ),
                    owner = SessionOwner.Tunnel,
                    connectionState = MonitorConnectionState.ReconnectingTunnel
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_endpoint_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_status_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tunnel_primary_action").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("http://transformer.jx.lrfz.com:8765").assertIsDisplayed()
        composeRule.onNodeWithText("2000000").assertIsDisplayed()
        composeRule.onNodeWithText("Ready for selected device.").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PERMISSION GRANTED").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("WebSocket opened").assertIsDisplayed()
        composeRule.onNodeWithText("timeout").assertIsDisplayed()
        composeRule.onNodeWithText("DISCONNECT").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("transformer.jx.lrfz.com:8765").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Tunnel link").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithContentDescription("Disconnect tunnel").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Refresh USB devices").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Baud rate").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Keep the transport controls dense and task-local.")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(composeRule.onAllNodesWithText("Shell input").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Start flash").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun tunnelPageShowsConnectWhenIdleWithReadyDevice() {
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
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_primary_action").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("CONNECT").assertIsDisplayed()
    }

    @Test
    fun tunnelPageExposesCommonBaudSelectorWhenIdle() {
        var baudDraft = "2000000"
        composeRule.setContent {
            AndroidMottyTheme {
                var localBaudDraft by remember { mutableStateOf(baudDraft) }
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
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    baudRateDraft = localBaudDraft,
                    onBaudRateDraftChange = {
                        localBaudDraft = it
                        baudDraft = it
                    }
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_baud_input").assertIsEnabled()
        composeRule.onNodeWithTag("tunnel_baud_input").performClick()
        composeRule.onNodeWithText("115200").performClick()
        composeRule.runOnIdle {
            assertTrue(baudDraft == "115200")
        }
    }

    @Test
    fun tunnelPagePreservesNonPresetBaudInSelector() {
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
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    baudRateDraft = "1500000",
                    onBaudRateDraftChange = {}
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("tunnel_baud_input").performClick()
        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun tunnelPageLocksBaudEditingWhileTunnelOwnsSession() {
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
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.Tunnel,
                    connectionState = MonitorConnectionState.Tunneling,
                    baudRateDraft = "2000000",
                    onBaudRateDraftChange = {}
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_baud_input").assertIsNotEnabled()
    }

    @Test
    fun tunnelDisconnectActionUsesDestructiveColor() {
        composeRule.setContent {
            AndroidMottyTheme {
                destructiveColor = androidx.compose.material3.MaterialTheme.colorScheme.error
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
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.Tunnel,
                    connectionState = MonitorConnectionState.Tunneling
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_primary_action").assertContainsColor(destructiveColor)
    }

    @Test
    fun tunnelPageKeepsEndpointCardButRemovesVisibleServiceEndpointTitle() {
        var edits = 0

        composeRule.setContent {
            AndroidMottyTheme {
                TunnelTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "http://localhost",
                    lockedMessage = null,
                    onRefresh = {},
                    onEditEndpoint = { edits += 1 },
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithTag("tunnel_endpoint_panel").assertIsDisplayed()
        composeRule.onNodeWithText("http://localhost").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Service endpoint").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("endpoint_edit_action").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertTrue(edits == 1)
        }
    }

    @Test
    fun tunnelPageDistinguishesSiblingPortsInSelectionUi() {
        composeRule.setContent {
            AndroidMottyTheme {
                TunnelTaskPage(
                    devices = listOf(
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
                    ),
                    endpointLabel = "https://api.motty.local:8443",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0:1"
                )
            }
        }

        composeRule.onNodeWithText("1234:5678 Dual CDC Port 2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Dual CDC Port 1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("tunnel_device_selector").performClick()
        composeRule.onNodeWithText("Dual CDC Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("Dual CDC Port 2").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 2").assertIsDisplayed()
    }

    @Test
    fun tunnelInfoPanelShowsCopyAllWhenCollapsed() {
        composeRule.setContent {
            AndroidMottyTheme {
                TunnelTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "http://test.local",
                    lockedMessage = null,
                    onRefresh = {},
                    onStartTunnel = { _, _ -> },
                    onDisconnect = {},
                    tunnelSession = TunnelSessionDto(
                        tunnelId = "abc123",
                        wsUrl = "/tunnel/abc123",
                        state = "active",
                        linkPath = "tunnels/abc123/tty",
                        slavePath = "/dev/pts/5",
                        createdAt = 1000.0
                    )
                )
            }
        }

        composeRule.onNodeWithText("Copy All").assertIsDisplayed()
    }

    private fun testDevice(hasPermission: Boolean = true): UsbSerialDevice {
        return UsbSerialDevice(
            deviceId = "usb0",
            displayName = "USB Serial",
            vendorId = 0x1234,
            productId = 0x5678,
            hasPermission = hasPermission
        )
    }
}

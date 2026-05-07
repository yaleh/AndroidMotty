package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import com.example.androidmotty.data.api.MottyApi
import com.example.androidmotty.data.api.ProjectDto
import com.example.androidmotty.data.api.TunnelClient
import com.example.androidmotty.data.api.TunnelConnection
import com.example.androidmotty.data.api.TunnelEvent
import com.example.androidmotty.data.api.TunnelSessionDto
import com.example.androidmotty.usb.TunnelEventEntry
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorSessionRuntimeTest {
    @Test
    fun `MonitorSessionState default line ending is LF`() {
        assertEquals(MonitorLineEnding.LF, MonitorSessionState().monitorLineEnding)
    }

    @Test
    fun `connect monitor requests permission opens connection and appends logs`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1:1",
            physicalDeviceId = "usb-1",
            portIndex = 1,
            portCount = 2,
            displayName = "BL616 Demo Board",
            vendorId = 0x1A86,
            productId = 0x7523,
            hasPermission = false
        )
        val openedDevices = mutableListOf<UsbSerialDevice>()
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection),
                openedDevices = openedDevices
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.refreshDevices()
        runtime.connectMonitor(device, baudRate = 2_000_000)
        connection.enqueueRead("boot ok".encodeToByteArray())
        advanceUntilIdle()

        val state = runtime.state
        assertEquals(MonitorConnectionState.Monitoring, state.connectionState)
        assertEquals(SessionOwner.Monitor, state.owner)
        assertEquals(listOf("BL616 Demo Board"), state.availableDevices.map { it.displayName })
        assertTrue(state.logs.any { it.contains("boot ok") })
        assertEquals(listOf(ControlLineState(true, true)), connection.controlLineStates)
        assertEquals(listOf(device), openedDevices)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `connect tunnel owns serial session and bridges bytes both directions`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1:1",
            physicalDeviceId = "usb-1",
            portIndex = 1,
            portCount = 2,
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val openedDevices = mutableListOf<UsbSerialDevice>()
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial),
                openedDevices = openedDevices
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()

        serial.enqueueRead("serial->ws".encodeToByteArray())
        tunnel.emit(TunnelEvent.BytesReceived("ws->serial".encodeToByteArray()))
        advanceUntilIdle()

        assertEquals(MonitorConnectionState.Tunneling, runtime.state.connectionState)
        assertEquals(SessionOwner.Tunnel, runtime.state.owner)
        assertArrayEquals("serial->ws".encodeToByteArray(), tunnel.sent.single())
        assertArrayEquals("ws->serial".encodeToByteArray(), serial.writes.single())
        assertEquals(listOf(ControlLineState(true, true)), serial.controlLineStates)
        assertEquals(1, runtime.state.tunnelDiagnostics.outboundFrames)
        assertEquals("serial->ws".encodeToByteArray().size.toLong(), runtime.state.tunnelDiagnostics.outboundBytes)
        assertEquals(1, runtime.state.tunnelDiagnostics.inboundFrames)
        assertEquals("ws->serial".encodeToByteArray().size.toLong(), runtime.state.tunnelDiagnostics.inboundBytes)
        // Byte frames do not append to the events list — only lifecycle events do
        assertTrue(runtime.state.tunnelDiagnostics.events.none { it.message.startsWith("Serial ->") || it.message.startsWith("Tunnel ->") })
        assertTrue(runtime.state.tunnelDiagnostics.events.any { it.level == TunnelEventEntry.Level.INFO })
        assertEquals(listOf(device), openedDevices)

        runtime.disconnectAndAwait()
        assertTrue(serial.closed)
        assertTrue(tunnel.closed)
    }

    @Test
    fun `signal frame from tunnel calls setControlLines on serial connection`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1:1",
            physicalDeviceId = "usb-1",
            portIndex = 1,
            portCount = 2,
            displayName = "Signal Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        serial.enqueueTimeout()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()

        tunnel.emit(TunnelEvent.SignalReceived(dataTerminalReady = false, requestToSend = true))
        advanceUntilIdle()

        assertEquals(
            listOf(
                ControlLineState(dataTerminalReady = true, requestToSend = true),
                ControlLineState(dataTerminalReady = false, requestToSend = true)
            ),
            serial.controlLineStates
        )

        tunnel.emit(TunnelEvent.SignalReceived(dataTerminalReady = true, requestToSend = false))
        advanceUntilIdle()

        assertEquals(
            ControlLineState(dataTerminalReady = true, requestToSend = false),
            serial.controlLineStates[2]
        )

        runtime.disconnectAndAwait()
    }

    @Test
    fun `tunnel diagnostics record websocket failures for debugging`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 60_000
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        tunnel.emit(TunnelEvent.Failure(IllegalStateException("ws stalled")))
        runCurrent()

        assertEquals(MonitorConnectionState.ReconnectingTunnel, runtime.state.connectionState)
        val lastEvent = runtime.state.tunnelDiagnostics.events.last()
        assertEquals(TunnelEventEntry.Level.ERROR, lastEvent.level)
        assertTrue(lastEvent.message.contains("ws stalled"))
        assertEquals("ws stalled", runtime.state.errorMessage)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `tunnel failure reconnects while owner remains tunnel`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Reconnect Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val firstSerial = FakeSerialConnection()
        val secondSerial = FakeSerialConnection()
        val firstTunnel = FakeTunnelConnection()
        val secondTunnel = FakeTunnelConnection()
        val tunnelClient = FakeTunnelClient(firstTunnel, secondTunnel)
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(firstSerial, secondSerial)
            ),
            tunnelClient = tunnelClient,
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()

        firstTunnel.emit(TunnelEvent.Closed(1006, "link lost"))
        advanceUntilIdle()

        assertEquals(2, tunnelClient.connectCalls.size)
        assertTrue(firstSerial.closed)
        assertTrue(firstTunnel.closed)
        assertEquals(MonitorConnectionState.Tunneling, runtime.state.connectionState)
        assertEquals(SessionOwner.Tunnel, runtime.state.owner)

        runtime.disconnectAndAwait()
        assertTrue(secondSerial.closed)
        assertTrue(secondTunnel.closed)
    }

    @Test
    fun `disconnect closes active session resources`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Loopback Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        runtime.disconnectAndAwait()

        assertTrue(connection.closed)
        assertEquals(MonitorConnectionState.Disconnected, runtime.state.connectionState)
        assertEquals(SessionOwner.None, runtime.state.owner)
        assertFalse(runtime.state.logs.isNotEmpty())
    }

    @Test
    fun `send monitor input writes bytes with configured line ending while monitor owns session`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        runtime.setMonitorLineEnding(MonitorLineEnding.CRLF)
        runtime.sendMonitorInput("help")
        advanceUntilIdle()

        assertTrue(runtime.state.canSendMonitorInput)
        assertEquals(MonitorLineEnding.CRLF, runtime.state.monitorLineEnding)
        assertArrayEquals("help\r\n".encodeToByteArray(), connection.writes.single())
        assertEquals(null, runtime.state.lastMonitorSendError)
        assertEquals(1L, runtime.state.serialDiagnostics.sessionId)
        assertEquals(6, runtime.state.serialDiagnostics.lastWriteBytes)
        assertEquals("monitor_send", runtime.state.serialDiagnostics.lastEvent)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `send monitor input is rejected outside monitor ownership`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        runtime.sendMonitorInput("help")
        advanceUntilIdle()

        assertFalse(runtime.state.canSendMonitorInput)
        assertEquals("Monitor input is only available while monitor mode owns the session", runtime.state.lastMonitorSendError)
        assertTrue(serial.writes.isEmpty())

        runtime.disconnectAndAwait()
    }

    @Test
    fun `send monitor input without line ending writes raw bytes`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        runtime.setMonitorLineEnding(MonitorLineEnding.None)
        runtime.sendMonitorInput("status")
        advanceUntilIdle()

        assertArrayEquals("status".encodeToByteArray(), connection.writes.single())
        assertEquals(MonitorLineEnding.None, runtime.state.monitorLineEnding)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `clear monitor history removes visible console lines without changing session ownership`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        connection.enqueueRead("boot ok".encodeToByteArray())
        advanceUntilIdle()
        runtime.sendMonitorInput("help")
        advanceUntilIdle()

        assertTrue(runtime.state.logs.isNotEmpty())
        assertEquals(SessionOwner.Monitor, runtime.state.owner)
        assertEquals(MonitorConnectionState.Monitoring, runtime.state.connectionState)

        runtime.clearMonitorHistory()

        assertTrue(runtime.state.logs.isEmpty())
        assertEquals(null, runtime.state.lastMonitorSendError)
        assertEquals(SessionOwner.Monitor, runtime.state.owner)
        assertEquals(MonitorConnectionState.Monitoring, runtime.state.connectionState)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `monitor output merges ansi wrapped command echo into one visible line`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        connection.enqueueRead("\u001B[0m".encodeToByteArray())
        connection.enqueueRead("h".encodeToByteArray())
        connection.enqueueRead("\u001B[0m".encodeToByteArray())
        connection.enqueueRead("\u001B[0me\u001B[0m\u001B[0ml\u001B[0m\u001B[0mp\u001B[0m\u001B[0m\r\n".encodeToByteArray())
        advanceUntilIdle()

        assertTrue(runtime.state.logs.contains("help"))
        assertFalse(runtime.state.logs.contains("h"))

        runtime.disconnectAndAwait()
    }

    @Test
    fun `repeated monitor connect on same device reuses active session instead of reopening port`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val openedDevices = mutableListOf<UsbSerialDevice>()
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection),
                openedDevices = openedDevices
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()

        assertEquals(listOf(device), openedDevices)
        assertEquals(1L, runtime.state.serialDiagnostics.sessionId)
        assertEquals("session_reused", runtime.state.serialDiagnostics.lastEvent)
        assertEquals("connect_monitor", runtime.state.serialDiagnostics.lastTrigger)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `monitor session diagnostics track latest serial read activity`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Shell Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectMonitor(device, 115200)
        advanceUntilIdle()
        connection.enqueueRead("boot".encodeToByteArray())
        advanceUntilIdle()

        assertEquals(1L, runtime.state.serialDiagnostics.sessionId)
        assertEquals(device.deviceId, runtime.state.serialDiagnostics.deviceId)
        assertEquals(115200, runtime.state.serialDiagnostics.baudRate)
        assertEquals(4, runtime.state.serialDiagnostics.lastReadBytes)
        assertEquals("62 6F 6F 74", runtime.state.serialDiagnostics.lastReadHex)
        assertEquals("monitor_reader_read", runtime.state.serialDiagnostics.lastEvent)
        assertTrue(runtime.state.serialDiagnostics.readerActive)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `idle reader events are throttled by elapsed time`() {
        assertTrue(shouldRecordReaderIdleEvent(lastRecordedAtMs = null, nowMs = 100, throttleMs = 20))
        assertFalse(shouldRecordReaderIdleEvent(lastRecordedAtMs = 100, nowMs = 119, throttleMs = 20))
        assertTrue(shouldRecordReaderIdleEvent(lastRecordedAtMs = 100, nowMs = 120, throttleMs = 20))
    }

    @Test
    fun `tunnel reconnect assigns a new serial session id`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Reconnect Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val firstSerial = FakeSerialConnection()
        val secondSerial = FakeSerialConnection()
        val firstTunnel = FakeTunnelConnection()
        val secondTunnel = FakeTunnelConnection()
        val tunnelClient = FakeTunnelClient(firstTunnel, secondTunnel)
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(firstSerial, secondSerial)
            ),
            tunnelClient = tunnelClient,
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        assertEquals(1L, runtime.state.serialDiagnostics.sessionId)

        firstTunnel.emit(TunnelEvent.Closed(1006, "link lost"))
        advanceUntilIdle()

        assertEquals(2L, runtime.state.serialDiagnostics.sessionId)
        assertEquals("reconnect_tunnel:http://192.168.3.246:8765", runtime.state.serialDiagnostics.lastTrigger)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `start flash owns session and reports progress`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1:1",
            physicalDeviceId = "usb-1",
            portIndex = 1,
            portCount = 2,
            displayName = "BL616 Flash Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val openedDevices = mutableListOf<UsbSerialDevice>()
        val connection = FakeSerialConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection),
                openedDevices = openedDevices
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            firmwareArtifactSource = FakeFirmwareArtifactSource(),
            flashProgrammer = FakeFlashProgrammer(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.startFlash(
            device = device,
            baseUrl = "http://192.168.3.246:8765",
            project = demoProject(),
            baudRate = 2_000_000
        )
        advanceUntilIdle()

        assertEquals(SessionOwner.None, runtime.state.owner)
        assertEquals(MonitorConnectionState.Disconnected, runtime.state.connectionState)
        assertEquals("write", runtime.state.flashProgress?.phase)
        assertEquals(100, runtime.state.flashProgress?.percent)
        assertTrue(runtime.state.logs.any { it.contains("flash ok") })
        assertTrue(runtime.state.logs.any { it.contains("done") })
        assertEquals(listOf(ControlLineState(false, false)), connection.controlLineStates)
        assertEquals(listOf(device), openedDevices)
    }

    @Test
    fun `start flash with local assets bypasses firmware artifact source`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "BL616 Flash Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val artifactSource = FakeFirmwareArtifactSource()
        val programmer = FakeFlashProgrammer()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            firmwareArtifactSource = artifactSource,
            flashProgrammer = programmer,
            runtimeScope = this,
            reconnectDelayMs = 0
        )
        val localAssets = DownloadedFirmwareAssets(
            projectId = "local",
            chip = "bl616",
            segments = listOf(FirmwareSegmentAsset("Application", 0x010000, byteArrayOf(0x21, 0x22))),
            flashPara = byteArrayOf(0x55)
        )

        runtime.startFlash(
            device = device,
            assets = localAssets,
            eraseMode = "segment",
            baudRate = 115_200
        )
        advanceUntilIdle()

        assertEquals(0, artifactSource.downloadCalls)
        assertEquals(localAssets, programmer.lastAssets)
        assertTrue(runtime.state.logs.any { it.contains("flash ok") })
    }

    @Test
    fun `start flash routes execution through family-aware programmer factory`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "ESP Flash Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val bouffaloProgrammer = FakeFlashProgrammer()
        val espressifProgrammer = FakeFlashProgrammer()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            flashProgrammerFactory = MappingFlashProgrammerFactory(
                mapOf(
                    "bouffalo" to bouffaloProgrammer,
                    "espressif" to espressifProgrammer
                )
            ),
            runtimeScope = this,
            reconnectDelayMs = 0
        )
        val localAssets = DownloadedFirmwareAssets(
            projectId = "esp-demo",
            chip = "esp32",
            family = "espressif",
            segments = listOf(FirmwareSegmentAsset("Application", 0x10000, byteArrayOf(0x21, 0x22))),
            flashPara = null
        )

        runtime.startFlash(
            device = device,
            assets = localAssets,
            eraseMode = "segment",
            baudRate = 115_200
        )
        advanceUntilIdle()

        assertEquals(null, bouffaloProgrammer.lastAssets)
        assertEquals(localAssets, espressifProgrammer.lastAssets)
    }

    @Test
    fun `start flash blocks unsupported family before opening serial connection`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Future Flash Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val openedDevices = mutableListOf<UsbSerialDevice>()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(FakeSerialConnection()),
                openedDevices = openedDevices
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            flashProgrammerFactory = MappingFlashProgrammerFactory(emptyMap()),
            runtimeScope = this,
            reconnectDelayMs = 0
        )
        val localAssets = DownloadedFirmwareAssets(
            projectId = "future-demo",
            chip = "nrf52840",
            family = "nordic",
            segments = listOf(FirmwareSegmentAsset("Application", 0x10000, byteArrayOf(0x21, 0x22))),
            flashPara = null
        )

        runtime.startFlash(
            device = device,
            assets = localAssets,
            eraseMode = "segment",
            baudRate = 115_200
        )
        advanceUntilIdle()

        assertTrue(openedDevices.isEmpty())
        assertEquals(MonitorConnectionState.Error, runtime.state.connectionState)
        assertEquals("Unsupported flash target: family=nordic chip=nrf52840", runtime.state.errorMessage)
    }

    @Test
    fun `connectTunnel creates server session before opening websocket`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val mottyApi = RecordingMottyApi()
        val tunnelClient = FakeTunnelClient(tunnel)
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = tunnelClient,
            mottyApi = mottyApi,
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()

        assertEquals(1, mottyApi.createTunnelCalls.size)
        assertEquals("http://192.168.3.246:8765", mottyApi.createTunnelCalls.single())
        assertEquals("ws://192.168.3.246:8765/tunnel/fake-id-1", tunnelClient.connectCalls.single())
        assertEquals(MonitorConnectionState.Tunneling, runtime.state.connectionState)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `connectTunnel reconnect creates a new server tunnel session`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Reconnect Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val firstSerial = FakeSerialConnection()
        val secondSerial = FakeSerialConnection()
        val firstTunnel = FakeTunnelConnection()
        val secondTunnel = FakeTunnelConnection()
        val mottyApi = RecordingMottyApi()
        val tunnelClient = FakeTunnelClient(firstTunnel, secondTunnel)
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(firstSerial, secondSerial)
            ),
            tunnelClient = tunnelClient,
            mottyApi = mottyApi,
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        firstTunnel.emit(TunnelEvent.Closed(1006, "link lost"))
        advanceUntilIdle()

        assertEquals(2, mottyApi.createTunnelCalls.size)
        assertEquals(2, tunnelClient.connectCalls.size)
        assertEquals("ws://192.168.3.246:8765/tunnel/fake-id-2", tunnelClient.connectCalls[1])
        assertEquals(MonitorConnectionState.Tunneling, runtime.state.connectionState)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `disconnectAndAwait releases server tunnel session`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val mottyApi = RecordingMottyApi()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = mottyApi,
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        runtime.disconnectAndAwait()

        assertEquals(1, mottyApi.deleteTunnelCalls.size)
        assertEquals("http://192.168.3.246:8765", mottyApi.deleteTunnelCalls.single().first)
        assertEquals("fake-id-1", mottyApi.deleteTunnelCalls.single().second)
    }

    @Test
    fun `tunnel session is populated in state after connect`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val mottyApi = RecordingMottyApi()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = mottyApi,
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()

        assertNotNull(runtime.state.tunnelSession)
        assertEquals("fake-id-1", runtime.state.tunnelSession?.tunnelId)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `tunnel session is cleared in state after disconnect`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Tunnel Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(serial)
            ),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://192.168.3.246:8765", baudRate = 115200)
        advanceUntilIdle()
        assertNotNull(runtime.state.tunnelSession)

        runtime.disconnectAndAwait()
        assertNull(runtime.state.tunnelSession)
    }

    @Test
    fun `tunnel events record lifecycle transitions`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1", displayName = "Board", vendorId = 1, productId = 2, hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(listOf(device), permissionGranted = true, openedConnections = mutableListOf(serial)),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this, reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://host:8765", baudRate = 115200)
        advanceUntilIdle()

        val events = runtime.state.tunnelDiagnostics.events
        assertTrue(events.isNotEmpty())
        assertTrue(events.any { it.level == TunnelEventEntry.Level.INFO })

        runtime.disconnectAndAwait()
    }

    @Test
    fun `tunnel failure appends error event`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1", displayName = "Board", vendorId = 1, productId = 2, hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(listOf(device), permissionGranted = true, openedConnections = mutableListOf(serial)),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this, reconnectDelayMs = 60_000
        )

        runtime.connectTunnel(device, "http://host:8765", baudRate = 115200)
        advanceUntilIdle()
        tunnel.emit(TunnelEvent.Failure(IllegalStateException("ws dropped")))
        runCurrent()

        val last = runtime.state.tunnelDiagnostics.events.last()
        assertEquals(TunnelEventEntry.Level.ERROR, last.level)
        assertTrue(last.message.contains("ws dropped"))

        runtime.disconnectAndAwait()
    }

    @Test
    fun `events list drops oldest entry when capacity exceeds 200`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1", displayName = "Board", vendorId = 1, productId = 2, hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(listOf(device), permissionGranted = true, openedConnections = mutableListOf(serial)),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this, reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://host:8765", baudRate = 115200)
        advanceUntilIdle()

        // Emit 250 Failure events to push past capacity
        repeat(250) {
            tunnel.emit(TunnelEvent.Failure(IllegalStateException("err $it")))
            runCurrent()
        }

        assertTrue(runtime.state.tunnelDiagnostics.events.size <= 200)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `clearTunnelEvents empties the events list`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1", displayName = "Board", vendorId = 1, productId = 2, hasPermission = true
        )
        val serial = FakeSerialConnection()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(listOf(device), permissionGranted = true, openedConnections = mutableListOf(serial)),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this, reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://host:8765", baudRate = 115200)
        advanceUntilIdle()
        assertTrue(runtime.state.tunnelDiagnostics.events.isNotEmpty())

        runtime.clearTunnelEvents()
        assertTrue(runtime.state.tunnelDiagnostics.events.isEmpty())

        runtime.disconnectAndAwait()
    }

    @Test
    fun `signal frame from tunnel appends DTR RTS event to events list`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1", displayName = "Board", vendorId = 1, productId = 2, hasPermission = true
        )
        val serial = FakeSerialConnection()
        serial.enqueueTimeout()
        val tunnel = FakeTunnelConnection()
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(listOf(device), permissionGranted = true, openedConnections = mutableListOf(serial)),
            tunnelClient = FakeTunnelClient(tunnel),
            mottyApi = RecordingMottyApi(),
            runtimeScope = this, reconnectDelayMs = 0
        )

        runtime.connectTunnel(device, "http://host:8765", baudRate = 115200)
        advanceUntilIdle()

        tunnel.emit(TunnelEvent.SignalReceived(dataTerminalReady = false, requestToSend = true))
        advanceUntilIdle()

        val signalEvent = runtime.state.tunnelDiagnostics.events.last { it.level == TunnelEventEntry.Level.INFO && it.message.startsWith("DTR=") }
        assertEquals("DTR=0 RTS=1", signalEvent.message)

        runtime.disconnectAndAwait()
    }

    @Test
    fun `cancel flash aborts programmer and returns to disconnected`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "BL616 Flash Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val connection = FakeSerialConnection()
        val programmer = FakeFlashProgrammer(blockCompletion = true)
        val runtime = MonitorSessionRuntime(
            manager = FakeUsbSerialManager(
                devices = listOf(device),
                permissionGranted = true,
                openedConnections = mutableListOf(connection)
            ),
            tunnelClient = FakeTunnelClient(),
            mottyApi = RecordingMottyApi(),
            firmwareArtifactSource = FakeFirmwareArtifactSource(),
            flashProgrammer = programmer,
            runtimeScope = this,
            reconnectDelayMs = 0
        )

        runtime.startFlash(
            device = device,
            baseUrl = "http://192.168.3.246:8765",
            project = demoProject(),
            baudRate = 2_000_000
        )
        advanceUntilIdle()
        runtime.cancelFlash()
        advanceUntilIdle()

        assertTrue(programmer.aborted)
        assertTrue(connection.closed)
        assertEquals(SessionOwner.None, runtime.state.owner)
        assertEquals(MonitorConnectionState.Disconnected, runtime.state.connectionState)
    }
}

private class FakeUsbSerialManager(
    private val devices: List<UsbSerialDevice>,
    private val permissionGranted: Boolean,
    private val openedConnections: MutableList<FakeSerialConnection>,
    private val openedDevices: MutableList<UsbSerialDevice> = mutableListOf()
) : UsbSerialManager {
    override suspend fun discoverDevices(): List<UsbSerialDevice> = devices

    override suspend fun requestPermission(device: UsbSerialDevice): Boolean = permissionGranted

    override suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection {
        openedDevices += device
        return openedConnections.removeAt(0)
    }
}

private class FakeSerialConnection : SerialConnection {
    private val reads = Channel<SerialReadResult>(Channel.UNLIMITED)
    val writes = mutableListOf<ByteArray>()
    val controlLineStates = mutableListOf<ControlLineState>()
    var closed = false
        private set

    fun enqueueRead(bytes: ByteArray?) {
        reads.trySend(
            when (bytes) {
                null -> SerialReadResult.Closed
                else -> SerialReadResult.Data(bytes)
            }
        )
    }

    fun enqueueTimeout() {
        reads.trySend(SerialReadResult.Timeout)
    }

    override suspend fun read(): SerialReadResult {
        return reads.receiveCatching().getOrNull() ?: SerialReadResult.Closed
    }

    override suspend fun write(bytes: ByteArray) {
        writes += bytes
    }

    override suspend fun setParameters(baudRate: Int) = Unit

    override suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) {
        controlLineStates += ControlLineState(dataTerminalReady, requestToSend)
    }

    override fun close() {
        closed = true
        reads.close()
    }
}

private data class ControlLineState(
    val dataTerminalReady: Boolean,
    val requestToSend: Boolean
)

private class FakeTunnelClient(vararg connections: FakeTunnelConnection) : TunnelClient {
    private val queue = ArrayDeque(connections.toList())
    val connectCalls = mutableListOf<String>()

    override suspend fun connect(wsUrl: String): TunnelConnection {
        connectCalls += wsUrl
        return queue.removeFirstOrNull() ?: FakeTunnelConnection()
    }
}

private class RecordingMottyApi : MottyApi {
    val createTunnelCalls = mutableListOf<String>()
    val deleteTunnelCalls = mutableListOf<Pair<String, String>>()
    private var sessionCount = 0

    override suspend fun getProjects(baseUrl: String): List<ProjectDto> = emptyList()

    override suspend fun createTunnel(baseUrl: String): TunnelSessionDto {
        createTunnelCalls += baseUrl
        val id = "fake-id-${++sessionCount}"
        return TunnelSessionDto(tunnelId = id, wsUrl = "/tunnel/$id", state = "created", linkPath = "", slavePath = "", createdAt = 0.0)
    }

    override suspend fun deleteTunnel(baseUrl: String, tunnelId: String) {
        deleteTunnelCalls += baseUrl to tunnelId
    }
}

private class FakeTunnelConnection : TunnelConnection {
    private val mutableEvents = MutableSharedFlow<TunnelEvent>(replay = 1, extraBufferCapacity = 16)
    val sent = mutableListOf<ByteArray>()
    var closed = false
        private set

    override val events = mutableEvents.asSharedFlow()

    fun emit(event: TunnelEvent) {
        mutableEvents.tryEmit(event)
    }

    override suspend fun send(bytes: ByteArray): Boolean {
        sent += bytes
        return true
    }

    override fun close() {
        closed = true
    }
}

private class FakeFirmwareArtifactSource : FirmwareArtifactSource {
    var downloadCalls = 0
        private set

    override suspend fun download(baseUrl: String, project: ProjectSummary): DownloadedFirmwareAssets {
        downloadCalls += 1
        return DownloadedFirmwareAssets(
            projectId = project.id,
            chip = project.chip,
            segments = listOf(FirmwareSegmentAsset("Application", 0x010000, byteArrayOf(0x01, 0x02))),
            flashPara = byteArrayOf(0x55)
        )
    }
}

private class FakeFlashProgrammer(
    private val blockCompletion: Boolean = false
) : FlashProgrammer {
    var aborted = false
        private set
    var lastAssets: DownloadedFirmwareAssets? = null
        private set

    override suspend fun flash(
        connection: SerialConnection,
        assets: DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int,
        emit: (FlashEvent) -> Unit
    ): FlashResult {
        lastAssets = assets
        emit(FlashEvent.Log("flash ok"))
        emit(FlashEvent.Progress("write", 100))
        if (blockCompletion) {
            while (!aborted) {
                kotlinx.coroutines.yield()
            }
            throw FlashException(FlashErrorCode.Aborted, "aborted")
        }
        return FlashResult(chip = "bl616", flashId = "123456", sha256Match = null, elapsedMs = 1500)
    }

    override fun abort() {
        aborted = true
    }
}

private class MappingFlashProgrammerFactory(
    private val programmers: Map<String, FlashProgrammer>
) : FlashProgrammerFactory {
    override fun create(family: String?, chip: String): FlashProgrammer {
        return programmers[family]
            ?: error("Unsupported flash target: family=$family chip=$chip")
    }
}

private fun demoProject(): ProjectSummary {
    return ProjectSummary(
        id = "webesp",
        name = "WebESP",
        chip = "bl616",
        family = "bouffalo",
        erase = "segment",
        baudRate = 2_000_000,
        packageInfo = ProjectPackageSummary(
            available = true,
            filename = "webesp-firmware.zip",
            reason = ""
        ),
        isFlashReady = true,
        firmware = listOf(
            ProjectFirmwareSummary(
                name = "Application",
                file = "webesp_bl616.bin",
                addr = "0x010000"
            )
        ),
        firmwareCount = 1
    )
}

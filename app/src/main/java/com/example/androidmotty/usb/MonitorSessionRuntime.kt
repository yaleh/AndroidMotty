package com.example.androidmotty.usb

import com.example.androidmotty.data.api.MottyApi
import com.example.androidmotty.data.api.TunnelClient
import com.example.androidmotty.data.api.TunnelConnection
import com.example.androidmotty.data.api.TunnelEvent
import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.feature.projects.ProjectSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max

class MonitorSessionRuntime(
    private val manager: UsbSerialManager,
    private val tunnelClient: TunnelClient,
    private val mottyApi: MottyApi,
    private val firmwareArtifactSource: FirmwareArtifactSource = UnsupportedFirmwareArtifactSource,
    private val flashProgrammer: FlashProgrammer = UnsupportedFlashProgrammer,
    private val flashProgrammerFactory: FlashProgrammerFactory = FixedFlashProgrammerFactory(flashProgrammer),
    private val runtimeScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val reconnectDelayMs: Long = 1_500,
    private val idleReaderThrottleMs: Long = 20,
    private val elapsedRealtimeMs: () -> Long = { System.currentTimeMillis() }
) {
    private val mutableState = MutableStateFlow(MonitorSessionState())
    val stateFlow: StateFlow<MonitorSessionState> = mutableState.asStateFlow()

    var state: MonitorSessionState
        get() = mutableState.value
        private set(value) {
            mutableState.value = value
        }

    private val transitionMutex = Mutex()
    private var activeConnection: SerialConnection? = null
    private var activeTunnel: TunnelConnection? = null
    private var activeTunnelId: String? = null
    private var activeSession: ActiveSerialSession? = null
    private var activeFlashProgrammer: FlashProgrammer? = null
    private var sessionJob: Job? = null
    private var desiredOwner: SessionOwner = SessionOwner.None
    private var monitorPartialLine: String = ""
    private var hasProvisionalMonitorLine: Boolean = false
    private var nextSessionId: Long = 1
    private var lastReaderIdleLogAtMs: Long? = null

    suspend fun refreshDevices() {
        state = state.copy(
            availableDevices = manager.discoverDevices(),
            errorMessage = null,
            lastMonitorSendError = null
        )
    }

    suspend fun connect(device: UsbSerialDevice, baudRate: Int) {
        connectMonitor(device, baudRate)
    }

    suspend fun connectMonitor(device: UsbSerialDevice, baudRate: Int) {
        transitionMutex.withLock {
            if (reuseActiveMonitorSessionIfPossible(device, baudRate)) return
            desiredOwner = SessionOwner.Monitor
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Connecting,
                owner = SessionOwner.Monitor,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = TunnelDiagnostics()
            )

            val connection = openAuthorizedConnection(
                owner = SessionOwner.Monitor,
                device = device,
                baudRate = baudRate,
                trigger = "connect_monitor"
            ) ?: return
            activeConnection = connection
            state = state.copy(
                connectionState = MonitorConnectionState.Monitoring,
                owner = SessionOwner.Monitor,
                canSendMonitorInput = true,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null
            )
            sessionJob = runtimeScope.launch {
                runMonitorSession(connection)
            }
        }
    }

    suspend fun connectTunnel(device: UsbSerialDevice, baseUrl: String, baudRate: Int) {
        transitionMutex.withLock {
            if (reuseActiveTunnelSessionIfPossible(device, baseUrl, baudRate)) return
            desiredOwner = SessionOwner.Tunnel
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Connecting,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = TunnelDiagnostics()
            )
            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Opening tunnel session")
            val connection = openAuthorizedConnection(
                owner = SessionOwner.Tunnel,
                device = device,
                baudRate = baudRate,
                trigger = "connect_tunnel:$baseUrl"
            ) ?: return
            val (_, tunnel) = connectTunnelSocket(baseUrl) ?: return
            activeConnection = connection
            activeTunnel = tunnel
            state = state.copy(
                connectionState = MonitorConnectionState.Tunneling,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = state.tunnelDiagnostics
            )
            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Tunnel session created")
            sessionJob = runtimeScope.launch {
                runTunnelSession(device, baseUrl, baudRate, connection, tunnel)
            }
        }
    }

    suspend fun startFlash(
        device: UsbSerialDevice,
        baseUrl: String,
        project: ProjectSummary,
        baudRate: Int
    ) {
        val assets = runCatching { firmwareArtifactSource.download(baseUrl, project) }
            .onFailure { error ->
                desiredOwner = SessionOwner.None
                state = state.copy(
                    connectionState = MonitorConnectionState.Error,
                    owner = SessionOwner.None,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null,
                    errorMessage = error.message ?: "Artifact download failed"
                )
            }
            .getOrNull() ?: return
        startFlash(
            device = device,
            assets = assets,
            eraseMode = project.erase,
            baudRate = baudRate
        )
    }

    suspend fun startFlash(
        device: UsbSerialDevice,
        assets: DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int
    ) {
        val programmer = runCatching {
            flashProgrammerFactory.create(assets.family, assets.chip)
        }.onFailure { error ->
            desiredOwner = SessionOwner.None
            state = state.copy(
                connectionState = MonitorConnectionState.Error,
                owner = SessionOwner.None,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = error.message ?: "Unsupported flash target"
            )
        }.getOrNull() ?: return
        transitionMutex.withLock {
            desiredOwner = SessionOwner.Flash
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Connecting,
                owner = SessionOwner.Flash,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = FlashProgress("download", 0),
                errorMessage = null,
                tunnelDiagnostics = TunnelDiagnostics()
            )

            val connection = openAuthorizedConnection(
                owner = SessionOwner.Flash,
                device = device,
                baudRate = 115200,
                trigger = "start_flash"
            ) ?: return
            activeConnection = connection
            activeFlashProgrammer = programmer
            state = state.copy(
                connectionState = MonitorConnectionState.Flashing,
                owner = SessionOwner.Flash,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = FlashProgress("connect", 0),
                errorMessage = null
            )
            sessionJob = runtimeScope.launch {
                runFlashSession(programmer, connection, assets, eraseMode, baudRate)
            }
        }
    }

    fun cancelFlash() {
        activeFlashProgrammer?.abort() ?: flashProgrammer.abort()
        disconnect()
    }

    fun disconnect() {
        runtimeScope.launch {
            disconnectAndAwait()
        }
    }

    suspend fun disconnectAndAwait() {
        transitionMutex.withLock {
            desiredOwner = SessionOwner.None
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Disconnected,
                owner = SessionOwner.None,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = TunnelDiagnostics()
            )
        }
    }

    fun setMonitorLineEnding(lineEnding: MonitorLineEnding) {
        state = state.copy(monitorLineEnding = lineEnding)
    }

    fun clearMonitorHistory() {
        resetMonitorOutputBuffer()
        state = state.copy(
            logs = emptyList(),
            lastMonitorSendError = null
        )
    }

    suspend fun sendMonitorInput(text: String) {
        transitionMutex.withLock {
            val connection = activeConnection
            if (desiredOwner != SessionOwner.Monitor || state.owner != SessionOwner.Monitor || connection == null) {
                state = state.copy(
                    canSendMonitorInput = false,
                    lastMonitorSendError = "Monitor input is only available while monitor mode owns the session"
                )
                return
            }

            runCatching {
                val payload = buildMonitorInputPayload(text, state.monitorLineEnding)
                val sessionId = activeSession?.id ?: -1
                serialDebugLog(
                    "monitor_send sessionId=$sessionId lineEnding=${state.monitorLineEnding.name} textChars=${text.length} payloadBytes=${payload.size} hex=${payload.toHexString()}"
                )
                connection.write(payload)
                updateSerialDiagnostics {
                    it.copy(
                        lastEvent = "monitor_send",
                        lastWriteBytes = payload.size
                    )
                }
            }.onSuccess {
                state = state.copy(
                    canSendMonitorInput = true,
                    lastMonitorSendError = null
                )
            }.onFailure { error ->
                state = state.copy(
                    canSendMonitorInput = false,
                    lastMonitorSendError = error.message ?: "Failed to send monitor input"
                )
            }
        }
    }

    private fun reuseActiveMonitorSessionIfPossible(device: UsbSerialDevice, baudRate: Int): Boolean {
        val session = activeSession ?: return false
        if (
            desiredOwner == SessionOwner.Monitor &&
            state.owner == SessionOwner.Monitor &&
            state.connectionState == MonitorConnectionState.Monitoring &&
            session.matches(
                owner = SessionOwner.Monitor,
                device = device,
                baudRate = baudRate
            )
        ) {
            serialDebugLog("session_reuse sessionId=${session.id} owner=Monitor trigger=connect_monitor")
            updateSerialDiagnostics {
                it.copy(
                    sessionId = session.id,
                    owner = SessionOwner.Monitor,
                    deviceId = device.deviceId,
                    physicalDeviceId = device.physicalDeviceId,
                    portIndex = device.portIndex,
                    baudRate = baudRate,
                    lastTrigger = "connect_monitor",
                    lastEvent = "session_reused"
                )
            }
            return true
        }
        return false
    }

    private fun reuseActiveTunnelSessionIfPossible(
        device: UsbSerialDevice,
        baseUrl: String,
        baudRate: Int
    ): Boolean {
        val session = activeSession ?: return false
        if (
            desiredOwner == SessionOwner.Tunnel &&
            state.owner == SessionOwner.Tunnel &&
            (state.connectionState == MonitorConnectionState.Tunneling ||
                state.connectionState == MonitorConnectionState.ReconnectingTunnel) &&
            session.matches(
                owner = SessionOwner.Tunnel,
                device = device,
                baudRate = baudRate,
                tunnelBaseUrl = baseUrl
            )
        ) {
            serialDebugLog("session_reuse sessionId=${session.id} owner=Tunnel trigger=connect_tunnel:$baseUrl")
            updateSerialDiagnostics {
                it.copy(
                    sessionId = session.id,
                    owner = SessionOwner.Tunnel,
                    deviceId = device.deviceId,
                    physicalDeviceId = device.physicalDeviceId,
                    portIndex = device.portIndex,
                    baudRate = baudRate,
                    lastTrigger = "connect_tunnel:$baseUrl",
                    lastEvent = "session_reused"
                )
            }
            return true
        }
        return false
    }

    private suspend fun openAuthorizedConnection(
        owner: SessionOwner,
        device: UsbSerialDevice,
        baudRate: Int,
        trigger: String
    ): SerialConnection? {
        serialDebugLog(
            "open_authorized start owner=$owner trigger=$trigger device=${device.deviceId} physical=${device.physicalDeviceId} portIndex=${device.portIndex} hasPermission=${device.hasPermission} baudRate=$baudRate"
        )
        updateSerialDiagnostics {
            it.copy(
                owner = owner,
                deviceId = device.deviceId,
                physicalDeviceId = device.physicalDeviceId,
                portIndex = device.portIndex,
                baudRate = baudRate,
                lastTrigger = trigger,
                lastEvent = "open_authorized_start",
                readerActive = false
            )
        }
        val granted = device.hasPermission || manager.requestPermission(device)
        serialDebugLog("open_authorized permissionResult=$granted device=${device.deviceId}")
        if (!granted) {
            state = state.copy(
                connectionState = MonitorConnectionState.Error,
                owner = SessionOwner.None,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = "USB permission denied"
            )
            desiredOwner = SessionOwner.None
            return null
        }

        return runCatching {
            serialDebugLog("open_authorized opening device=${device.deviceId}")
            manager.open(device, baudRate).also { connection ->
                val session = ActiveSerialSession(
                    id = nextSessionId++,
                    owner = owner,
                    device = device,
                    baudRate = baudRate,
                    tunnelBaseUrl = trigger.substringAfter(':', "").takeIf {
                        owner == SessionOwner.Tunnel && it.isNotBlank()
                    }
                )
                activeSession = session
                serialDebugLog("open_authorized opened sessionId=${session.id} device=${device.deviceId}")
                updateSerialDiagnostics {
                    it.copy(
                        sessionId = session.id,
                        owner = owner,
                        deviceId = device.deviceId,
                        physicalDeviceId = device.physicalDeviceId,
                        portIndex = device.portIndex,
                        baudRate = baudRate,
                        lastTrigger = trigger,
                        lastEvent = "session_opened",
                        lastReadBytes = null,
                        lastWriteBytes = null,
                        readerActive = false
                    )
                }
                if (owner == SessionOwner.Flash) {
                    serialDebugLog("open_authorized flash baseline controlLines=dtr=false rts=false")
                    connection.setControlLines(dataTerminalReady = false, requestToSend = false)
                } else {
                    connection.setControlLines(dataTerminalReady = true, requestToSend = true)
                }
            }
        }
            .onFailure { error ->
                state = state.copy(
                    connectionState = MonitorConnectionState.Error,
                    owner = SessionOwner.None,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null,
                    errorMessage = error.message ?: "USB session failed"
                )
                desiredOwner = SessionOwner.None
            }
            .getOrNull()
    }

    private suspend fun runMonitorSession(connection: SerialConnection) {
        val sessionId = activeSession?.id
        recordReaderEvent(sessionId, "monitor_reader_started", isActive = true)
        try {
            while (desiredOwner == SessionOwner.Monitor) {
                when (val result = connection.read()) {
                    SerialReadResult.Closed -> {
                        recordReaderEvent(sessionId, "monitor_reader_eof", isActive = false)
                        break
                    }
                    SerialReadResult.Timeout -> {
                        recordIdleReaderEvent(sessionId, "monitor_reader_idle")
                    }
                    is SerialReadResult.Data -> {
                        val payload = result.bytes
                        recordReaderEvent(sessionId, "monitor_reader_read", payload = payload, isActive = true)
                        appendMonitorOutput(payload.decodeToString())
                    }
                }
            }
            if (desiredOwner == SessionOwner.Monitor) {
                desiredOwner = SessionOwner.None
                state = state.copy(
                    connectionState = MonitorConnectionState.Disconnected,
                    owner = SessionOwner.None,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null
                )
            }
        } catch (error: Throwable) {
            recordReaderEvent(sessionId, "monitor_reader_error", isActive = false)
            if (desiredOwner == SessionOwner.Monitor) {
                desiredOwner = SessionOwner.None
                state = state.copy(
                    connectionState = MonitorConnectionState.Error,
                    owner = SessionOwner.None,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null,
                    errorMessage = error.message ?: "USB monitor failed"
                )
            }
        } finally {
            resetMonitorOutputBuffer()
            releaseSessionResources(sessionId, "monitor_reader_stopped")
            connection.close()
        }
    }

    private suspend fun runTunnelSession(
        device: UsbSerialDevice,
        baseUrl: String,
        baudRate: Int,
        initialConnection: SerialConnection,
        initialTunnel: TunnelConnection
    ) {
        var connection = initialConnection
        var tunnel = initialTunnel

        while (desiredOwner == SessionOwner.Tunnel) {
            val shouldReconnect = runCatching {
                bridgeTunnel(connection, tunnel)
            }.getOrElse { error ->
                state = state.copy(
                    connectionState = MonitorConnectionState.ReconnectingTunnel,
                    owner = SessionOwner.Tunnel,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    errorMessage = error.message ?: "Tunnel bridge failed",
                )
                appendTunnelEvent(TunnelEventEntry.Level.WARN, "Reconnecting tunnel...")
                true
            }

            activeTunnel = null
            activeConnection = null
            tunnel.close()
            connection.close()

            if (!shouldReconnect || desiredOwner != SessionOwner.Tunnel) {
                if (desiredOwner != SessionOwner.Tunnel) {
                    state = state.copy(
                        connectionState = MonitorConnectionState.Disconnected,
                        owner = SessionOwner.None,
                        canSendMonitorInput = false,
                        lastMonitorSendError = null,
                        flashProgress = null,
                        errorMessage = null,
                        tunnelSession = null,
                        tunnelDiagnostics = TunnelDiagnostics()
                    )
                }
                return
            }

            state = state.copy(
                connectionState = MonitorConnectionState.ReconnectingTunnel,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = state.errorMessage ?: "Tunnel disconnected, reconnecting",
            )
            delay(reconnectDelayMs)

            val nextConnection = openAuthorizedConnection(
                owner = SessionOwner.Tunnel,
                device = device,
                baudRate = baudRate,
                trigger = "reconnect_tunnel:$baseUrl"
            ) ?: return
            val (_, nextTunnel) = connectTunnelSocket(baseUrl) ?: return
            activeConnection = nextConnection
            activeTunnel = nextTunnel
            state = state.copy(
                connectionState = MonitorConnectionState.Tunneling,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
            )
            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Tunnel reconnected")
            connection = nextConnection
            tunnel = nextTunnel
        }
    }

    private suspend fun connectTunnelSocket(baseUrl: String): Pair<com.example.androidmotty.data.api.TunnelSessionDto, TunnelConnection>? {
        return runCatching {
            val session = mottyApi.createTunnel(baseUrl)
            activeTunnelId = session.tunnelId
            state = state.copy(tunnelSession = session)
            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Session created: ${session.tunnelId}")
            val connection = tunnelClient.connect(buildTunnelWsUrl(baseUrl, session.wsUrl))
            session to connection
        }.onFailure { error ->
            val staleId = activeTunnelId
            if (staleId != null) {
                runCatching { mottyApi.deleteTunnel(baseUrl, staleId) }
                activeTunnelId = null
            }
            state = state.copy(tunnelSession = null)
            if (desiredOwner == SessionOwner.Tunnel) {
                state = state.copy(
                    connectionState = MonitorConnectionState.ReconnectingTunnel,
                    owner = SessionOwner.Tunnel,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null,
                    errorMessage = error.message ?: "Tunnel connect failed",
                )
            }
            appendTunnelEvent(TunnelEventEntry.Level.ERROR, "Tunnel connect failed: ${error.message}")
        }.getOrNull()
    }

    private suspend fun bridgeTunnel(
        connection: SerialConnection,
        tunnel: TunnelConnection
    ): Boolean = coroutineScope {
        val sessionId = activeSession?.id
        state = state.copy(
            connectionState = MonitorConnectionState.Tunneling,
            owner = SessionOwner.Tunnel,
            canSendMonitorInput = false,
            lastMonitorSendError = null,
            flashProgress = null,
            errorMessage = null,
        )
        appendTunnelEvent(TunnelEventEntry.Level.INFO, "Tunnel bridge active")
        val terminal = CompletableDeferred<Boolean>()
        val serialJob = launch {
            recordReaderEvent(sessionId, "tunnel_reader_started", isActive = true)
            try {
                while (desiredOwner == SessionOwner.Tunnel) {
                    when (val result = connection.read()) {
                        SerialReadResult.Closed -> {
                            recordReaderEvent(sessionId, "tunnel_reader_eof", isActive = false)
                            break
                        }
                        SerialReadResult.Timeout -> {
                            recordIdleReaderEvent(sessionId, "tunnel_reader_idle")
                            continue
                        }
                        is SerialReadResult.Data -> {
                            val payload = result.bytes
                            recordReaderEvent(sessionId, "tunnel_reader_read", payload = payload, isActive = true)
                            val accepted = tunnel.send(payload)
                            if (accepted) {
                                recordTunnelOutbound(payload.size, "Serial -> tunnel ${payload.size} B")
                            } else {
                                recordTunnelError("Tunnel send rejected ${payload.size} B")
                            }
                        }
                    }
                }
                if (!terminal.isCompleted) {
                    terminal.complete(desiredOwner == SessionOwner.Tunnel)
                }
            } catch (error: Throwable) {
                recordReaderEvent(sessionId, "tunnel_reader_error", isActive = false)
                if (!terminal.isCompleted) {
                    appendTunnelEvent(TunnelEventEntry.Level.ERROR, "Serial bridge failed: ${error.message}")
                    state = state.copy(
                        connectionState = MonitorConnectionState.ReconnectingTunnel,
                        owner = SessionOwner.Tunnel,
                        canSendMonitorInput = false,
                        lastMonitorSendError = null,
                        errorMessage = error.message ?: "Tunnel bridge failed",
                        )
                    terminal.complete(desiredOwner == SessionOwner.Tunnel)
                }
            }
        }
        val eventsJob = launch {
            tunnel.events.collect { event ->
                when (event) {
                    TunnelEvent.Opened -> {
                        state = state.copy(
                            connectionState = MonitorConnectionState.Tunneling,
                            owner = SessionOwner.Tunnel,
                            canSendMonitorInput = false,
                            lastMonitorSendError = null,
                            flashProgress = null,
                            errorMessage = null,
                        )
                        appendTunnelEvent(TunnelEventEntry.Level.INFO, "Tunnel connected")
                    }

                    is TunnelEvent.BytesReceived -> {
                        connection.write(event.bytes)
                        recordTunnelInbound(event.bytes.size, "Tunnel -> serial ${event.bytes.size} B")
                    }

                    is TunnelEvent.SignalReceived -> {
                        connection.setControlLines(
                            dataTerminalReady = event.dataTerminalReady,
                            requestToSend = event.requestToSend
                        )
                        appendTunnelEvent(
                            TunnelEventEntry.Level.INFO,
                            "DTR=${if (event.dataTerminalReady) 1 else 0} RTS=${if (event.requestToSend) 1 else 0}"
                        )
                    }

                    is TunnelEvent.Closed -> {
                        if (!terminal.isCompleted) {
                            val inbound = state.tunnelDiagnostics.inboundBytes
                            val outbound = state.tunnelDiagnostics.outboundBytes
                            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Tunnel closed (↓${inbound}B ↑${outbound}B)")
                            terminal.complete(desiredOwner == SessionOwner.Tunnel)
                        }
                    }

                    is TunnelEvent.Failure -> {
                        state = state.copy(
                            connectionState = MonitorConnectionState.ReconnectingTunnel,
                            owner = SessionOwner.Tunnel,
                            canSendMonitorInput = false,
                            lastMonitorSendError = null,
                            flashProgress = null,
                            errorMessage = event.throwable.message ?: "Tunnel failed",
                        )
                        appendTunnelEvent(TunnelEventEntry.Level.ERROR, "Tunnel error: ${event.throwable.message}")
                        if (!terminal.isCompleted) {
                            terminal.complete(desiredOwner == SessionOwner.Tunnel)
                        }
                    }
                }
            }
        }
        try {
            return@coroutineScope terminal.await()
        } finally {
            serialJob.cancelAndJoin()
            eventsJob.cancelAndJoin()
        }
    }

    private suspend fun stopSession() {
        activeFlashProgrammer?.abort() ?: flashProgrammer.abort()
        sessionJob?.cancelAndJoin()
        sessionJob = null
        resetMonitorOutputBuffer()
        activeTunnel?.close()
        activeTunnel = null
        val tunnelId = activeTunnelId
        val baseUrl = activeSession?.tunnelBaseUrl
        if (tunnelId != null && baseUrl != null) {
            appendTunnelEvent(TunnelEventEntry.Level.INFO, "Session released")
            runCatching { mottyApi.deleteTunnel(baseUrl, tunnelId) }
            activeTunnelId = null
        }
        state = state.copy(tunnelSession = null)
        activeConnection?.close()
        activeConnection = null
        activeFlashProgrammer = null
        releaseSessionResources(activeSession?.id, "session_stopped")
    }

    private fun releaseSessionResources(sessionId: Long?, event: String) {
        if (sessionId == null || activeSession?.id == sessionId) {
            activeConnection = null
            activeSession = null
        }
        lastReaderIdleLogAtMs = null
        updateSerialDiagnostics {
            it.copy(
                readerActive = false,
                lastEvent = if (it.sessionId == null) it.lastEvent else event
            )
        }
    }

    private fun updateSerialDiagnostics(
        transform: (SerialDiagnostics) -> SerialDiagnostics
    ) {
        state = state.copy(serialDiagnostics = transform(state.serialDiagnostics))
    }

    private fun appendTunnelEvent(level: TunnelEventEntry.Level, message: String) {
        val entry = TunnelEventEntry(tsMs = System.currentTimeMillis(), level = level, message = message)
        val current = state.tunnelDiagnostics.events
        val updated = if (current.size >= 200) current.drop(1) + entry else current + entry
        state = state.copy(tunnelDiagnostics = state.tunnelDiagnostics.copy(events = updated))
    }

    fun clearTunnelEvents() {
        state = state.copy(tunnelDiagnostics = state.tunnelDiagnostics.copy(events = emptyList()))
    }

    private fun recordReaderEvent(
        sessionId: Long?,
        event: String,
        payload: ByteArray? = null,
        isActive: Boolean
    ) {
        val bytes = payload?.size
        val hex = payload?.toHexString()
        serialDebugLog(
            buildString {
                append("reader_event sessionId=")
                append(sessionId ?: -1)
                append(" event=")
                append(event)
                if (bytes != null) {
                    append(" bytes=")
                    append(bytes)
                }
                if (hex != null) {
                    append(" hex=")
                    append(hex)
                }
            }
        )
        updateSerialDiagnostics {
            it.copy(
                sessionId = sessionId ?: it.sessionId,
                lastEvent = event,
                lastReadBytes = bytes ?: it.lastReadBytes,
                lastReadHex = hex ?: it.lastReadHex,
                readerActive = isActive
            )
        }
    }

    private fun recordIdleReaderEvent(
        sessionId: Long?,
        event: String
    ) {
        val nowMs = elapsedRealtimeMs()
        if (!shouldRecordReaderIdleEvent(lastReaderIdleLogAtMs, nowMs, idleReaderThrottleMs)) {
            updateSerialDiagnostics {
                it.copy(
                    sessionId = sessionId ?: it.sessionId,
                    readerActive = true
                )
            }
            return
        }
        lastReaderIdleLogAtMs = nowMs
        recordReaderEvent(sessionId, event, isActive = true)
    }

    private fun appendMonitorOutput(rawChunk: String) {
        val cleanedChunk = stripAnsiControlSequences(rawChunk)
        if (cleanedChunk.isEmpty()) return

        val updatedLogs = state.logs.toMutableList()
        if (hasProvisionalMonitorLine && updatedLogs.isNotEmpty()) {
            updatedLogs.removeAt(updatedLogs.lastIndex)
            hasProvisionalMonitorLine = false
        }

        val normalizedChunk = cleanedChunk
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val mergedChunk = monitorPartialLine + normalizedChunk
        val segments = mergedChunk.split('\n')
        val endsWithNewline = mergedChunk.endsWith('\n')
        val completedCount = if (endsWithNewline) segments.size else segments.size - 1

        for (index in 0 until completedCount.coerceAtLeast(0)) {
            updatedLogs += segments[index]
        }

        monitorPartialLine = if (endsWithNewline) "" else segments.lastOrNull().orEmpty()
        if (monitorPartialLine.isNotEmpty()) {
            updatedLogs += monitorPartialLine
            hasProvisionalMonitorLine = true
        }

        state = state.copy(logs = updatedLogs)
    }

    private fun resetMonitorOutputBuffer() {
        monitorPartialLine = ""
        hasProvisionalMonitorLine = false
    }

    private fun recordTunnelOutbound(size: Int, event: String) {
        val diagnostics = state.tunnelDiagnostics
        state = state.copy(
            tunnelDiagnostics = diagnostics.copy(
                outboundFrames = diagnostics.outboundFrames + 1,
                outboundBytes = diagnostics.outboundBytes + max(0, size)
            )
        )
    }

    private fun recordTunnelInbound(size: Int, event: String) {
        val diagnostics = state.tunnelDiagnostics
        state = state.copy(
            tunnelDiagnostics = diagnostics.copy(
                inboundFrames = diagnostics.inboundFrames + 1,
                inboundBytes = diagnostics.inboundBytes + max(0, size)
            )
        )
    }

    private fun recordTunnelError(message: String) {
        state = state.copy(
            connectionState = MonitorConnectionState.ReconnectingTunnel,
            owner = SessionOwner.Tunnel,
            canSendMonitorInput = false,
            lastMonitorSendError = null,
            errorMessage = message
        )
        appendTunnelEvent(TunnelEventEntry.Level.ERROR, message)
    }

    private suspend fun runFlashSession(
        programmer: FlashProgrammer,
        connection: SerialConnection,
        assets: com.example.androidmotty.data.api.DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int
    ) {
        try {
            val result = programmer.flash(connection, assets, eraseMode, baudRate) { event ->
                when (event) {
                    is FlashEvent.Log -> state = state.copy(logs = state.logs + event.line)
                    is FlashEvent.Progress -> state = state.copy(
                        connectionState = MonitorConnectionState.Flashing,
                        owner = SessionOwner.Flash,
                        canSendMonitorInput = false,
                        lastMonitorSendError = null,
                        flashProgress = FlashProgress(event.phase, event.percent, event.detail),
                        errorMessage = null
                    )
                }
            }
            if (desiredOwner == SessionOwner.Flash) {
                state = state.copy(logs = state.logs + "Flash done: ${result.chip}")
            }
        } catch (error: Throwable) {
            if (desiredOwner == SessionOwner.Flash) {
                val message = if (error is FlashException && error.code == FlashErrorCode.Aborted) {
                    null
                } else {
                    error.message ?: "Flash failed"
                }
                state = state.copy(
                    connectionState = if (message == null) MonitorConnectionState.Disconnected else MonitorConnectionState.Error,
                    owner = SessionOwner.None,
                    canSendMonitorInput = false,
                    lastMonitorSendError = null,
                    flashProgress = null,
                    errorMessage = message
                )
                desiredOwner = SessionOwner.None
            }
            return
        } finally {
            activeFlashProgrammer = null
            activeConnection = null
            connection.close()
        }
        if (desiredOwner == SessionOwner.Flash) {
            desiredOwner = SessionOwner.None
            state = state.copy(
                connectionState = MonitorConnectionState.Disconnected,
                owner = SessionOwner.None,
                canSendMonitorInput = false,
                lastMonitorSendError = null
            )
        }
    }
}

private data class ActiveSerialSession(
    val id: Long,
    val owner: SessionOwner,
    val device: UsbSerialDevice,
    val baudRate: Int,
    val tunnelBaseUrl: String? = null
) {
    fun matches(
        owner: SessionOwner,
        device: UsbSerialDevice,
        baudRate: Int,
        tunnelBaseUrl: String? = null
    ): Boolean {
        return this.owner == owner &&
            this.device.physicalDeviceId == device.physicalDeviceId &&
            this.device.portIndex == device.portIndex &&
            this.baudRate == baudRate &&
            this.tunnelBaseUrl == tunnelBaseUrl
    }
}

internal fun shouldRecordReaderIdleEvent(
    lastRecordedAtMs: Long?,
    nowMs: Long,
    throttleMs: Long
): Boolean {
    if (lastRecordedAtMs == null) return true
    return nowMs - lastRecordedAtMs >= throttleMs
}

private fun buildMonitorInputPayload(text: String, lineEnding: MonitorLineEnding): ByteArray {
    return (text + lineEnding.suffix).encodeToByteArray()
}

private fun stripAnsiControlSequences(text: String): String {
    return AnsiControlSequenceRegex.replace(text, "")
}

private val AnsiControlSequenceRegex = Regex("\\u001B\\[[0-9;?]*[ -/]*[@-~]")

internal fun buildTunnelWsUrl(baseUrl: String, wsPath: String): String {
    val base = baseUrl.trimEnd('/')
    return when {
        base.startsWith("https://") -> "wss://${base.removePrefix("https://")}$wsPath"
        base.startsWith("http://") -> "ws://${base.removePrefix("http://")}$wsPath"
        else -> "ws://$base$wsPath"
    }
}

private object UnsupportedFirmwareArtifactSource : FirmwareArtifactSource {
    override suspend fun download(baseUrl: String, project: ProjectSummary): com.example.androidmotty.data.api.DownloadedFirmwareAssets {
        error("Firmware artifact source is not configured")
    }
}

private object UnsupportedFlashProgrammer : FlashProgrammer {
    override suspend fun flash(
        connection: SerialConnection,
        assets: com.example.androidmotty.data.api.DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int,
        emit: (FlashEvent) -> Unit
    ): FlashResult {
        error("Flash programmer is not configured")
    }

    override fun abort() = Unit
}

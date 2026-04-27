package com.example.androidmotty.usb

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
    private val firmwareArtifactSource: FirmwareArtifactSource = UnsupportedFirmwareArtifactSource,
    private val flashProgrammer: FlashProgrammer = UnsupportedFlashProgrammer,
    private val runtimeScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val reconnectDelayMs: Long = 1_500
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
    private var sessionJob: Job? = null
    private var desiredOwner: SessionOwner = SessionOwner.None
    private var monitorPartialLine: String = ""
    private var hasProvisionalMonitorLine: Boolean = false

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

            val connection = openAuthorizedConnection(device, baudRate) ?: return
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
            desiredOwner = SessionOwner.Tunnel
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Connecting,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = TunnelDiagnostics(lastEvent = "Opening tunnel session")
            )
            val connection = openAuthorizedConnection(device, baudRate) ?: return
            val tunnel = connectTunnelSocket(baseUrl) ?: return
            activeConnection = connection
            activeTunnel = tunnel
            state = state.copy(
                connectionState = MonitorConnectionState.Tunneling,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = state.tunnelDiagnostics.copy(lastEvent = "Tunnel session created")
            )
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

            val connection = openAuthorizedConnection(device, 115200) ?: return
            activeConnection = connection
            state = state.copy(
                connectionState = MonitorConnectionState.Flashing,
                owner = SessionOwner.Flash,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = FlashProgress("connect", 0),
                errorMessage = null
            )
            sessionJob = runtimeScope.launch {
                runFlashSession(connection, assets, eraseMode, baudRate)
            }
        }
    }

    fun cancelFlash() {
        flashProgrammer.abort()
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
                serialDebugLog(
                    "monitor_send lineEnding=${state.monitorLineEnding.name} textChars=${text.length} payloadBytes=${payload.size} hex=${payload.toHexString()}"
                )
                connection.write(payload)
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

    private suspend fun openAuthorizedConnection(device: UsbSerialDevice, baudRate: Int): SerialConnection? {
        serialDebugLog(
            "open_authorized start device=${device.deviceId} physical=${device.physicalDeviceId} portIndex=${device.portIndex} hasPermission=${device.hasPermission} baudRate=$baudRate"
        )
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
                serialDebugLog("open_authorized opened device=${device.deviceId}")
                connection.setControlLines(dataTerminalReady = true, requestToSend = true)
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
        try {
                while (desiredOwner == SessionOwner.Monitor) {
                    val payload = connection.read() ?: break
                    if (payload.isEmpty()) continue
                    appendMonitorOutput(payload.decodeToString())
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
            activeConnection = null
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
                    tunnelDiagnostics = state.tunnelDiagnostics.copy(
                        lastEvent = "Tunnel bridge failed",
                        lastError = error.message ?: "Tunnel bridge failed"
                    )
                )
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
                errorMessage = state.tunnelDiagnostics.lastError ?: "Tunnel disconnected, reconnecting",
                tunnelDiagnostics = state.tunnelDiagnostics.copy(
                    lastEvent = state.tunnelDiagnostics.lastEvent ?: "Tunnel disconnected, reconnecting",
                    lastError = state.tunnelDiagnostics.lastError ?: "Tunnel disconnected, reconnecting"
                )
            )
            delay(reconnectDelayMs)

            val nextConnection = openAuthorizedConnection(device, baudRate) ?: return
            val nextTunnel = connectTunnelSocket(baseUrl) ?: return
            activeConnection = nextConnection
            activeTunnel = nextTunnel
            state = state.copy(
                connectionState = MonitorConnectionState.Tunneling,
                owner = SessionOwner.Tunnel,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = null,
                errorMessage = null,
                tunnelDiagnostics = state.tunnelDiagnostics.copy(lastEvent = "Tunnel reconnected", lastError = null)
            )
            connection = nextConnection
            tunnel = nextTunnel
        }
    }

    private suspend fun connectTunnelSocket(baseUrl: String): TunnelConnection? {
        return runCatching { tunnelClient.connect(baseUrl) }
            .onFailure { error ->
                if (desiredOwner == SessionOwner.Tunnel) {
                    state = state.copy(
                        connectionState = MonitorConnectionState.ReconnectingTunnel,
                        owner = SessionOwner.Tunnel,
                        canSendMonitorInput = false,
                        lastMonitorSendError = null,
                        flashProgress = null,
                        errorMessage = error.message ?: "Tunnel connect failed",
                        tunnelDiagnostics = state.tunnelDiagnostics.copy(
                            lastEvent = "Tunnel connect failed",
                            lastError = error.message ?: "Tunnel connect failed"
                        )
                    )
                }
            }
            .getOrNull()
    }

    private suspend fun bridgeTunnel(
        connection: SerialConnection,
        tunnel: TunnelConnection
    ): Boolean = coroutineScope {
        state = state.copy(
            connectionState = MonitorConnectionState.Tunneling,
            owner = SessionOwner.Tunnel,
            canSendMonitorInput = false,
            lastMonitorSendError = null,
            flashProgress = null,
            errorMessage = null,
            tunnelDiagnostics = state.tunnelDiagnostics.copy(lastEvent = "Tunnel bridge active", lastError = null)
        )
        val terminal = CompletableDeferred<Boolean>()
        val serialJob = launch {
            try {
                while (desiredOwner == SessionOwner.Tunnel) {
                    val payload = connection.read() ?: break
                    if (payload.isEmpty()) continue
                    val accepted = tunnel.send(payload)
                    if (accepted) {
                        recordTunnelOutbound(payload.size, "Serial -> tunnel ${payload.size} B")
                    } else {
                        recordTunnelError("Tunnel send rejected ${payload.size} B")
                    }
                }
                if (!terminal.isCompleted) {
                    terminal.complete(desiredOwner == SessionOwner.Tunnel)
                }
            } catch (error: Throwable) {
                if (!terminal.isCompleted) {
                    state = state.copy(
                        connectionState = MonitorConnectionState.ReconnectingTunnel,
                        owner = SessionOwner.Tunnel,
                        canSendMonitorInput = false,
                        lastMonitorSendError = null,
                        errorMessage = error.message ?: "Tunnel bridge failed",
                        tunnelDiagnostics = state.tunnelDiagnostics.copy(
                            lastEvent = "Serial bridge failed",
                            lastError = error.message ?: "Tunnel bridge failed"
                        )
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
                            tunnelDiagnostics = state.tunnelDiagnostics.copy(
                                lastEvent = "WebSocket opened",
                                lastError = null
                            )
                        )
                    }

                    is TunnelEvent.BytesReceived -> {
                        connection.write(event.bytes)
                        recordTunnelInbound(event.bytes.size, "Tunnel -> serial ${event.bytes.size} B")
                    }

                    is TunnelEvent.Closed -> {
                        state = state.copy(
                            tunnelDiagnostics = state.tunnelDiagnostics.copy(
                                lastEvent = "WebSocket closed (${event.code})",
                                lastError = event.reason
                            )
                        )
                        if (!terminal.isCompleted) {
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
                            tunnelDiagnostics = state.tunnelDiagnostics.copy(
                                lastEvent = "WebSocket failure",
                                lastError = event.throwable.message ?: "Tunnel failed"
                            )
                        )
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
        flashProgrammer.abort()
        sessionJob?.cancelAndJoin()
        sessionJob = null
        resetMonitorOutputBuffer()
        activeTunnel?.close()
        activeTunnel = null
        activeConnection?.close()
        activeConnection = null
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
                outboundBytes = diagnostics.outboundBytes + max(0, size),
                lastEvent = event,
                lastError = null
            )
        )
    }

    private fun recordTunnelInbound(size: Int, event: String) {
        val diagnostics = state.tunnelDiagnostics
        state = state.copy(
            tunnelDiagnostics = diagnostics.copy(
                inboundFrames = diagnostics.inboundFrames + 1,
                inboundBytes = diagnostics.inboundBytes + max(0, size),
                lastEvent = event,
                lastError = null
            )
        )
    }

    private fun recordTunnelError(message: String) {
        val diagnostics = state.tunnelDiagnostics
        state = state.copy(
            connectionState = MonitorConnectionState.ReconnectingTunnel,
            owner = SessionOwner.Tunnel,
            canSendMonitorInput = false,
            lastMonitorSendError = null,
            tunnelDiagnostics = diagnostics.copy(
                lastEvent = "Tunnel send rejected",
                lastError = message
            ),
            errorMessage = message
        )
    }

    private suspend fun runFlashSession(
        connection: SerialConnection,
        assets: com.example.androidmotty.data.api.DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int
    ) {
        try {
            val result = flashProgrammer.flash(connection, assets, eraseMode, baudRate) { event ->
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

private fun buildMonitorInputPayload(text: String, lineEnding: MonitorLineEnding): ByteArray {
    return (text + lineEnding.suffix).encodeToByteArray()
}

private fun stripAnsiControlSequences(text: String): String {
    return AnsiControlSequenceRegex.replace(text, "")
}

private val AnsiControlSequenceRegex = Regex("\\u001B\\[[0-9;?]*[ -/]*[@-~]")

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

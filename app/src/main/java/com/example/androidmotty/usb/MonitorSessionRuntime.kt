package com.example.androidmotty.usb

import com.example.androidmotty.data.api.TunnelClient
import com.example.androidmotty.data.api.TunnelConnection
import com.example.androidmotty.data.api.TunnelEvent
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
                errorMessage = null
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
                errorMessage = null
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
                errorMessage = null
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
        transitionMutex.withLock {
            desiredOwner = SessionOwner.Flash
            stopSession()
            state = state.copy(
                connectionState = MonitorConnectionState.Connecting,
                owner = SessionOwner.Flash,
                canSendMonitorInput = false,
                lastMonitorSendError = null,
                flashProgress = FlashProgress("download", 0),
                errorMessage = null
            )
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
                runFlashSession(connection, assets, project.erase, baudRate)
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
                errorMessage = null
            )
        }
    }

    fun setMonitorLineEnding(lineEnding: MonitorLineEnding) {
        state = state.copy(monitorLineEnding = lineEnding)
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
        val granted = device.hasPermission || manager.requestPermission(device)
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

        return runCatching { manager.open(device, baudRate) }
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
                state = state.copy(logs = state.logs + payload.decodeToString())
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
                    errorMessage = error.message ?: "Tunnel bridge failed"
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
                    errorMessage = null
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
                errorMessage = "Tunnel disconnected, reconnecting"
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
                errorMessage = null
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
                        errorMessage = error.message ?: "Tunnel connect failed"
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
            errorMessage = null
        )
        val terminal = CompletableDeferred<Boolean>()
        val serialJob = launch {
            try {
                while (desiredOwner == SessionOwner.Tunnel) {
                    val payload = connection.read() ?: break
                    if (payload.isEmpty()) continue
                    tunnel.send(payload)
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
                        errorMessage = error.message ?: "Tunnel bridge failed"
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
                            errorMessage = null
                        )
                    }

                    is TunnelEvent.BytesReceived -> connection.write(event.bytes)

                    is TunnelEvent.Closed -> {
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
                            errorMessage = event.throwable.message ?: "Tunnel failed"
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
        activeTunnel?.close()
        activeTunnel = null
        activeConnection?.close()
        activeConnection = null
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

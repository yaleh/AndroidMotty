package com.example.androidmotty.usb

data class UsbSerialDevice(
    val deviceId: String,
    val physicalDeviceId: String = deviceId,
    val portIndex: Int = 0,
    val portCount: Int = 1,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean
)

interface SerialConnection {
    suspend fun read(): SerialReadResult

    suspend fun write(bytes: ByteArray)

    suspend fun setParameters(baudRate: Int) = Unit

    suspend fun setDataTerminalReady(dataTerminalReady: Boolean) = Unit

    suspend fun setRequestToSend(requestToSend: Boolean) = Unit

    suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) {
        setDataTerminalReady(dataTerminalReady)
        setRequestToSend(requestToSend)
    }

    fun close()
}

sealed interface SerialReadResult {
    data class Data(val bytes: ByteArray) : SerialReadResult

    data object Timeout : SerialReadResult

    data object Closed : SerialReadResult
}

interface UsbSerialManager {
    suspend fun discoverDevices(): List<UsbSerialDevice>

    suspend fun requestPermission(device: UsbSerialDevice): Boolean

    suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection
}

enum class SessionOwner {
    None,
    Monitor,
    Tunnel,
    Flash
}

enum class MonitorConnectionState {
    Idle,
    Connecting,
    Monitoring,
    Tunneling,
    Flashing,
    ReconnectingTunnel,
    Disconnected,
    Error
}

enum class MonitorLineEnding(val suffix: String) {
    None(""),
    LF("\n"),
    CR("\r"),
    CRLF("\r\n")
}

data class MonitorSessionState(
    val availableDevices: List<UsbSerialDevice> = emptyList(),
    val connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    val owner: SessionOwner = SessionOwner.None,
    val logs: List<String> = emptyList(),
    val monitorLineEnding: MonitorLineEnding = MonitorLineEnding.LF,
    val canSendMonitorInput: Boolean = false,
    val lastMonitorSendError: String? = null,
    val flashProgress: FlashProgress? = null,
    val errorMessage: String? = null,
    val tunnelSession: com.example.androidmotty.data.api.TunnelSessionDto? = null,
    val tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    val serialDiagnostics: SerialDiagnostics = SerialDiagnostics()
)

data class TunnelEventEntry(
    val tsMs: Long,
    val level: Level,
    val message: String
) {
    enum class Level { INFO, WARN, ERROR }
}

data class TunnelDiagnostics(
    val inboundFrames: Int = 0,
    val inboundBytes: Long = 0,
    val outboundFrames: Int = 0,
    val outboundBytes: Long = 0,
    val events: List<TunnelEventEntry> = emptyList()
)

data class SerialDiagnostics(
    val sessionId: Long? = null,
    val owner: SessionOwner = SessionOwner.None,
    val deviceId: String? = null,
    val physicalDeviceId: String? = null,
    val portIndex: Int? = null,
    val baudRate: Int? = null,
    val lastTrigger: String? = null,
    val lastEvent: String? = null,
    val lastReadBytes: Int? = null,
    val lastReadHex: String? = null,
    val lastWriteBytes: Int? = null,
    val readerActive: Boolean = false
)

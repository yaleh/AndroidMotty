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
    suspend fun read(): ByteArray?

    suspend fun write(bytes: ByteArray)

    suspend fun setParameters(baudRate: Int) = Unit

    suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) = Unit

    fun close()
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
    val tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics()
)

data class TunnelDiagnostics(
    val inboundFrames: Int = 0,
    val inboundBytes: Long = 0,
    val outboundFrames: Int = 0,
    val outboundBytes: Long = 0,
    val lastEvent: String? = null,
    val lastError: String? = null
)

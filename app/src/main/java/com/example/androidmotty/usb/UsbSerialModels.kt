package com.example.androidmotty.usb

data class UsbSerialDevice(
    val deviceId: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean
)

interface SerialConnection {
    suspend fun read(): ByteArray?

    suspend fun write(bytes: ByteArray)

    fun close()
}

interface UsbSerialManager {
    suspend fun discoverDevices(): List<UsbSerialDevice>

    suspend fun requestPermission(device: UsbSerialDevice): Boolean

    suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection
}

enum class MonitorConnectionState {
    Idle,
    Connecting,
    Monitoring,
    Disconnected,
    Error
}

data class MonitorSessionState(
    val availableDevices: List<UsbSerialDevice> = emptyList(),
    val connectionState: MonitorConnectionState = MonitorConnectionState.Idle,
    val logs: List<String> = emptyList(),
    val errorMessage: String? = null
)

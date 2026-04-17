package com.example.androidmotty.usb

class MonitorSessionRuntime(
    private val manager: UsbSerialManager
) {
    var state: MonitorSessionState = MonitorSessionState()
        private set
    private var activeConnection: SerialConnection? = null

    suspend fun refreshDevices() {
        state = state.copy(
            availableDevices = manager.discoverDevices(),
            errorMessage = null
        )
    }

    suspend fun connect(device: UsbSerialDevice, baudRate: Int) {
        state = state.copy(connectionState = MonitorConnectionState.Connecting, errorMessage = null)
        val granted = device.hasPermission || manager.requestPermission(device)
        if (!granted) {
            state = state.copy(
                connectionState = MonitorConnectionState.Error,
                errorMessage = "USB permission denied"
            )
            return
        }

        runCatching {
            manager.open(device, baudRate).also { connection ->
                activeConnection = connection
                connection.useMonitorSession()
            }
        }.onFailure { error ->
            state = state.copy(
                connectionState = MonitorConnectionState.Error,
                errorMessage = error.message ?: "USB monitor failed"
            )
        }
    }

    private suspend fun SerialConnection.useMonitorSession() {
        try {
            state = state.copy(connectionState = MonitorConnectionState.Monitoring)
            while (true) {
                val payload = read() ?: break
                if (payload.isEmpty()) continue
                state = state.copy(logs = state.logs + payload.decodeToString())
            }
            state = state.copy(connectionState = MonitorConnectionState.Disconnected)
        } finally {
            activeConnection = null
            close()
        }
    }

    fun disconnect() {
        activeConnection?.close()
        activeConnection = null
        state = state.copy(connectionState = MonitorConnectionState.Disconnected)
    }
}

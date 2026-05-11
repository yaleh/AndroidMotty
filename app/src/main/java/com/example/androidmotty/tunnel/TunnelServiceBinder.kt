package com.example.androidmotty.tunnel

import android.os.Binder
import com.example.androidmotty.usb.MonitorSessionState
import kotlinx.coroutines.flow.StateFlow

class TunnelServiceBinder(
    val stateFlow: StateFlow<MonitorSessionState>,
    private val disconnectFn: () -> Unit
) : Binder() {
    fun disconnect() = disconnectFn()
}

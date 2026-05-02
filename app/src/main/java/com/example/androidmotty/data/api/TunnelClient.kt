package com.example.androidmotty.data.api

import kotlinx.coroutines.flow.Flow

sealed interface TunnelEvent {
    data object Opened : TunnelEvent

    data class BytesReceived(val bytes: ByteArray) : TunnelEvent

    data class SignalReceived(val dataTerminalReady: Boolean, val requestToSend: Boolean) : TunnelEvent

    data class Closed(val code: Int, val reason: String?) : TunnelEvent

    data class Failure(val throwable: Throwable) : TunnelEvent
}

interface TunnelConnection {
    val events: Flow<TunnelEvent>

    suspend fun send(bytes: ByteArray): Boolean

    fun close()
}

interface TunnelClient {
    suspend fun connect(baseUrl: String): TunnelConnection
}

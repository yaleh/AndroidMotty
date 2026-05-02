package com.example.androidmotty.data.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

class OkHttpTunnelClient(
    private val webSocketFactory: WebSocketFactory
) : TunnelClient {
    constructor(client: OkHttpClient) : this(OkHttpWebSocketFactory(client))

    override suspend fun connect(baseUrl: String): TunnelConnection {
        val events = MutableSharedFlow<TunnelEvent>(replay = 1, extraBufferCapacity = 32)
        val request = Request.Builder()
            .url(baseUrl.toTunnelWebSocketUrl())
            .build()
        val socket = webSocketFactory.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    events.tryEmit(TunnelEvent.Opened)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val raw = bytes.toByteArray()
                    if (raw.isEmpty()) return
                    when (raw[0].toInt() and 0xFF) {
                        0x00 -> events.tryEmit(TunnelEvent.BytesReceived(raw.copyOfRange(1, raw.size)))
                        0x01 -> if (raw.size >= 3) {
                            events.tryEmit(
                                TunnelEvent.SignalReceived(
                                    dataTerminalReady = raw[1] != 0.toByte(),
                                    requestToSend = raw[2] != 0.toByte()
                                )
                            )
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    events.tryEmit(TunnelEvent.BytesReceived(text.encodeToByteArray()))
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    events.tryEmit(TunnelEvent.Closed(code, reason))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    events.tryEmit(TunnelEvent.Failure(t))
                }
            }
        )
        return OkHttpTunnelConnection(socket, events.asSharedFlow())
    }
}

private class OkHttpTunnelConnection(
    private val socket: WebSocket,
    override val events: Flow<TunnelEvent>
) : TunnelConnection {
    override suspend fun send(bytes: ByteArray): Boolean {
        val framed = ByteArray(bytes.size + 1)
        framed[0] = 0x00
        bytes.copyInto(framed, destinationOffset = 1)
        return socket.send(ByteString.of(*framed))
    }

    override fun close() {
        socket.close(1000, "client closing")
        socket.cancel()
    }
}

interface WebSocketFactory {
    fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket
}

private class OkHttpWebSocketFactory(
    private val client: OkHttpClient
) : WebSocketFactory {
    override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
        return client.newWebSocket(request, listener)
    }
}

private fun String.toTunnelWebSocketUrl(): String {
    val trimmed = trimEnd('/')
    return when {
        trimmed.startsWith("https://") -> "wss://${trimmed.removePrefix("https://").substringBefore('/')}/tunnel"
        trimmed.startsWith("http://") -> "ws://${trimmed.removePrefix("http://").substringBefore('/')}/tunnel"
        else -> "ws://${trimmed.substringBefore('/')}/tunnel"
    }
}

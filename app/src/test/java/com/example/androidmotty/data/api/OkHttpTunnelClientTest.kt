package com.example.androidmotty.data.api

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OkHttpTunnelClientTest {
    @Test
    fun `connect opens websocket at the given ws url`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        client.connect("ws://192.168.3.246:8765/tunnel/abc123")

        assertEquals("http://192.168.3.246:8765/tunnel/abc123", factory.lastRequestUrl)
    }

    @Test
    fun `connect opens secure websocket at the given wss url`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        client.connect("wss://motty.example.com/tunnel/abc123")

        assertEquals("https://motty.example.com/tunnel/abc123", factory.lastRequestUrl)
    }

    @Test
    fun `incoming binary websocket payload is exposed as tunnel bytes event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")
        val payload = byteArrayOf(0x00) + "hello".encodeToByteArray()

        factory.listener.onMessage(factory.socket, payload.toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.BytesReceived)
        assertArrayEquals("hello".encodeToByteArray(), (event as TunnelEvent.BytesReceived).bytes)
    }

    @Test
    fun `incoming text websocket payload is exposed as tunnel bytes event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")
        val payload = "\r\n"

        factory.listener.onMessage(factory.socket, payload)

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.BytesReceived)
        assertArrayEquals(payload.encodeToByteArray(), (event as TunnelEvent.BytesReceived).bytes)
    }

    @Test
    fun `send forwards bytes to websocket as binary payload`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")
        val payload = byteArrayOf(0x41, 0x42, 0x43)

        val accepted = connection.send(payload)

        assertTrue(accepted)
        assertArrayEquals(byteArrayOf(0x00, 0x41, 0x42, 0x43), factory.socket.binaryMessages.single())
    }

    @Test
    fun `incoming signal frame with dtr true and rts false emits SignalReceived event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")

        factory.listener.onMessage(factory.socket, byteArrayOf(0x01, 0x01, 0x00).toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.SignalReceived)
        val signal = event as TunnelEvent.SignalReceived
        assertTrue(signal.dataTerminalReady)
        assertFalse(signal.requestToSend)
    }

    @Test
    fun `incoming signal frame with dtr false and rts true emits SignalReceived event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")

        factory.listener.onMessage(factory.socket, byteArrayOf(0x01, 0x00, 0x01).toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.SignalReceived)
        val signal = event as TunnelEvent.SignalReceived
        assertFalse(signal.dataTerminalReady)
        assertTrue(signal.requestToSend)
    }

    @Test
    fun `incoming frame with unknown type byte is silently ignored`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")

        factory.listener.onMessage(factory.socket, byteArrayOf(0x42, 0x01, 0x02).toByteString())
        factory.listener.onMessage(factory.socket, (byteArrayOf(0x00) + "after".encodeToByteArray()).toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.BytesReceived)
        assertArrayEquals("after".encodeToByteArray(), (event as TunnelEvent.BytesReceived).bytes)
    }

    @Test
    fun `incoming empty binary frame is silently ignored`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("ws://192.168.3.246:8765/tunnel/test")

        factory.listener.onMessage(factory.socket, ByteArray(0).toByteString())
        factory.listener.onMessage(factory.socket, (byteArrayOf(0x00) + "after".encodeToByteArray()).toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.BytesReceived)
        assertArrayEquals("after".encodeToByteArray(), (event as TunnelEvent.BytesReceived).bytes)
    }

    private class FakeWebSocketFactory : WebSocketFactory {
        lateinit var listener: WebSocketListener
        val socket = FakeWebSocket()
        var lastRequestUrl: String? = null

        override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
            this.listener = listener
            lastRequestUrl = request.url.toString()
            return socket
        }
    }

    private class FakeWebSocket : WebSocket {
        val binaryMessages = mutableListOf<ByteArray>()

        override fun request(): Request = Request.Builder().url("http://localhost").build()

        override fun queueSize(): Long = 0L

        override fun send(text: String): Boolean = true

        override fun send(bytes: okio.ByteString): Boolean {
            binaryMessages += bytes.toByteArray()
            return true
        }

        override fun close(code: Int, reason: String?): Boolean = true

        override fun cancel() = Unit
    }
}

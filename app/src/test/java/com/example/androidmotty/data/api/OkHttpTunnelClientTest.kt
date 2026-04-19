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
import org.junit.Assert.assertTrue
import org.junit.Test

class OkHttpTunnelClientTest {
    @Test
    fun `connect converts http base url to websocket tunnel url`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        client.connect("http://192.168.3.246:8765")

        assertEquals("http://192.168.3.246:8765/tunnel", factory.lastRequestUrl)
    }

    @Test
    fun `connect converts https base url to secure websocket tunnel url`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        client.connect("https://motty.example.com/base")

        assertEquals("https://motty.example.com/tunnel", factory.lastRequestUrl)
    }

    @Test
    fun `incoming binary websocket payload is exposed as tunnel bytes event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("http://192.168.3.246:8765")
        val payload = "hello".encodeToByteArray()

        factory.listener.onMessage(factory.socket, payload.toByteString())

        val event = connection.events.first()
        assertTrue(event is TunnelEvent.BytesReceived)
        assertArrayEquals(payload, (event as TunnelEvent.BytesReceived).bytes)
    }

    @Test
    fun `incoming text websocket payload is exposed as tunnel bytes event`() = runTest {
        val factory = FakeWebSocketFactory()
        val client = OkHttpTunnelClient(factory)

        val connection = client.connect("http://192.168.3.246:8765")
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

        val connection = client.connect("http://192.168.3.246:8765")
        val payload = byteArrayOf(0x41, 0x42, 0x43)

        val accepted = connection.send(payload)

        assertTrue(accepted)
        assertArrayEquals(payload, factory.socket.binaryMessages.single())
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

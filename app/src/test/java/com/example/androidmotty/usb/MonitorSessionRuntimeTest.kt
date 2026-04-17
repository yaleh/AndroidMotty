package com.example.androidmotty.usb

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorSessionRuntimeTest {
    @Test
    fun `connect requests permission opens connection and appends logs`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "BL616 Demo Board",
            vendorId = 0x1A86,
            productId = 0x7523,
            hasPermission = false
        )
        val runtime = MonitorSessionRuntime(
            manager = object : UsbSerialManager {
                override suspend fun discoverDevices(): List<UsbSerialDevice> = listOf(device)

                override suspend fun requestPermission(device: UsbSerialDevice): Boolean = true

                override suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection {
                    return object : SerialConnection {
                        private var reads = 0

                        override suspend fun read(): ByteArray? {
                            reads += 1
                            return if (reads == 1) "boot ok".encodeToByteArray() else null
                        }

                        override suspend fun write(bytes: ByteArray) = Unit

                        override fun close() = Unit
                    }
                }
            }
        )

        runtime.refreshDevices()
        runtime.connect(device, baudRate = 2_000_000)

        val state = runtime.state
        assertEquals(MonitorConnectionState.Disconnected, state.connectionState)
        assertEquals(listOf("BL616 Demo Board"), state.availableDevices.map { it.displayName })
        assertTrue(state.logs.any { it.contains("boot ok") })
    }

    @Test
    fun `connect surfaces permission denial`() = runTest {
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Denied Board",
            vendorId = 1,
            productId = 2,
            hasPermission = false
        )
        val runtime = MonitorSessionRuntime(
            manager = object : UsbSerialManager {
                override suspend fun discoverDevices(): List<UsbSerialDevice> = listOf(device)

                override suspend fun requestPermission(device: UsbSerialDevice): Boolean = false

                override suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection {
                    error("should not open")
                }
            }
        )

        runtime.connect(device, baudRate = 115200)

        assertEquals(MonitorConnectionState.Error, runtime.state.connectionState)
        assertEquals("USB permission denied", runtime.state.errorMessage)
    }

    @Test
    fun `disconnect closes active connection`() = runTest {
        var closed = false
        val device = UsbSerialDevice(
            deviceId = "usb-1",
            displayName = "Loopback Board",
            vendorId = 1,
            productId = 2,
            hasPermission = true
        )
        val runtime = MonitorSessionRuntime(
            manager = object : UsbSerialManager {
                override suspend fun discoverDevices(): List<UsbSerialDevice> = listOf(device)

                override suspend fun requestPermission(device: UsbSerialDevice): Boolean = true

                override suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection {
                    return object : SerialConnection {
                        override suspend fun read(): ByteArray? {
                            yield()
                            return if (closed) null else ByteArray(0)
                        }

                        override suspend fun write(bytes: ByteArray) = Unit

                        override fun close() {
                            closed = true
                        }
                    }
                }
            }
        )

        val job = backgroundScope.launch { runtime.connect(device, 115200) }
        kotlinx.coroutines.yield()

        runtime.disconnect()
        job.join()

        assertTrue(closed)
        assertEquals(MonitorConnectionState.Disconnected, runtime.state.connectionState)
        assertFalse(runtime.state.logs.isNotEmpty())
    }
}

package com.example.androidmotty.usb

import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import java.lang.reflect.Proxy
import org.junit.Assert.assertSame
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AndroidUsbSerialManagerTest {
    @Test
    fun `buildUsbSerialDevices keeps single port identity compact`() {
        val devices = buildUsbSerialDevices(
            physicalDeviceId = "42",
            displayName = "LC BL616",
            vendorId = 0xFFFF,
            productId = 0x6162,
            hasPermission = true,
            portCount = 1
        )

        assertEquals(
            listOf(
                UsbSerialDevice(
                    deviceId = "42",
                    physicalDeviceId = "42",
                    portIndex = 0,
                    portCount = 1,
                    displayName = "LC BL616",
                    vendorId = 0xFFFF,
                    productId = 0x6162,
                    hasPermission = true
                )
            ),
            devices
        )
    }

    @Test
    fun `buildUsbSerialDevices expands multi port device into multiple selectable targets`() {
        val devices = buildUsbSerialDevices(
            physicalDeviceId = "42",
            displayName = "LC BL616",
            vendorId = 0xFFFF,
            productId = 0x6162,
            hasPermission = false,
            portCount = 2
        )

        assertEquals(
            listOf(
                UsbSerialDevice(
                    deviceId = "42:0",
                    physicalDeviceId = "42",
                    portIndex = 0,
                    portCount = 2,
                    displayName = "LC BL616",
                    vendorId = 0xFFFF,
                    productId = 0x6162,
                    hasPermission = false
                ),
                UsbSerialDevice(
                    deviceId = "42:1",
                    physicalDeviceId = "42",
                    portIndex = 1,
                    portCount = 2,
                    displayName = "LC BL616",
                    vendorId = 0xFFFF,
                    productId = 0x6162,
                    hasPermission = false
                )
            ),
            devices
        )
    }

    @Test
    fun `resolveUsbSerialPort selects the requested sibling port`() {
        val firstPort = serialPortProxy("port-0")
        val secondPort = serialPortProxy("port-1")
        val driver = serialDriverProxy(listOf(firstPort, secondPort))

        val resolved = resolveUsbSerialPort(
            driver = driver,
            device = UsbSerialDevice(
                deviceId = "42:1",
                physicalDeviceId = "42",
                portIndex = 1,
                portCount = 2,
                displayName = "LC BL616",
                vendorId = 0xFFFF,
                productId = 0x6162,
                hasPermission = true
            )
        )

        assertSame(secondPort, resolved)
    }

    @Test
    fun `resolveUsbSerialPort fails explicitly when the selected sibling port is unavailable`() {
        val driver = serialDriverProxy(listOf(serialPortProxy("port-0")))

        try {
            resolveUsbSerialPort(
                driver = driver,
                device = UsbSerialDevice(
                    deviceId = "42:1",
                    physicalDeviceId = "42",
                    portIndex = 1,
                    portCount = 2,
                    displayName = "LC BL616",
                    vendorId = 0xFFFF,
                    productId = 0x6162,
                    hasPermission = true
                )
            )
            fail("Expected missing selected port to throw")
        } catch (error: IllegalStateException) {
            assertEquals("USB serial port 1 is missing for LC BL616", error.message)
        }
    }

    private fun serialDriverProxy(ports: List<UsbSerialPort>): UsbSerialDriver {
        return Proxy.newProxyInstance(
            UsbSerialDriver::class.java.classLoader,
            arrayOf(UsbSerialDriver::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getPorts" -> ports
                "toString" -> "UsbSerialDriverProxy"
                "hashCode" -> System.identityHashCode(ports)
                "equals" -> false
                else -> error("Unexpected driver method: ${method.name}")
            }
        } as UsbSerialDriver
    }

    private fun serialPortProxy(label: String): UsbSerialPort {
        return Proxy.newProxyInstance(
            UsbSerialPort::class.java.classLoader,
            arrayOf(UsbSerialPort::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "toString" -> label
                "hashCode" -> System.identityHashCode(label)
                "equals" -> false
                else -> error("Unexpected port method: ${method.name}")
            }
        } as UsbSerialPort
    }
}

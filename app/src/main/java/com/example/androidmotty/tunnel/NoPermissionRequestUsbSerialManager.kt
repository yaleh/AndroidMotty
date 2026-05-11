package com.example.androidmotty.tunnel

import com.example.androidmotty.usb.UsbSerialDevice
import com.example.androidmotty.usb.UsbSerialManager

class NoPermissionRequestUsbSerialManager(
    private val delegate: UsbSerialManager
) : UsbSerialManager by delegate {
    override suspend fun requestPermission(device: UsbSerialDevice): Boolean = false
}

package com.example.androidmotty.usb

import android.util.Log

internal fun ByteArray.toHexString(): String {
    return joinToString(separator = " ") { byte -> "%02X".format(byte.toInt() and 0xFF) }
}

internal fun serialDebugLog(message: String) {
    println("$AndroidUsbSerialDebugTag: $message")
    runCatching { Log.i(AndroidUsbSerialDebugTag, message) }
}

internal fun serialPayloadDebugLog(message: String) {
    if (AndroidUsbSerialDetailedPayloadLogging) {
        serialDebugLog(message)
    }
}

private const val AndroidUsbSerialDebugTag = "AndroidMottySerial"
private const val AndroidUsbSerialDetailedPayloadLogging = false

package com.example.androidmotty.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class AndroidUsbSerialManager(
    private val context: Context,
    private val usbManager: UsbManager = context.getSystemService(UsbManager::class.java),
    private val prober: UsbSerialProber = UsbSerialProber.getDefaultProber()
) : UsbSerialManager {
    private val permissionAction = "${context.packageName}.USB_PERMISSION"
    private val knownDrivers = linkedMapOf<String, UsbSerialDriver>()

    override suspend fun discoverDevices(): List<UsbSerialDevice> = withContext(Dispatchers.IO) {
        buildList {
            prober.findAllDrivers(usbManager).forEach { driver ->
                val discovered = driver.device.toUsbSerialDevices(
                    hasPermission = usbManager.hasPermission(driver.device),
                    portCount = driver.ports.size
                )
                discovered.forEach { device ->
                    knownDrivers[device.physicalDeviceId] = driver
                    add(device)
                }
            }
        }
    }

    override suspend fun requestPermission(device: UsbSerialDevice): Boolean {
        val driver = resolveDriver(device) ?: return false
        serialDebugLog(
            "requestPermission start device=${device.deviceId} physical=${device.physicalDeviceId} managerHasPermission=${usbManager.hasPermission(driver.device)}"
        )
        if (usbManager.hasPermission(driver.device)) return true

        return suspendCancellableCoroutine { continuation ->
            val handler = Handler(Looper.getMainLooper())
            var finished = false
            lateinit var receiver: BroadcastReceiver

            fun finish(result: Boolean) {
                if (finished) return
                finished = true
                serialDebugLog("requestPermission finish result=$result device=${device.deviceId}")
                runCatching { context.unregisterReceiver(receiver) }
                handler.removeCallbacksAndMessages(null)
                if (continuation.isActive) continuation.resume(result)
            }

            receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action != permissionAction) return
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    finish(granted || usbManager.hasPermission(driver.device))
                }
            }
            val filter = IntentFilter(permissionAction)
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            continuation.invokeOnCancellation {
                finished = true
                handler.removeCallbacksAndMessages(null)
                runCatching { context.unregisterReceiver(receiver) }
            }

            usbManager.requestPermission(
                driver.device,
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(permissionAction).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
            )

            handler.postDelayed(object : Runnable {
                override fun run() {
                    when {
                        finished -> Unit
                        usbManager.hasPermission(driver.device) -> finish(true)
                        else -> handler.postDelayed(this, 200)
                    }
                }
            }, 200)
        }
    }

    override suspend fun open(device: UsbSerialDevice, baudRate: Int): SerialConnection = withContext(Dispatchers.IO) {
        val driver = requireNotNull(resolveDriver(device)) { "USB device ${device.displayName} is no longer available" }
        val connection = requireNotNull(usbManager.openDevice(driver.device)) {
            "Failed to open USB device ${device.displayName}"
        }
        val port = resolveUsbSerialPort(driver, device)
        serialDebugLog(
            "open device=${device.deviceId} physical=${device.physicalDeviceId} portIndex=${device.portIndex} portCount=${device.portCount} baudRate=$baudRate"
        )
        port.open(connection)
        port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        Mik3ySerialConnection(port)
    }

    private fun resolveDriver(device: UsbSerialDevice): UsbSerialDriver? {
        return knownDrivers[device.physicalDeviceId]
            ?: prober.findAllDrivers(usbManager).firstOrNull { it.device.deviceId.toString() == device.physicalDeviceId }
    }
}

internal fun resolveUsbSerialPort(
    driver: UsbSerialDriver,
    device: UsbSerialDevice
): UsbSerialPort {
    return driver.ports.getOrNull(device.portIndex)
        ?: error("USB serial port ${device.portIndex} is missing for ${device.displayName}")
}

internal fun buildUsbSerialDevices(
    physicalDeviceId: String,
    displayName: String,
    vendorId: Int,
    productId: Int,
    hasPermission: Boolean,
    portCount: Int
): List<UsbSerialDevice> {
    val normalizedPortCount = portCount.coerceAtLeast(1)
    return List(normalizedPortCount) { portIndex ->
        UsbSerialDevice(
            deviceId = if (normalizedPortCount == 1) {
                physicalDeviceId
            } else {
                "$physicalDeviceId:$portIndex"
            },
            physicalDeviceId = physicalDeviceId,
            portIndex = portIndex,
            portCount = normalizedPortCount,
            displayName = displayName,
            vendorId = vendorId,
            productId = productId,
            hasPermission = hasPermission
        )
    }
}

private fun android.hardware.usb.UsbDevice.toUsbSerialDevices(
    hasPermission: Boolean,
    portCount: Int
): List<UsbSerialDevice> {
    val product = productName ?: deviceName.substringAfterLast('/')
    val manufacturer = manufacturerName?.takeIf { it.isNotBlank() }
    return buildUsbSerialDevices(
        physicalDeviceId = deviceId.toString(),
        displayName = listOfNotNull(manufacturer, product).joinToString(" ").ifBlank { deviceName },
        vendorId = vendorId,
        productId = productId,
        hasPermission = hasPermission,
        portCount = portCount
    )
}

private class Mik3ySerialConnection(
    private val port: UsbSerialPort
) : SerialConnection {
    @Volatile
    private var closed = false

    override suspend fun read(): SerialReadResult = withContext(Dispatchers.IO) {
        if (closed) return@withContext SerialReadResult.Closed
        val buffer = ByteArray(256)
        val startedAtMs = SystemClock.elapsedRealtime()
        val length = runCatching { port.read(buffer, 250) }.getOrElse { error ->
            if (closed) return@withContext SerialReadResult.Closed
            serialDebugLog("read failed after ${SystemClock.elapsedRealtime() - startedAtMs}ms error=${error.message.orEmpty()}")
            throw error
        }
        when {
            closed -> SerialReadResult.Closed
            length < 0 -> SerialReadResult.Closed
            length == 0 -> SerialReadResult.Timeout
            else -> SerialReadResult.Data(buffer.copyOf(length).also { payload ->
                serialPayloadDebugLog(
                    "read bytes=${payload.size} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} hex=${payload.toHexString()}"
                )
            })
        }
    }

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        if (!closed) {
            serialPayloadDebugLog("write start bytes=${bytes.size} hex=${bytes.toHexString()}")
            val startedAtMs = SystemClock.elapsedRealtime()
            runCatching {
                port.write(bytes, 250)
            }.onSuccess {
                serialPayloadDebugLog("write done bytes=${bytes.size} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs}")
            }.onFailure { error ->
                serialDebugLog(
                    "write failed bytes=${bytes.size} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${error.message.orEmpty()}"
                )
                throw error
            }
        }
    }

    override suspend fun setParameters(baudRate: Int) = withContext(Dispatchers.IO) {
        if (!closed) {
            serialDebugLog("setParameters baudRate=$baudRate dataBits=8 stopBits=1 parity=none")
            port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        }
    }

    override suspend fun setDataTerminalReady(dataTerminalReady: Boolean) = withContext(Dispatchers.IO) {
        if (!closed) {
            serialDebugLog("setDTR dtr=$dataTerminalReady")
            port.setDTR(dataTerminalReady)
        }
    }

    override suspend fun setRequestToSend(requestToSend: Boolean) = withContext(Dispatchers.IO) {
        if (!closed) {
            serialDebugLog("setRTS rts=$requestToSend")
            port.setRTS(requestToSend)
        }
    }

    override suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) = withContext(Dispatchers.IO) {
        if (!closed) {
            serialDebugLog("setControlLines dtr=$dataTerminalReady rts=$requestToSend")
            port.setDTR(dataTerminalReady)
            port.setRTS(requestToSend)
        }
    }

    override fun close() {
        closed = true
        runCatching { port.close() }
    }
}

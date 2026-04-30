package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

class Bl61xFlashProgrammer(
    private val chunkSize: Int = 2048,
    private val retryDelayMs: Long = 50,
    private val commandDelayMs: Long = 10
) : FlashProgrammer {
    @Volatile
    private var aborted = false
    private val leftover = ArrayDeque<Byte>()

    override fun abort() {
        aborted = true
    }

    override suspend fun flash(
        connection: SerialConnection,
        assets: DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int,
        emit: (FlashEvent) -> Unit
    ): FlashResult {
        aborted = false
        leftover.clear()
        val startAt = System.currentTimeMillis()
        emit(FlashEvent.Progress("connect", 0))
        connection.setParameters(115200)
        triggerBoot(connection)
        sync(connection)
        val bootInfo = sendCommand(connection, 0x10, byteArrayOf(), romMode = false, responseTimeoutMs = 2_000)
        val chip = parseChip(bootInfo)
        val flashId = parseFlashId(bootInfo)
        emit(FlashEvent.Log("boot info ok: chip=$chip flashId=${flashId ?: "unknown"}"))
        emit(FlashEvent.Progress("connect", 20))
        setBootTimeout(connection, bootInfo)
        emit(FlashEvent.Progress("connect", 30))
        sendCommand(connection, 0x22, u32le(1) + u32le(115200), romMode = true, responseTimeoutMs = 2_000)
        delay(commandDelayMs)
        emit(FlashEvent.Progress("connect", 60))
        val flashSet = deriveFlashSet(bootInfo)
        sendCommand(connection, 0x3B, u32le(flashSet), romMode = true, responseTimeoutMs = 2_000)
        emit(FlashEvent.Progress("connect", 100))
        emit(FlashEvent.Log("flash parameters configured"))

        erase(connection, assets.segments, eraseMode, emit)
        write(connection, assets.segments, emit)

        emit(FlashEvent.Progress("reset", 0))
        runCatching {
            sendCommand(connection, 0x21, byteArrayOf(), romMode = true, responseTimeoutMs = 500)
        }
        emit(FlashEvent.Progress("reset", 100))
        emit(FlashEvent.Log("done"))
        return FlashResult(
            chip = chip,
            flashId = flashId,
            sha256Match = null,
            elapsedMs = System.currentTimeMillis() - startAt
        )
    }

    private suspend fun triggerBoot(connection: SerialConnection) {
        runCatching {
            connection.setControlLines(false, true)
            delay(100)
            connection.setControlLines(true, true)
            delay(50)
            connection.setControlLines(true, false)
            delay(100)
        }
    }

    private suspend fun sync(connection: SerialConnection) {
        repeat(8) { attempt ->
            ensureNotAborted()
            connection.write(ByteArray(8) { 0x55.toByte() })
            val ack = readExact(connection, 2, 200)
            val hasOk = ack.any { it == 0x4F.toByte() || it == 0x4B.toByte() }
            if (hasOk) return
            if (attempt < 7) delay(50)
        }
        throw FlashException(FlashErrorCode.SyncFailed, "sync failed after 8 attempts")
    }

    private suspend fun setBootTimeout(connection: SerialConnection, bootInfo: ByteArray) {
        val isA0 = bootInfo.firstOrNull() == 0x01.toByte()
        if (isA0) {
            sendCommand(
                connection,
                0x50,
                u32le(0x6102DF04.toInt()) + u32le(0x27101200),
                romMode = true,
                responseTimeoutMs = 2_000
            )
        } else {
            sendCommand(connection, 0x23, u32le(10_000), romMode = true, responseTimeoutMs = 2_000)
        }
    }

    private suspend fun erase(
        connection: SerialConnection,
        segments: List<FirmwareSegmentAsset>,
        eraseMode: String,
        emit: (FlashEvent) -> Unit
    ) {
        emit(FlashEvent.Progress("erase", 0))
        if (eraseMode == "full") {
            sendCommand(connection, 0x30, u32le(0) + u32le(0x00FFFFFF), romMode = true, responseTimeoutMs = 60_000)
        } else {
            segments.forEach { segment ->
                ensureNotAborted()
                val startAligned = segment.addr and 0xFFFFF000.toInt()
                val endAligned = (segment.addr + segment.bytes.size - 1) or 0xFFF
                sendCommand(
                    connection,
                    0x30,
                    u32le(startAligned) + u32le(endAligned),
                    romMode = true,
                    responseTimeoutMs = 30_000
                )
            }
        }
        emit(FlashEvent.Progress("erase", 100))
    }

    private suspend fun write(
        connection: SerialConnection,
        segments: List<FirmwareSegmentAsset>,
        emit: (FlashEvent) -> Unit
    ) {
        val totalBytes = segments.sumOf { it.bytes.size }.coerceAtLeast(1)
        var written = 0
        emit(FlashEvent.Progress("write", 0))
        segments.forEach { segment ->
            var offset = 0
            while (offset < segment.bytes.size) {
                ensureNotAborted()
                val chunk = segment.bytes.copyOfRange(offset, minOf(offset + chunkSize, segment.bytes.size))
                val address = segment.addr + offset
                retry(3) {
                    sendCommand(
                        connection,
                        0x31,
                        u32le(address) + chunk,
                        romMode = true,
                        responseTimeoutMs = 5_000
                    )
                }
                written += chunk.size
                emit(FlashEvent.Progress("write", (written * 100 / totalBytes), "0x${address.toString(16)}"))
                offset += chunk.size
            }
        }
    }

    private suspend fun retry(maxAttempts: Int, action: suspend () -> Unit) {
        var lastError: Throwable? = null
        repeat(maxAttempts) { index ->
            try {
                action()
                return
            } catch (error: Throwable) {
                if (error is FlashException && error.code == FlashErrorCode.Aborted) throw error
                lastError = error
                if (index < maxAttempts - 1) delay(retryDelayMs)
            }
        }
        throw lastError ?: FlashException(FlashErrorCode.CommandError, "flash write failed")
    }

    private suspend fun sendCommand(
        connection: SerialConnection,
        cmd: Int,
        payload: ByteArray,
        romMode: Boolean,
        responseTimeoutMs: Long
    ): ByteArray {
        ensureNotAborted()
        connection.write(if (romMode) buildRomFrame(cmd, payload) else buildFrame(cmd, payload))
        return if (romMode) {
            val ack = readExact(connection, 2, responseTimeoutMs)
            if (ack.none { it == 0x4F.toByte() || it == 0x4B.toByte() }) {
                throw FlashException(FlashErrorCode.CommandError, "ROM command 0x${cmd.toString(16)} failed")
            }
            byteArrayOf()
        } else {
            readResponse(connection, responseTimeoutMs)
        }
    }

    private suspend fun readResponse(connection: SerialConnection, timeoutMs: Long): ByteArray {
        val ack = readExact(connection, 2, timeoutMs)
        if (ack.none { it == 0x4F.toByte() || it == 0x4B.toByte() }) {
            throw FlashException(FlashErrorCode.CommandError, "command response missing OK")
        }
        var lenBytes = readExact(connection, 2, timeoutMs)
        while (lenBytes[0] == 0x4F.toByte() && lenBytes[1] == 0x4B.toByte()) {
            lenBytes = readExact(connection, 2, timeoutMs)
        }
        val length = (lenBytes[1].toInt() and 0xFF shl 8) or (lenBytes[0].toInt() and 0xFF)
        return if (length == 0) byteArrayOf() else readExact(connection, length, timeoutMs)
    }

    private suspend fun readExact(connection: SerialConnection, size: Int, timeoutMs: Long): ByteArray {
        val buffer = ArrayList<Byte>(size)
        return try {
            withTimeout(timeoutMs) {
                while (leftover.isNotEmpty() && buffer.size < size) {
                    buffer += leftover.removeFirst()
                }
                while (buffer.size < size) {
                    ensureNotAborted()
                    when (val result = connection.read()) {
                        SerialReadResult.Closed -> throw FlashException(FlashErrorCode.PortError, "serial port closed")
                        SerialReadResult.Timeout -> continue
                        is SerialReadResult.Data -> {
                            result.bytes.forEach { byte ->
                                if (buffer.size < size) {
                                    buffer += byte
                                } else {
                                    leftover += byte
                                }
                            }
                        }
                    }
                }
                ByteArray(size) { index -> buffer[index] }
            }
        } catch (error: FlashException) {
            throw error
        } catch (error: Throwable) {
            throw FlashException(FlashErrorCode.Timeout, "timeout waiting for serial response", error)
        }
    }

    private fun parseChip(bootInfo: ByteArray): String {
        val chipType = bootInfo.getOrNull(2)?.toInt()?.and(0xFF) ?: -1
        return when (chipType) {
            0x18 -> "bl616"
            0x20 -> "bl618"
            else -> "bl616"
        }
    }

    private fun parseFlashId(bootInfo: ByteArray): String? {
        if (bootInfo.size < 17) return null
        return bootInfo.copyOfRange(14, 17).joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    private fun deriveFlashSet(bootInfo: ByteArray): Int {
        val swUsage = if (bootInfo.size >= 12) {
            ((bootInfo[11].toInt() and 0xFF) shl 24) or
                ((bootInfo[10].toInt() and 0xFF) shl 16) or
                ((bootInfo[9].toInt() and 0xFF) shl 8) or
                (bootInfo[8].toInt() and 0xFF)
        } else {
            0
        }
        val flashPin = swUsage ushr 14 and 0x3F
        return flashPin or (0x41 shl 8) or (0x01 shl 16)
    }

    private fun buildFrame(cmd: Int, payload: ByteArray): ByteArray {
        val lenLo = payload.size and 0xFF
        val lenHi = payload.size shr 8 and 0xFF
        var checksum = (lenLo + lenHi) and 0xFF
        payload.forEach { checksum = (checksum + (it.toInt() and 0xFF)) and 0xFF }
        return byteArrayOf(cmd.toByte(), checksum.toByte(), lenLo.toByte(), lenHi.toByte()) + payload
    }

    private fun buildRomFrame(cmd: Int, payload: ByteArray): ByteArray {
        val lenLo = payload.size and 0xFF
        val lenHi = payload.size shr 8 and 0xFF
        return byteArrayOf(cmd.toByte(), 0x00, lenLo.toByte(), lenHi.toByte()) + payload
    }

    private fun u32le(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            (value ushr 8 and 0xFF).toByte(),
            (value ushr 16 and 0xFF).toByte(),
            (value ushr 24 and 0xFF).toByte()
        )
    }

    private fun ensureNotAborted() {
        if (aborted) throw FlashException(FlashErrorCode.Aborted, "aborted")
    }
}

package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withTimeout

internal object EspCommand {
    const val FlashBegin = 0x02
    const val FlashData = 0x03
    const val FlashEnd = 0x04
    const val Sync = 0x08
    const val SpiAttach = 0x0D
    const val ChangeBaudRate = 0x0F
    const val SpiSetParams = 0x0B
}

internal enum class Esp8266BootProfile(val logName: String, val resetDelayMs: Long) {
    Short("esp8266_reset_50", 50),
    Long("esp8266_reset_550", 550)
}

class EspFlashProgrammer(
    private val blockSize: Int = 0x400,
    private val syncAttempts: Int = 7,
    private val syncTimeoutMs: Long = 100,
    private val commandTimeoutMs: Long = 3_000,
    private val bootStepDelayMs: Long = 100,
    private val bootReleaseDelayMs: Long = 150,
    private val postBootDelayMs: Long = 500,
    private val postSyncSettleDelayMs: Long = 250
) : FlashProgrammer {
    @Volatile
    private var aborted = false
    private val readBuffer = ArrayDeque<Byte>()
    private var commandSequence = 0L
    private var frameSequence = 0L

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
        if (aborted) {
            aborted = false
            throw FlashException(FlashErrorCode.Aborted, "aborted")
        }
        aborted = false
        readBuffer.clear()
        commandSequence = 0L
        frameSequence = 0L
        val startAt = System.currentTimeMillis()
        val chip = assets.chip.lowercase()
        emit(FlashEvent.Progress("connect", 0))
        connection.setParameters(115200)
        enterBootloaderAndSync(connection, chip)
        emit(FlashEvent.Progress("connect", 25))

        if (chip == "esp32") {
            sendCommand(connection, EspCommand.SpiAttach, byteArrayOf(0, 0, 0, 0))
            if (baudRate > 115200) {
                sendCommand(connection, EspCommand.ChangeBaudRate, u32le(baudRate) + u32le(115200))
                connection.setParameters(baudRate)
            }
        }

        emit(FlashEvent.Progress("connect", 100))
        writeSegments(connection, assets.segments, eraseMode, emit)
        emit(FlashEvent.Progress("reset", 0))
        sendCommand(connection, EspCommand.FlashEnd, u32le(1))
        emit(FlashEvent.Progress("reset", 100))
        emit(FlashEvent.Log("done"))
        return FlashResult(
            chip = chip,
            flashId = null,
            sha256Match = null,
            elapsedMs = System.currentTimeMillis() - startAt
        )
    }

    private suspend fun enterBootloaderAndSync(connection: SerialConnection, chip: String) {
        if (chip != "esp8266") {
            enterBootloader(connection, chip, profile = null)
            sync(connection, profileName = null)
            return
        }

        var lastError: Throwable? = null
        val profiles = listOf(Esp8266BootProfile.Short, Esp8266BootProfile.Long)
        repeat(syncAttempts) { attempt ->
            val profile = profiles[attempt % profiles.size]
            try {
                enterBootloader(connection, chip, profile)
                clearPendingBytes("pre_sync_${profile.logName}")
                sync(connection, profile.logName)
                return
            } catch (error: Throwable) {
                lastError = error
                if (error is FlashException && error.code != FlashErrorCode.SyncFailed) {
                    throw error
                }
                serialDebugLog(
                    "esp_boot profile_failed profile=${profile.logName} attempt=${attempt + 1}/$syncAttempts error=${error.message.orEmpty()}"
                )
                clearPendingBytes("profile_retry_${profile.logName}")
            }
        }

        throw (lastError as? FlashException)
            ?: FlashException(FlashErrorCode.SyncFailed, "ESP sync failed after boot profile retries")
    }

    private suspend fun enterBootloader(
        connection: SerialConnection,
        chip: String,
        profile: Esp8266BootProfile?
    ) {
        runCatching {
            if (chip == "esp8266") {
                val resetDelayMs = profile?.resetDelayMs ?: 50
                serialDebugLog("esp_boot enter_bootloader profile=${profile?.logName.orEmpty()} stage=idle dtr=false rts=false")
                connection.setRequestToSend(requestToSend = false)
                connection.setDataTerminalReady(dataTerminalReady = false)
                delay(bootStepDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=${profile?.logName.orEmpty()} stage=assert_boot dtr=true rts=false")
                connection.setDataTerminalReady(dataTerminalReady = true)
                connection.setRequestToSend(requestToSend = false)
                delay(resetDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=${profile?.logName.orEmpty()} stage=release_boot dtr=false rts=false")
                connection.setDataTerminalReady(dataTerminalReady = false)
            } else {
                // Match the classic esptool reset sequence:
                // keep GPIO0 high, pull EN low, then pull GPIO0 low while EN is still low,
                // and only then release EN.
                serialDebugLog("esp_boot enter_bootloader profile=default stage=idle dtr=false rts=false")
                connection.setControlLines(dataTerminalReady = false, requestToSend = false)
                delay(bootStepDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=default stage=reset_low dtr=false rts=true")
                connection.setControlLines(dataTerminalReady = false, requestToSend = true)
                delay(bootStepDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=default stage=gpio0_low_while_reset dtr=true rts=true")
                connection.setControlLines(dataTerminalReady = true, requestToSend = true)
                delay(bootReleaseDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=default stage=release_reset_keep_gpio0_low dtr=true rts=false")
                connection.setControlLines(dataTerminalReady = true, requestToSend = false)
                delay(bootReleaseDelayMs)
                serialDebugLog("esp_boot enter_bootloader profile=default stage=release_all dtr=false rts=false")
                connection.setControlLines(dataTerminalReady = false, requestToSend = false)
            }
        }
    }

    private suspend fun sync(connection: SerialConnection, profileName: String?) {
        val syncPayload = byteArrayOf(0x07, 0x07, 0x12, 0x20) + ByteArray(32) { 0x55.toByte() }
        val syncResponseTimeoutMs = syncTimeoutMs * 100
        repeat(syncAttempts) { attempt ->
            ensureNotAborted()
            serialDebugLog(
                "esp_sync attempt=${attempt + 1}/$syncAttempts timeoutMs=$syncTimeoutMs totalTimeoutMs=$syncResponseTimeoutMs pendingBytes=${readBuffer.size} profile=${profileName.orEmpty()}"
            )
            runCatching {
                sendCommand(connection, EspCommand.Sync, syncPayload, responseTimeoutMs = syncResponseTimeoutMs)
                clearPendingBytes("post_sync")
                serialDebugLog("esp_sync ok attempt=${attempt + 1}/$syncAttempts profile=${profileName.orEmpty()}")
                return
            }.onFailure { error ->
                serialDebugLog(
                    "esp_sync failed attempt=${attempt + 1}/$syncAttempts profile=${profileName.orEmpty()} error=${error.message.orEmpty()}"
                )
            }
            if (attempt < syncAttempts - 1) {
                delay(postSyncSettleDelayMs)
                delay(100)
            }
        }
        throw FlashException(FlashErrorCode.SyncFailed, "ESP boot sync failed after $syncAttempts attempts")
    }

    private suspend fun drainPendingBytes(
        connection: SerialConnection,
        reason: String,
        quietWindowMs: Long,
        maxDrainMs: Long
    ) {
        val startedAt = System.currentTimeMillis()
        val discarded = ArrayList<Byte>()
        while (System.currentTimeMillis() - startedAt < maxDrainMs) {
            val result = withTimeoutOrNull(quietWindowMs) { connection.read() } ?: break
            when (result) {
                SerialReadResult.Closed -> throw FlashException(FlashErrorCode.PortError, "serial port closed")
                SerialReadResult.Timeout -> break
                is SerialReadResult.Data -> {
                    if (result.bytes.isNotEmpty()) {
                        discarded.addAll(result.bytes.toList())
                    }
                }
            }
        }
        if (discarded.isNotEmpty()) {
            serialDebugLog(
                "esp_buffer_discard reason=$reason bytes=${discarded.size} hex=${discarded.toByteArray().toHexString()}"
            )
        }
    }

    private suspend fun writeSegments(
        connection: SerialConnection,
        segments: List<FirmwareSegmentAsset>,
        eraseMode: String,
        emit: (FlashEvent) -> Unit
    ) {
        val totalBytes = segments.sumOf { it.bytes.size }.coerceAtLeast(1)
        var written = 0
        emit(FlashEvent.Progress("erase", if (eraseMode == "full") 100 else 0))
        emit(FlashEvent.Progress("write", 0))
        segments.forEach { segment ->
            ensureNotAborted()
            val paddedSize = alignUp(segment.bytes.size, blockSize)
            val blockCount = paddedSize / blockSize
            val flashBeginTimeoutMs = eraseTimeoutMs(paddedSize)
            sendCommand(
                connection,
                EspCommand.FlashBegin,
                u32le(paddedSize) + u32le(blockCount) + u32le(blockSize) + u32le(segment.addr),
                responseTimeoutMs = flashBeginTimeoutMs
            )
            segment.bytes.asList().chunked(blockSize).forEachIndexed { sequence, chunk -> 
                ensureNotAborted()
                val chunkBytes = chunk.toByteArray()
                val paddedChunk = if (chunkBytes.size == blockSize) {
                    chunkBytes
                } else {
                    chunkBytes + ByteArray(blockSize - chunkBytes.size) { 0xFF.toByte() }
                }
                sendCommand(
                    connection,
                    EspCommand.FlashData,
                    u32le(paddedChunk.size) + u32le(sequence) + u32le(0) + u32le(0) + paddedChunk,
                    responseTimeoutMs = 10_000
                )
                written += chunkBytes.size
                emit(
                    FlashEvent.Progress(
                        phase = "write",
                        percent = written * 100 / totalBytes,
                        detail = "0x${(segment.addr + sequence * blockSize).toString(16)}"
                    )
                )
            }
        }
    }

    private suspend fun sendCommand(
        connection: SerialConnection,
        command: Int,
        payload: ByteArray,
        responseTimeoutMs: Long = commandTimeoutMs
    ) {
        ensureNotAborted()
        val commandId = ++commandSequence
        serialDebugLog(
            "esp_command_send id=$commandId cmd=0x${command.toString(16)} payloadBytes=${payload.size} timeoutMs=$responseTimeoutMs pendingBytes=${readBuffer.size}"
        )
        connection.write(encodeSlip(buildRequest(command, payload)))
        val response = readFrame(connection, responseTimeoutMs, commandId, command)
        val direction = response.getOrNull(0)?.toInt()?.and(0xFF)
        val responseCommand = response.getOrNull(1)?.toInt()?.and(0xFF)
        if (direction != 0x01 || responseCommand != command) {
            serialDebugLog(
                "esp_command_failed id=$commandId cmd=0x${command.toString(16)} response=${response.toHexString()} direction=${direction?.toString(16).orEmpty()} responseCommand=${responseCommand?.toString(16).orEmpty()} pendingBytes=${readBuffer.size}"
            )
            throw FlashException(
                FlashErrorCode.CommandError,
                "ESP command 0x${command.toString(16)} failed"
            )
        }
        serialDebugLog(
            "esp_command_ok id=$commandId cmd=0x${command.toString(16)} responseCommand=0x${responseCommand?.toString(16).orEmpty()} elapsedStatus=ok"
        )
    }

    private suspend fun readFrame(
        connection: SerialConnection,
        timeoutMs: Long,
        commandId: Long,
        command: Int
    ): ByteArray {
        val frame = ArrayList<Byte>()
        var started = false
        var discardedBeforeStart = 0
        val startedAt = System.currentTimeMillis()
        serialDebugLog(
            "esp_frame_wait id=$commandId cmd=0x${command.toString(16)} timeoutMs=$timeoutMs bufferedBytes=${readBuffer.size}"
        )
        return try {
            withTimeout(timeoutMs) {
                while (true) {
                    ensureNotAborted()
                    val nextByte = takeNextSerialByte(connection, timeoutMs, commandId, command)
                    if (nextByte == null) {
                        continue
                    }
                    val value = nextByte.toInt() and 0xFF
                    if (!started) {
                        if (value == 0xC0) {
                            started = true
                            if (discardedBeforeStart > 0) {
                                serialDebugLog(
                                    "esp_frame_start id=$commandId cmd=0x${command.toString(16)} discardedBeforeStart=$discardedBeforeStart bufferedBytes=${readBuffer.size}"
                                )
                            }
                        } else {
                            discardedBeforeStart += 1
                        }
                        continue
                    }
                    if (value == 0xC0) {
                        if (frame.isNotEmpty()) {
                            val rawFrame = frame.toByteArray()
                            val decoded = decodeSlip(rawFrame)
                            val frameId = ++frameSequence
                            val direction = decoded.getOrNull(0)?.toInt()?.and(0xFF)
                            val responseCommand = decoded.getOrNull(1)?.toInt()?.and(0xFF)
                            if (direction != 0x01 || responseCommand != command) {
                                serialDebugLog(
                                    "esp_frame_skip frameId=$frameId id=$commandId expectedCmd=0x${command.toString(16)} gotDirection=${direction?.toString(16).orEmpty()} gotCmd=${responseCommand?.toString(16).orEmpty()} raw=${rawFrame.toHexString()} decoded=${decoded.toHexString()} bufferedBytes=${readBuffer.size}"
                                )
                                frame.clear()
                                started = false
                                discardedBeforeStart = 0
                                continue
                            }
                            serialDebugLog(
                                "esp_frame_done frameId=$frameId id=$commandId cmd=0x${command.toString(16)} elapsedMs=${System.currentTimeMillis() - startedAt} raw=${rawFrame.toHexString()} decoded=${decoded.toHexString()} bufferedBytes=${readBuffer.size}"
                            )
                            return@withTimeout decoded
                        } else {
                            started = false
                            discardedBeforeStart = 0
                        }
                    } else {
                        frame += nextByte
                    }
                }
                error("unreachable")
            }
            ?: throw FlashException(FlashErrorCode.Timeout, "timeout waiting for ESP response")
        } catch (error: FlashException) {
            throw error
        } catch (error: Throwable) {
            throw FlashException(FlashErrorCode.Timeout, "timeout waiting for ESP response", error)
        }
    }

    private suspend fun takeNextSerialByte(
        connection: SerialConnection,
        timeoutMs: Long,
        commandId: Long,
        command: Int
    ): Byte? {
        if (readBuffer.isNotEmpty()) {
            return readBuffer.removeFirst()
        }
        return when (val result = connection.read()) {
            SerialReadResult.Closed -> throw FlashException(FlashErrorCode.PortError, "serial port closed")
            SerialReadResult.Timeout -> null
            is SerialReadResult.Data -> {
                if (result.bytes.isNotEmpty()) {
                    result.bytes.forEach { byte ->
                        readBuffer += byte
                    }
                    serialDebugLog(
                        "esp_frame_rx_chunk id=$commandId cmd=0x${command.toString(16)} chunkBytes=${result.bytes.size} bufferedBytes=${readBuffer.size} hex=${result.bytes.toHexString()}"
                    )
                }
                if (readBuffer.isEmpty()) {
                    null
                } else {
                    readBuffer.removeFirst()
                }
            }
        }
    }

    private fun clearPendingBytes(reason: String) {
        if (readBuffer.isEmpty()) return
        val discarded = readBuffer.toByteArray()
        serialDebugLog(
            "esp_buffer_discard reason=$reason bytes=${discarded.size} hex=${discarded.toHexString()}"
        )
        readBuffer.clear()
    }

    private fun buildRequest(command: Int, payload: ByteArray): ByteArray {
        return byteArrayOf(
            0x00,
            command.toByte(),
            (payload.size and 0xFF).toByte(),
            ((payload.size shr 8) and 0xFF).toByte(),
            0x00,
            0x00,
            0x00,
            0x00
        ) + payload
    }

    private fun u32le(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 24) and 0xFF).toByte()
        )
    }

    private fun alignUp(size: Int, alignment: Int): Int {
        if (size == 0) return alignment
        val remainder = size % alignment
        return if (remainder == 0) size else size + (alignment - remainder)
    }

    private fun eraseTimeoutMs(sizeBytes: Int): Long {
        val timeout = sizeBytes.toLong() * 30_000L / 1_000_000L
        return timeout.coerceAtLeast(3_000L)
    }

    private fun decodeSlip(frame: ByteArray): ByteArray {
        val output = ArrayList<Byte>(frame.size)
        var index = 0
        while (index < frame.size) {
            val value = frame[index].toInt() and 0xFF
            if (value == 0xDB && index + 1 < frame.size) {
                index += 1
                output += when (frame[index].toInt() and 0xFF) {
                    0xDC -> 0xC0.toByte()
                    0xDD -> 0xDB.toByte()
                    else -> frame[index]
                }
            } else {
                output += frame[index]
            }
            index += 1
        }
        return output.toByteArray()
    }

    private fun encodeSlip(payload: ByteArray): ByteArray {
        val output = ArrayList<Byte>(payload.size + 2)
        output += 0xC0.toByte()
        payload.forEach { byte ->
            when (byte.toInt() and 0xFF) {
                0xC0 -> {
                    output += 0xDB.toByte()
                    output += 0xDC.toByte()
                }
                0xDB -> {
                    output += 0xDB.toByte()
                    output += 0xDD.toByte()
                }
                else -> output += byte
            }
        }
        output += 0xC0.toByte()
        return output.toByteArray()
    }

    private fun ArrayDeque<Byte>.toByteArray(): ByteArray {
        return ByteArray(size) { index -> elementAt(index) }
    }

    private fun ByteArray.toHexString(): String {
        return joinToString(" ") { byte -> "%02X".format(byte.toInt() and 0xFF) }
    }

    private fun ensureNotAborted() {
        if (aborted) {
            throw FlashException(FlashErrorCode.Aborted, "aborted")
        }
    }
}

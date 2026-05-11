package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EspFlashProgrammerTest {
    @Test
    fun `flash esp32 performs sync spi attach and baud change before segment writes`() = runTest {
        val connection = ScriptedEspSerialConnection()
        val programmer = EspFlashProgrammer()

        programmer.flash(
            connection = connection,
            assets = DownloadedFirmwareAssets(
                projectId = "esp-demo",
                chip = "esp32",
                family = "espressif",
                segments = listOf(
                    FirmwareSegmentAsset("Bootloader", 0x1000, byteArrayOf(0x01, 0x02)),
                    FirmwareSegmentAsset("Application", 0x10000, byteArrayOf(0x03, 0x04))
                )
            ),
            eraseMode = "segment",
            baudRate = 921600,
            emit = {}
        )

        assertTrue(connection.commands.contains(EspCommand.Sync))
        assertTrue(connection.commands.contains(EspCommand.SpiAttach))
        assertTrue(connection.commands.contains(EspCommand.ChangeBaudRate))
        assertTrue(connection.commands.contains(EspCommand.FlashBegin))
        assertTrue(connection.commands.contains(EspCommand.FlashData))
        assertTrue(connection.commands.contains(EspCommand.FlashEnd))
        assertTrue(connection.parameterUpdates.contains(115200))
        assertTrue(connection.parameterUpdates.contains(921600))
        assertEquals(
            listOf(
                false to false,
                false to true,
                true to true,
                true to false,
                false to false
            ),
            connection.controlLineStates
        )
    }

    @Test
    fun `flash esp8266 keeps default baud and skips esp32 spi attach path`() = runTest {
        val connection = ScriptedEspSerialConnection()
        val programmer = EspFlashProgrammer()

        programmer.flash(
            connection = connection,
            assets = DownloadedFirmwareAssets(
                projectId = "esp8266-demo",
                chip = "esp8266",
                family = "espressif",
                segments = listOf(
                    FirmwareSegmentAsset("Application", 0x0, byteArrayOf(0x01, 0x02, 0x03))
                )
            ),
            eraseMode = "segment",
            baudRate = 921600,
            emit = {}
        )

        assertTrue(connection.commands.contains(EspCommand.Sync))
        assertTrue(connection.commands.contains(EspCommand.FlashBegin))
        assertTrue(connection.commands.contains(EspCommand.FlashData))
        assertTrue(connection.commands.contains(EspCommand.FlashEnd))
        assertTrue(connection.commands.none { it == EspCommand.SpiAttach })
        assertTrue(connection.commands.none { it == EspCommand.ChangeBaudRate })
        assertEquals(listOf(115200), connection.parameterUpdates)
    }

    @Test
    fun `flash esp8266 discards trailing sync frame before flashbegin`() = runTest {
        val connection = ScriptedEspSerialConnection(injectTrailingSyncFrame = true)
        val programmer = EspFlashProgrammer(syncAttempts = 1, syncTimeoutMs = 50)

        programmer.flash(
            connection = connection,
            assets = DownloadedFirmwareAssets(
                projectId = "esp8266-demo",
                chip = "esp8266",
                family = "espressif",
                segments = listOf(
                    FirmwareSegmentAsset("Application", 0x0, byteArrayOf(0x01, 0x02, 0x03))
                )
            ),
            eraseMode = "segment",
            baudRate = 115200,
            emit = {}
        )

        assertEquals(
            listOf(EspCommand.Sync, EspCommand.FlashBegin),
            connection.commands.take(2)
        )
    }

    @Test
    fun `flash esp8266 retries classic boot profile after sync times out`() = runTest {
        val connection = ScriptedEspSerialConnection(syncCommandsBeforeResponse = 7)
        val programmer = EspFlashProgrammer(
            syncAttempts = 7,
            syncTimeoutMs = 50,
            bootStepDelayMs = 0,
            bootReleaseDelayMs = 0,
            postBootDelayMs = 0,
            postSyncSettleDelayMs = 0
        )

        programmer.flash(
            connection = connection,
            assets = DownloadedFirmwareAssets(
                projectId = "esp8266-demo",
                chip = "esp8266",
                family = "espressif",
                segments = listOf(
                    FirmwareSegmentAsset("Application", 0x0, byteArrayOf(0x01, 0x02, 0x03))
                )
            ),
            eraseMode = "segment",
            baudRate = 115200,
            emit = {}
        )

        assertEquals(8, connection.commands.count { it == EspCommand.Sync })
        assertEquals(
            listOf(
                false to false,
                false to false,
                true to false,
                true to false,
                false to false,
                false to false,
                false to false,
                true to false,
                true to false,
                false to false
            ),
            connection.controlLineStates.take(10)
        )
    }

    @Test
    fun `flash esp32s3 performs sync spi attach and segment writes`() = runTest {
        val connection = ScriptedEspSerialConnection()
        val programmer = EspFlashProgrammer()

        programmer.flash(
            connection = connection,
            assets = DownloadedFirmwareAssets(
                projectId = "esp32s3-demo",
                chip = "esp32s3",
                family = "espressif",
                segments = listOf(
                    FirmwareSegmentAsset("Application", 0x10000, byteArrayOf(0x01, 0x02, 0x03))
                )
            ),
            eraseMode = "segment",
            baudRate = 921600,
            emit = {}
        )

        assertTrue(connection.commands.contains(EspCommand.Sync))
        assertTrue(connection.commands.contains(EspCommand.FlashBegin))
        assertTrue(connection.commands.contains(EspCommand.FlashData))
        assertTrue(connection.commands.contains(EspCommand.FlashEnd))
        assertTrue(connection.commands.none { it == EspCommand.SpiAttach })
    }

    @Test
    fun `abort stops flash session`() = runTest {
        val connection = ScriptedEspSerialConnection(timeoutBeforeResponse = true)
        val programmer = EspFlashProgrammer(syncAttempts = 1, syncTimeoutMs = 50)

        programmer.abort()

        runCatching {
            programmer.flash(
                connection = connection,
                assets = DownloadedFirmwareAssets(
                    projectId = "esp-demo",
                    chip = "esp32",
                    family = "espressif",
                    segments = listOf(FirmwareSegmentAsset("Application", 0x10000, byteArrayOf(0x01)))
                ),
                eraseMode = "segment",
                baudRate = 115200,
                emit = {}
            )
        }.onSuccess {
            error("Expected flash to abort")
        }.onFailure { error ->
            assertTrue(error is FlashException)
            assertEquals(FlashErrorCode.Aborted, (error as FlashException).code)
        }
    }
}

private class ScriptedEspSerialConnection(
    private val timeoutBeforeResponse: Boolean = false,
    private val injectTrailingSyncFrame: Boolean = false,
    private val syncCommandsBeforeResponse: Int = 0
) : SerialConnection {
    private val reads = Channel<SerialReadResult>(Channel.UNLIMITED)
    private var trailingSyncInjected = false
    private var syncCommandsSeen = 0
    private var currentDtr = false
    private var currentRts = false

    val commands = mutableListOf<Int>()
    val parameterUpdates = mutableListOf<Int>()
    val controlLineStates = mutableListOf<Pair<Boolean, Boolean>>()

    override suspend fun read(): SerialReadResult {
        return reads.receiveCatching().getOrNull() ?: SerialReadResult.Closed
    }

    override suspend fun write(bytes: ByteArray) {
        val packet = decodeSlip(bytes)
        val command = packet[1].toInt() and 0xFF
        commands += command
        if (injectTrailingSyncFrame && !trailingSyncInjected && command == EspCommand.Sync) {
            trailingSyncInjected = true
            reads.trySend(
                SerialReadResult.Data(
                    successResponse(EspCommand.Sync) + successResponse(EspCommand.Sync)
                )
            )
        } else if (command == EspCommand.Sync) {
            syncCommandsSeen += 1
            if (!timeoutBeforeResponse && syncCommandsSeen > syncCommandsBeforeResponse) {
                reads.trySend(SerialReadResult.Data(successResponse(command)))
            }
        } else if (!timeoutBeforeResponse) {
            reads.trySend(SerialReadResult.Data(successResponse(command)))
        }
    }

    override suspend fun setParameters(baudRate: Int) {
        parameterUpdates += baudRate
    }

    override suspend fun setDataTerminalReady(dataTerminalReady: Boolean) {
        currentDtr = dataTerminalReady
        controlLineStates += currentDtr to currentRts
    }

    override suspend fun setRequestToSend(requestToSend: Boolean) {
        currentRts = requestToSend
        controlLineStates += currentDtr to currentRts
    }

    override suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) {
        currentDtr = dataTerminalReady
        currentRts = requestToSend
        controlLineStates += currentDtr to currentRts
    }

    override fun close() {
        reads.close()
    }

    private fun successResponse(command: Int): ByteArray {
        val payload = byteArrayOf(0x00, 0x00, 0x00, 0x00)
        val raw = byteArrayOf(
            0x01,
            command.toByte(),
            payload.size.toByte(),
            0x00,
            0x00,
            0x00,
            0x00,
            0x00
        ) + payload
        return encodeSlip(raw)
    }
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

private fun decodeSlip(frame: ByteArray): ByteArray {
    val decoded = ArrayList<Byte>(frame.size)
    var index = 1
    while (index < frame.lastIndex) {
        val byte = frame[index]
        if (byte == 0xDB.toByte()) {
            index += 1
            decoded += when (frame[index]) {
                0xDC.toByte() -> 0xC0.toByte()
                0xDD.toByte() -> 0xDB.toByte()
                else -> frame[index]
            }
        } else {
            decoded += byte
        }
        index += 1
    }
    return decoded.toByteArray()
}

package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Bl61xFlashProgrammerTest {
    @Test
    fun `flash performs BL616 ROM sequence and chunks writes`() = runTest {
        val connection = ScriptedFlashSerialConnection()
        val programmer = Bl61xFlashProgrammer(chunkSize = 2048, retryDelayMs = 0, commandDelayMs = 0)
        val events = mutableListOf<FlashEvent>()
        val assets = DownloadedFirmwareAssets(
            projectId = "webesp",
            chip = "bl616",
            segments = listOf(
                FirmwareSegmentAsset("Boot2", 0x000000, byteArrayOf(0x01, 0x02)),
                FirmwareSegmentAsset("Application", 0x010000, ByteArray(3000) { (it % 251).toByte() })
            ),
            flashPara = byteArrayOf(0x55, 0x66)
        )

        val result = programmer.flash(connection, assets, eraseMode = "segment", baudRate = 2_000_000) {
            events += it
        }

        assertEquals("bl616", result.chip)
        assertTrue(connection.controlLineUpdates.isNotEmpty())
        assertEquals(listOf(115200), connection.parameterUpdates.distinct())
        assertEquals(1, connection.frames.count { it.first() == 0x10.toByte() })
        assertEquals(1, connection.frames.count { it.first() == 0x3B.toByte() })
        assertEquals(2, connection.frames.count { it.first() == 0x30.toByte() })
        assertEquals(3, connection.frames.count { it.first() == 0x31.toByte() })
        assertTrue(events.filterIsInstance<FlashEvent.Progress>().any { it.phase == "connect" && it.percent == 100 })
        assertTrue(events.filterIsInstance<FlashEvent.Progress>().any { it.phase == "write" && it.percent == 100 })
        assertTrue(events.filterIsInstance<FlashEvent.Progress>().any { it.phase == "reset" && it.percent == 100 })
    }

    @Test
    fun `flash full erase sends whole chip range`() = runTest {
        val connection = ScriptedFlashSerialConnection()
        val programmer = Bl61xFlashProgrammer(chunkSize = 2048, retryDelayMs = 0, commandDelayMs = 0)
        val assets = DownloadedFirmwareAssets(
            projectId = "webesp",
            chip = "bl616",
            segments = listOf(FirmwareSegmentAsset("Application", 0x010000, byteArrayOf(0x01, 0x02))),
            flashPara = byteArrayOf(0x55)
        )

        programmer.flash(connection, assets, eraseMode = "full", baudRate = 115200) {}

        val eraseFrame = connection.frames.single { it.first() == 0x30.toByte() }
        val payload = eraseFrame.drop(4)
        assertEquals(listOf(0x00, 0x00, 0x00, 0x00, 0xFF, 0xFF, 0xFF, 0x00), payload.map { it.toInt() and 0xFF })
    }

    @Test
    fun `abort stops flashing with aborted error`() = runTest {
        val connection = ScriptedFlashSerialConnection()
        val programmer = Bl61xFlashProgrammer(chunkSize = 4, retryDelayMs = 0, commandDelayMs = 0)
        val assets = DownloadedFirmwareAssets(
            projectId = "webesp",
            chip = "bl616",
            segments = listOf(FirmwareSegmentAsset("Application", 0x010000, ByteArray(16) { 0x7F })),
            flashPara = byteArrayOf(0x55)
        )

        val failure = runCatching {
            programmer.flash(connection, assets, eraseMode = "segment", baudRate = 115200) { event ->
                if (event is FlashEvent.Progress && event.phase == "write" && event.percent > 0) {
                    programmer.abort()
                }
            }
        }.exceptionOrNull()

        assertTrue(failure is FlashException)
        assertEquals(FlashErrorCode.Aborted, (failure as FlashException).code)
        assertFalse(connection.closed)
    }
}

private class ScriptedFlashSerialConnection : SerialConnection {
    private val reads = Channel<SerialReadResult>(Channel.UNLIMITED)

    val frames = mutableListOf<List<Byte>>()
    val parameterUpdates = mutableListOf<Int>()
    val controlLineUpdates = mutableListOf<Pair<Boolean, Boolean>>()
    var closed = false
        private set

    override suspend fun read(): SerialReadResult = reads.receiveCatching().getOrNull() ?: SerialReadResult.Closed

    override suspend fun write(bytes: ByteArray) {
        frames += bytes.toList()
        when {
            bytes.all { it == 0x55.toByte() } -> reads.trySend(SerialReadResult.Data(byteArrayOf(0x4F, 0x4B)))
            bytes.first() == 0x10.toByte() -> reads.trySend(
                SerialReadResult.Data(response(
                    byteArrayOf(
                        0x00,
                        0x00,
                        0x18,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x00,
                        0x12,
                        0x34,
                        0x56
                    )
                ))
            )
            bytes.first() in listOf(0x23, 0x22, 0x3B, 0x30, 0x31).map(Int::toByte) -> reads.trySend(SerialReadResult.Data(byteArrayOf(0x4F, 0x4B)))
            bytes.first() == 0x21.toByte() -> Unit
            else -> error("Unexpected command 0x${bytes.first().toUByte().toString(16)}")
        }
    }

    override suspend fun setParameters(baudRate: Int) {
        parameterUpdates += baudRate
    }

    override suspend fun setControlLines(dataTerminalReady: Boolean, requestToSend: Boolean) {
        controlLineUpdates += dataTerminalReady to requestToSend
    }

    override fun close() {
        closed = true
        reads.close()
    }

    private fun response(payload: ByteArray): ByteArray {
        val length = payload.size
        return byteArrayOf(
            0x4F,
            0x4B,
            (length and 0xFF).toByte(),
            ((length shr 8) and 0xFF).toByte(),
            *payload
        )
    }
}

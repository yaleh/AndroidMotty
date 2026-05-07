package com.example.androidmotty.app

import com.example.androidmotty.app.flash.LocalFlashPackageException
import com.example.androidmotty.app.flash.LocalFlashPackageParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalFlashPackageParserTest {
    private val parser = LocalFlashPackageParser()

    @Test
    fun `parse accepts valid standard package zip`() {
        val parsed = parser.parse(
            packageName = "webesp-firmware.zip",
            bytes = buildPackageZip(
                firmwareJson = """
                    {
                      "chip": "bl616",
                      "name": "webesp",
                      "erase": "segment",
                      "baud_rate": 2000000,
                      "firmware": [
                        { "name": "Boot2", "file": "boot2.bin", "addr": "0x000000" },
                        { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                      ]
                    }
                """.trimIndent(),
                entries = mapOf(
                    "flash_para.bin" to byteArrayOf(0x11, 0x22),
                    "boot2.bin" to byteArrayOf(0x01, 0x02),
                    "app.bin" to byteArrayOf(0x03, 0x04)
                )
            )
        )

        assertEquals("webesp-firmware.zip", parsed.packageName)
        assertEquals("webesp", parsed.projectName)
        assertEquals("bl616", parsed.chip)
        assertEquals("bouffalo", parsed.family)
        assertEquals("segment", parsed.erase)
        assertEquals(2_000_000, parsed.baudRate)
        assertEquals(2, parsed.firmware.size)
        assertEquals("boot2.bin", parsed.firmware[0].file)
        assertEquals("0x000000", parsed.firmware[0].addr)
        assertEquals(2, parsed.assets.segments.size)
        assertEquals(0x000000, parsed.assets.segments[0].addr)
        assertEquals(0x010000, parsed.assets.segments[1].addr)
        assertArrayEquals(byteArrayOf(0x11, 0x22), parsed.assets.flashPara)
        assertArrayEquals(byteArrayOf(0x01, 0x02), parsed.assets.segments[0].bytes)
        assertArrayEquals(byteArrayOf(0x03, 0x04), parsed.assets.segments[1].bytes)
    }

    @Test
    fun `parse accepts esp32 package without flash para and preserves flash config`() {
        val parsed = parser.parse(
            packageName = "esp32-demo.zip",
            bytes = buildPackageZip(
                firmwareJson = """
                    {
                      "chip": "esp32",
                      "name": "esp32-demo",
                      "erase": "segment",
                      "baud_rate": 921600,
                      "flash_size": "4MB",
                      "flash_mode": "dio",
                      "flash_freq": "40m",
                      "firmware": [
                        { "name": "Bootloader", "file": "bootloader.bin", "addr": "0x001000" },
                        { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                      ]
                    }
                """.trimIndent(),
                entries = mapOf(
                    "bootloader.bin" to byteArrayOf(0x01, 0x02),
                    "app.bin" to byteArrayOf(0x03, 0x04)
                )
            )
        )

        assertEquals("esp32", parsed.chip)
        assertEquals("espressif", parsed.family)
        assertEquals(null, parsed.assets.flashPara)
        assertEquals("4MB", parsed.assets.flashConfig?.flashSize)
        assertEquals("dio", parsed.assets.flashConfig?.flashMode)
        assertEquals("40m", parsed.assets.flashConfig?.flashFreq)
    }

    @Test
    fun `parse accepts esp8266 package with explicit family and no flash para`() {
        val parsed = parser.parse(
            packageName = "esp8266-demo.zip",
            bytes = buildPackageZip(
                firmwareJson = """
                    {
                      "chip": "esp8266",
                      "family": "espressif",
                      "name": "esp8266-demo",
                      "firmware": [
                        { "name": "Application", "file": "app.bin", "addr": "0x000000" }
                      ]
                    }
                """.trimIndent(),
                entries = mapOf("app.bin" to byteArrayOf(0x01, 0x02))
            )
        )

        assertEquals("espressif", parsed.family)
        assertEquals(null, parsed.assets.flashPara)
    }

    @Test
    fun `parse rejects missing firmware json`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildZip(
                    mapOf(
                        "flash_para.bin" to byteArrayOf(0x11),
                        "app.bin" to byteArrayOf(0x01)
                    )
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Missing firmware.json", failure?.message)
    }

    @Test
    fun `parse rejects missing flash para`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildPackageZip(
                    firmwareJson = """
                        {
                          "chip": "bl616",
                          "name": "webesp",
                          "firmware": [
                            { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                          ]
                        }
                    """.trimIndent(),
                    entries = mapOf("app.bin" to byteArrayOf(0x01))
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Missing flash_para.bin", failure?.message)
    }

    @Test
    fun `parse rejects missing referenced firmware payload`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildPackageZip(
                    firmwareJson = """
                        {
                          "chip": "bl616",
                          "name": "webesp",
                          "firmware": [
                            { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                          ]
                        }
                    """.trimIndent(),
                    entries = mapOf("flash_para.bin" to byteArrayOf(0x11))
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Missing firmware payload: app.bin", failure?.message)
    }

    @Test
    fun `parse rejects invalid address`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildPackageZip(
                    firmwareJson = """
                        {
                          "chip": "bl616",
                          "name": "webesp",
                          "firmware": [
                            { "name": "Application", "file": "app.bin", "addr": "xyz" }
                          ]
                        }
                    """.trimIndent(),
                    entries = mapOf(
                        "flash_para.bin" to byteArrayOf(0x11),
                        "app.bin" to byteArrayOf(0x01)
                    )
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Invalid firmware address for app.bin: xyz", failure?.message)
    }

    @Test
    fun `parse rejects unsupported chip`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildPackageZip(
                    firmwareJson = """
                        {
                          "chip": "unknown",
                          "name": "webesp",
                          "firmware": [
                            { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                          ]
                        }
                    """.trimIndent(),
                    entries = mapOf(
                        "flash_para.bin" to byteArrayOf(0x11),
                        "app.bin" to byteArrayOf(0x01)
                    )
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Unsupported chip: unknown", failure?.message)
    }

    @Test
    fun `parse accepts esp32s3 package`() {
        val parsed = parser.parse(
            packageName = "esp32s3-demo.zip",
            bytes = buildPackageZip(
                firmwareJson = """
                    {
                      "chip": "esp32s3",
                      "name": "esp32s3-demo",
                      "erase": "segment",
                      "baud_rate": 921600,
                      "firmware": [
                        { "name": "Bootloader", "file": "bootloader.bin", "addr": "0x001000" },
                        { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                      ]
                    }
                """.trimIndent(),
                entries = mapOf(
                    "bootloader.bin" to byteArrayOf(0x01, 0x02),
                    "app.bin" to byteArrayOf(0x03, 0x04)
                )
            )
        )

        assertEquals("esp32s3", parsed.chip)
        assertEquals("espressif", parsed.family)
        assertEquals(null, parsed.assets.flashPara)
    }

    @Test
    fun `parse rejects esp32c3 chip`() {
        val failure = runCatching {
            parser.parse(
                packageName = "esp32c3-demo.zip",
                bytes = buildPackageZip(
                    firmwareJson = """
                        {
                          "chip": "esp32c3",
                          "name": "esp32c3-demo",
                          "firmware": [
                            { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                          ]
                        }
                    """.trimIndent(),
                    entries = mapOf("app.bin" to byteArrayOf(0x01, 0x02))
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Unsupported chip: esp32c3", failure?.message)
    }

    @Test
    fun `parse rejects zip path traversal`() {
        val failure = runCatching {
            parser.parse(
                packageName = "broken.zip",
                bytes = buildZip(
                    mapOf(
                        "firmware.json" to """
                            {
                              "chip": "bl616",
                              "name": "webesp",
                              "firmware": [
                                { "name": "Application", "file": "app.bin", "addr": "0x010000" }
                              ]
                            }
                        """.trimIndent().encodeToByteArray(),
                        "../flash_para.bin" to byteArrayOf(0x11),
                        "app.bin" to byteArrayOf(0x01)
                    )
                )
            )
        }.exceptionOrNull()

        assertTrue(failure is LocalFlashPackageException)
        assertEquals("Package entry must stay in zip root: ../flash_para.bin", failure?.message)
    }
}

private fun buildPackageZip(
    firmwareJson: String,
    entries: Map<String, ByteArray>
): ByteArray {
    return buildZip(mapOf("firmware.json" to firmwareJson.encodeToByteArray()) + entries)
}

private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        entries.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return output.toByteArray()
}

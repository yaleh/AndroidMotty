package com.example.androidmotty.data.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FirmwareArtifactDownloaderTest {
    @Test
    fun `download fetches firmware segments and flash para then stores them in cache`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://192.168.3.246:8765/firmware/webesp/boot2.bin" to byteArrayOf(0x01, 0x02),
                "http://192.168.3.246:8765/firmware/webesp/app.bin" to byteArrayOf(0x03, 0x04),
                "http://192.168.3.246:8765/sdk/flash_para/bl616" to byteArrayOf(0x05, 0x06)
            )
        )
        val cache = InMemoryBinaryAssetCache()
        val downloader = FirmwareArtifactDownloader(fetcher, cache)
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "bl616",
            erase = "segment",
            baudRate = 2_000_000,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(
                FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000"),
                FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000")
            )
        )

        val assets = downloader.download("http://192.168.3.246:8765", project)

        assertEquals(
            listOf(
                "http://192.168.3.246:8765/firmware/webesp/boot2.bin",
                "http://192.168.3.246:8765/firmware/webesp/app.bin",
                "http://192.168.3.246:8765/sdk/flash_para/bl616"
            ),
            fetcher.requests
        )
        assertEquals(2, assets.segments.size)
        assertEquals(0x000000, assets.segments[0].addr)
        assertEquals(0x010000, assets.segments[1].addr)
        assertArrayEquals(byteArrayOf(0x05, 0x06), assets.flashPara)
        assertArrayEquals(byteArrayOf(0x01, 0x02), cache.entries["firmware/webesp/boot2.bin"])
        assertArrayEquals(byteArrayOf(0x03, 0x04), cache.entries["firmware/webesp/app.bin"])
        assertArrayEquals(byteArrayOf(0x05, 0x06), cache.entries["sdk/flash_para/bl616"])
    }

    @Test
    fun `download never uses project package endpoint for flash execution assets`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://192.168.3.246:8765/firmware/webesp/app.bin" to byteArrayOf(0x03, 0x04),
                "http://192.168.3.246:8765/sdk/flash_para/bl616" to byteArrayOf(0x05, 0x06),
                "http://192.168.3.246:8765/api/projects/webesp/package" to byteArrayOf(0x50, 0x4B)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, InMemoryBinaryAssetCache())

        downloader.download(
            "http://192.168.3.246:8765",
            ProjectDto(
                id = "webesp",
                name = "webesp",
                chip = "bl616",
                erase = "segment",
                baudRate = 2_000_000,
                packageInfo = ProjectPackageDto(
                    available = true,
                    filename = "webesp-firmware.zip",
                    reason = ""
                ),
                firmware = listOf(FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000"))
            )
        )

        assertTrue(fetcher.requests.none { it.endsWith("/api/projects/webesp/package") })
        assertEquals(
            listOf(
                "http://192.168.3.246:8765/firmware/webesp/app.bin",
                "http://192.168.3.246:8765/sdk/flash_para/bl616"
            ),
            fetcher.requests
        )
    }

    @Test
    fun `download reuses cached assets before hitting network`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf("http://192.168.3.246:8765/sdk/flash_para/bl616" to byteArrayOf(0x09))
        )
        val cache = InMemoryBinaryAssetCache(
            mutableMapOf(
                "firmware/webesp/boot2.bin" to byteArrayOf(0x01),
                "firmware/webesp/app.bin" to byteArrayOf(0x02)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, cache)
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "bl616",
            erase = "segment",
            baudRate = 2_000_000,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(
                FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000"),
                FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000")
            )
        )

        val assets = downloader.download("http://192.168.3.246:8765", project)

        assertEquals(listOf("http://192.168.3.246:8765/sdk/flash_para/bl616"), fetcher.requests)
        assertArrayEquals(byteArrayOf(0x01), assets.segments[0].bytes)
        assertArrayEquals(byteArrayOf(0x02), assets.segments[1].bytes)
        assertArrayEquals(byteArrayOf(0x09), assets.flashPara)
    }

    @Test
    fun `download fails fast when flash para is unavailable`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf("http://192.168.3.246:8765/firmware/webesp/boot2.bin" to byteArrayOf(0x01)),
            setOf("http://192.168.3.246:8765/sdk/flash_para/bl616")
        )
        val downloader = FirmwareArtifactDownloader(fetcher, InMemoryBinaryAssetCache())
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "bl616",
            erase = "segment",
            baudRate = 2_000_000,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000"))
        )

        val failure = runCatching { downloader.download("http://192.168.3.246:8765", project) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals("Asset request failed: http://192.168.3.246:8765/sdk/flash_para/bl616", failure?.message)
    }

    @Test
    fun `file cache persists bytes on disk`() = runTest {
        val root = createTempDir(prefix = "firmware-cache-")
        try {
            val cache = FileBinaryAssetCache(root)

            cache.write("firmware/webesp/app.bin", byteArrayOf(0x11, 0x22))

            assertArrayEquals(
                byteArrayOf(0x11, 0x22),
                cache.read("firmware/webesp/app.bin")
            )
            assertTrue(File(root, "firmware/webesp/app.bin").isFile)
        } finally {
            root.deleteRecursively()
        }
    }
}

private class FakeBinaryAssetFetcher(
    private val responses: Map<String, ByteArray>,
    private val failures: Set<String> = emptySet()
) : BinaryAssetFetcher {
    val requests = mutableListOf<String>()

    override suspend fun fetch(url: String): ByteArray {
        requests += url
        if (url in failures) error("Asset request failed: $url")
        return responses.getValue(url)
    }
}

private class InMemoryBinaryAssetCache(
    val entries: MutableMap<String, ByteArray> = mutableMapOf()
) : BinaryAssetCache {
    override suspend fun read(key: String): ByteArray? = entries[key]

    override suspend fun write(key: String, bytes: ByteArray) {
        entries[key] = bytes
    }
}

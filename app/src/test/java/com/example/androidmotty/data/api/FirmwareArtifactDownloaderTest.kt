package com.example.androidmotty.data.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            family = "bouffalo",
            erase = "segment",
            baudRate = 2_000_000,
            revision = "rev-a",
            flashConfig = null,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(
                FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000", sha256 = "boot2-sha"),
                FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000", sha256 = "app-sha")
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
        assertEquals("bouffalo", assets.family)
        assertEquals(0x000000, assets.segments[0].addr)
        assertEquals(0x010000, assets.segments[1].addr)
        assertArrayEquals(byteArrayOf(0x05, 0x06), assets.flashPara)
        assertArrayEquals(
            byteArrayOf(0x01, 0x02),
            cache.entries["firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/boot2.bin/boot2-sha"]
        )
        assertArrayEquals(
            byteArrayOf(0x03, 0x04),
            cache.entries["firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/app.bin/app-sha"]
        )
        assertArrayEquals(
            byteArrayOf(0x05, 0x06),
            cache.entries["sdk/flash_para/${serverCacheToken("http://192.168.3.246:8765")}/bl616"]
        )
    }

    @Test
    fun `download prefers download_file when present`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://192.168.3.246:8765/firmware/webesp/esp32-generic/webesp.ino.bin" to byteArrayOf(0x11, 0x22)
            )
        )
        val cache = InMemoryBinaryAssetCache()
        val downloader = FirmwareArtifactDownloader(fetcher, cache)
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "esp32",
            family = "espressif",
            erase = "segment",
            baudRate = 115_200,
            revision = "rev-a",
            flashConfig = null,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(
                FirmwareDto(
                    name = "Application",
                    file = "webesp.ino.bin",
                    downloadFile = "esp32-generic/webesp.ino.bin",
                    addr = "0x10000",
                    sha256 = "app-sha"
                )
            )
        )

        val assets = downloader.download("http://192.168.3.246:8765", project)

        assertEquals(
            listOf("http://192.168.3.246:8765/firmware/webesp/esp32-generic/webesp.ino.bin"),
            fetcher.requests
        )
        assertArrayEquals(
            byteArrayOf(0x11, 0x22),
            cache.entries["firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/esp32-generic/webesp.ino.bin/app-sha"]
        )
        assertEquals("Application", assets.segments.single().name)
        assertEquals(0x10000, assets.segments.single().addr)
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
                family = "bouffalo",
                erase = "segment",
                baudRate = 2_000_000,
                revision = "rev-a",
                flashConfig = null,
                packageInfo = ProjectPackageDto(
                    available = true,
                    filename = "webesp-firmware.zip",
                    reason = ""
                ),
                firmware = listOf(FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000", sha256 = "app-sha"))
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
    fun `cached source preserves download_file when adapting project summaries`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf("http://192.168.3.246:8765/firmware/webesp/esp32-generic/webesp.ino.bin" to byteArrayOf(0x31))
        )
        val downloader = FirmwareArtifactDownloader(fetcher, InMemoryBinaryAssetCache())
        val source = CachedFirmwareArtifactSource(downloader)

        val assets = source.download(
            "http://192.168.3.246:8765",
            com.example.androidmotty.feature.projects.ProjectSummary(
                id = "webesp",
                name = "webesp",
                chip = "esp32",
                family = "espressif",
                erase = "segment",
                baudRate = 115_200,
                revision = "rev-a",
                flashConfig = null,
                packageInfo = com.example.androidmotty.feature.projects.ProjectPackageSummary(
                    available = true,
                    filename = "webesp-firmware.zip",
                    reason = ""
                ),
                isFlashReady = true,
                firmware = listOf(
                    com.example.androidmotty.feature.projects.ProjectFirmwareSummary(
                        name = "Application",
                        file = "webesp.ino.bin",
                        downloadFile = "esp32-generic/webesp.ino.bin",
                        addr = "0x10000",
                        sizeBytes = null,
                        modifiedAt = null,
                        sha256 = "app-sha"
                    )
                ),
                firmwareCount = 1
            )
        )

        assertEquals(1, assets.segments.size)
        assertEquals("Application", assets.segments.single().name)
        assertEquals(0x10000, assets.segments.single().addr)
        assertEquals(
            listOf("http://192.168.3.246:8765/firmware/webesp/esp32-generic/webesp.ino.bin"),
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
                "firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/boot2.bin/boot2-sha" to byteArrayOf(0x01),
                "firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/app.bin/app-sha" to byteArrayOf(0x02)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, cache)
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "bl616",
            family = "bouffalo",
            erase = "segment",
            baudRate = 2_000_000,
            revision = "rev-a",
            flashConfig = null,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(
                FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000", sha256 = "boot2-sha"),
                FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000", sha256 = "app-sha")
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
            family = "bouffalo",
            erase = "segment",
            baudRate = 2_000_000,
            revision = "rev-a",
            flashConfig = null,
            packageInfo = ProjectPackageDto(
                available = true,
                filename = "webesp-firmware.zip",
                reason = ""
            ),
            firmware = listOf(FirmwareDto(name = "Boot2", file = "boot2.bin", addr = "0x000000", sha256 = "boot2-sha"))
        )

        val failure = runCatching { downloader.download("http://192.168.3.246:8765", project) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals("Asset request failed: http://192.168.3.246:8765/sdk/flash_para/bl616", failure?.message)
    }

    @Test
    fun `download does not reuse firmware cache across different base urls`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://alpha.example:8765/firmware/webesp/app.bin" to byteArrayOf(0x0A),
                "http://alpha.example:8765/sdk/flash_para/bl616" to byteArrayOf(0x1A),
                "http://beta.example:8765/firmware/webesp/app.bin" to byteArrayOf(0x0B),
                "http://beta.example:8765/sdk/flash_para/bl616" to byteArrayOf(0x1B)
            )
        )
        val cache = InMemoryBinaryAssetCache()
        val downloader = FirmwareArtifactDownloader(fetcher, cache)
        val project = ProjectDto(
            id = "webesp",
            name = "webesp",
            chip = "bl616",
            family = "bouffalo",
            erase = "segment",
            baudRate = 2_000_000,
            revision = "rev-a",
            flashConfig = null,
            packageInfo = ProjectPackageDto(available = true, filename = "webesp-firmware.zip", reason = ""),
            firmware = listOf(FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000", sha256 = "app-sha"))
        )

        val alphaAssets = downloader.download("http://alpha.example:8765", project)
        val betaAssets = downloader.download("http://beta.example:8765", project)

        assertArrayEquals(byteArrayOf(0x0A), alphaAssets.segments.single().bytes)
        assertArrayEquals(byteArrayOf(0x0B), betaAssets.segments.single().bytes)
        assertEquals(
            listOf(
                "http://alpha.example:8765/firmware/webesp/app.bin",
                "http://alpha.example:8765/sdk/flash_para/bl616",
                "http://beta.example:8765/firmware/webesp/app.bin",
                "http://beta.example:8765/sdk/flash_para/bl616"
            ),
            fetcher.requests
        )
    }

    @Test
    fun `download refreshes firmware bytes when sha256 changes for same file`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://192.168.3.246:8765/firmware/webesp/app.bin" to byteArrayOf(0x55),
                "http://192.168.3.246:8765/sdk/flash_para/bl616" to byteArrayOf(0x09)
            )
        )
        val cache = InMemoryBinaryAssetCache(
            mutableMapOf(
                "firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/app.bin/old-sha" to byteArrayOf(0x22),
                "sdk/flash_para/${serverCacheToken("http://192.168.3.246:8765")}/bl616" to byteArrayOf(0x09)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, cache)

        val assets = downloader.download(
            "http://192.168.3.246:8765",
            ProjectDto(
                id = "webesp",
                name = "webesp",
                chip = "bl616",
                family = "bouffalo",
                erase = "segment",
                baudRate = 2_000_000,
                revision = "rev-a",
                flashConfig = null,
                packageInfo = ProjectPackageDto(available = true, filename = "webesp-firmware.zip", reason = ""),
                firmware = listOf(FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000", sha256 = "new-sha"))
            )
        )

        assertEquals(listOf("http://192.168.3.246:8765/firmware/webesp/app.bin"), fetcher.requests)
        assertArrayEquals(byteArrayOf(0x55), assets.segments.single().bytes)
        assertArrayEquals(
            byteArrayOf(0x55),
            cache.entries["firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/app.bin/new-sha"]
        )
        assertFalse(cache.entries.containsKey("firmware/webesp/app.bin"))
    }

    @Test
    fun `download falls back to project revision when sha256 is absent`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf("http://192.168.3.246:8765/sdk/flash_para/bl616" to byteArrayOf(0x09))
        )
        val cache = InMemoryBinaryAssetCache(
            mutableMapOf(
                "firmware/${serverCacheToken("http://192.168.3.246:8765")}/webesp/app.bin/rev-a" to byteArrayOf(0x22)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, cache)

        val assets = downloader.download(
            "http://192.168.3.246:8765",
            ProjectDto(
                id = "webesp",
                name = "webesp",
                chip = "bl616",
                family = "bouffalo",
                erase = "segment",
                baudRate = 2_000_000,
                revision = "rev-a",
                flashConfig = null,
                packageInfo = ProjectPackageDto(available = true, filename = "webesp-firmware.zip", reason = ""),
                firmware = listOf(FirmwareDto(name = "Application", file = "app.bin", addr = "0x010000"))
            )
        )

        assertEquals(listOf("http://192.168.3.246:8765/sdk/flash_para/bl616"), fetcher.requests)
        assertArrayEquals(byteArrayOf(0x22), assets.segments.single().bytes)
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

    @Test
    fun `download skips flash para for esp projects and preserves flash config`() = runTest {
        val fetcher = FakeBinaryAssetFetcher(
            mapOf(
                "http://192.168.3.246:8765/firmware/esp-demo/bootloader.bin" to byteArrayOf(0x01, 0x02),
                "http://192.168.3.246:8765/firmware/esp-demo/app.bin" to byteArrayOf(0x03, 0x04)
            )
        )
        val downloader = FirmwareArtifactDownloader(fetcher, InMemoryBinaryAssetCache())

        val assets = downloader.download(
            "http://192.168.3.246:8765",
            ProjectDto(
                id = "esp-demo",
                name = "esp-demo",
                chip = "esp32",
                family = "espressif",
                erase = "segment",
                baudRate = 115_200,
                revision = "rev-esp",
                flashConfig = FlashConfigDto(
                    flashSize = "4MB",
                    flashMode = "dio",
                    flashFreq = "40m"
                ),
                packageInfo = ProjectPackageDto(available = true, filename = "esp-demo-firmware.zip", reason = ""),
                firmware = listOf(
                    FirmwareDto(name = "Bootloader", file = "bootloader.bin", addr = "0x1000"),
                    FirmwareDto(name = "Application", file = "app.bin", addr = "0x10000")
                )
            )
        )

        assertEquals(
            listOf(
                "http://192.168.3.246:8765/firmware/esp-demo/bootloader.bin",
                "http://192.168.3.246:8765/firmware/esp-demo/app.bin"
            ),
            fetcher.requests
        )
        assertEquals("espressif", assets.family)
        assertEquals(null, assets.flashPara)
        assertEquals("4MB", assets.flashConfig?.flashSize)
        assertEquals("dio", assets.flashConfig?.flashMode)
        assertEquals("40m", assets.flashConfig?.flashFreq)
        assertTrue(fetcher.requests.none { it.contains("/sdk/flash_para/") })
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

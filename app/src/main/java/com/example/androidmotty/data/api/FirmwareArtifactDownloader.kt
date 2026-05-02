package com.example.androidmotty.data.api

import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.usb.FirmwareArtifactSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

data class FirmwareSegmentAsset(
    val name: String,
    val addr: Int,
    val bytes: ByteArray
)

data class DownloadedFirmwareAssets(
    val projectId: String,
    val chip: String,
    val family: String? = null,
    val segments: List<FirmwareSegmentAsset>,
    val flashPara: ByteArray? = null,
    val flashConfig: FlashExecutionConfig? = null
)

interface BinaryAssetFetcher {
    suspend fun fetch(url: String): ByteArray
}

interface BinaryAssetCache {
    suspend fun read(key: String): ByteArray?

    suspend fun write(key: String, bytes: ByteArray)
}

class FirmwareArtifactDownloader(
    private val fetcher: BinaryAssetFetcher,
    private val cache: BinaryAssetCache
) {
    suspend fun download(baseUrl: String, project: ProjectDto): DownloadedFirmwareAssets {
        val normalizedBaseUrl = baseUrl.trimEnd('/')
        val serverToken = serverCacheToken(normalizedBaseUrl)
        val family = project.family ?: inferFlashFamily(project.chip)
        val segments = project.firmware.map { firmware ->
            val downloadPath = firmware.downloadPath()
            val cacheKey = firmwareCacheKey(serverToken, project, firmware)
            val assetPath = "firmware/${project.id}/$downloadPath"
            val bytes = cache.read(cacheKey) ?: fetcher.fetch("$normalizedBaseUrl/$assetPath").also {
                cache.write(cacheKey, it)
            }
            val addr = requireNotNull(firmware.addr) {
                "Firmware address missing for ${project.id}/${firmware.file}"
            }
            FirmwareSegmentAsset(
                name = firmware.name,
                addr = addr.removePrefix("0x").toInt(radix = 16),
                bytes = bytes
            )
        }

        val flashPara = if (family == "bouffalo") {
            val flashParaCacheKey = flashParaCacheKey(serverToken, project.chip)
            val flashParaPath = "sdk/flash_para/${project.chip}"
            cache.read(flashParaCacheKey) ?: fetcher.fetch("$normalizedBaseUrl/$flashParaPath").also {
                cache.write(flashParaCacheKey, it)
            }
        } else {
            null
        }

        return DownloadedFirmwareAssets(
            projectId = project.id,
            chip = project.chip,
            family = family,
            segments = segments,
            flashPara = flashPara,
            flashConfig = project.flashConfig?.let { config ->
                FlashExecutionConfig(
                    flashSize = config.flashSize,
                    flashMode = config.flashMode,
                    flashFreq = config.flashFreq
                )
            }
        )
    }
}

internal fun serverCacheToken(baseUrl: String): String {
    val normalizedBaseUrl = baseUrl.trimEnd('/')
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(normalizedBaseUrl.encodeToByteArray())
    return digest.joinToString("") { byte ->
        "%02x".format(byte)
    }
}

internal fun firmwareCacheKey(serverToken: String, project: ProjectDto, firmware: FirmwareDto): String {
    val identity = firmware.sha256 ?: project.revision ?: "unversioned"
    return "firmware/$serverToken/${project.id}/${firmware.downloadPath()}/$identity"
}

private fun FirmwareDto.downloadPath(): String = downloadFile ?: file

internal fun flashParaCacheKey(serverToken: String, chip: String): String {
    return "sdk/flash_para/$serverToken/$chip"
}

class CachedFirmwareArtifactSource(
    private val downloader: FirmwareArtifactDownloader
) : FirmwareArtifactSource {
    override suspend fun download(baseUrl: String, project: ProjectSummary): DownloadedFirmwareAssets {
        val dto = ProjectDto(
            id = project.id,
            name = project.name,
            chip = project.chip,
            family = project.family,
            erase = project.erase,
            baudRate = project.baudRate,
            revision = project.revision,
            flashConfig = project.flashConfig?.let { config ->
                FlashConfigDto(
                    flashSize = config.flashSize,
                    flashMode = config.flashMode,
                    flashFreq = config.flashFreq
                )
            },
            packageInfo = ProjectPackageDto(
                available = project.packageInfo.available,
                filename = project.packageInfo.filename,
                reason = project.packageInfo.reason
            ),
            firmware = project.firmware.map { firmware ->
                FirmwareDto(
                    name = firmware.name,
                    file = firmware.file,
                    downloadFile = firmware.downloadFile,
                    addr = firmware.addr,
                    sizeBytes = firmware.sizeBytes,
                    modifiedAt = firmware.modifiedAt,
                    sha256 = firmware.sha256
                )
            }
        )
        return downloader.download(baseUrl, dto)
    }
}

class OkHttpBinaryAssetFetcher(
    private val client: OkHttpClient
) : BinaryAssetFetcher {
    override suspend fun fetch(url: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Asset request failed: $url" }
            requireNotNull(response.body?.bytes()) { "Empty asset response: $url" }
        }
    }
}

class FileBinaryAssetCache(
    private val rootDir: File
) : BinaryAssetCache {
    override suspend fun read(key: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = rootDir.resolve(key)
        if (file.isFile) file.readBytes() else null
    }

    override suspend fun write(key: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val file = rootDir.resolve(key)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }
}

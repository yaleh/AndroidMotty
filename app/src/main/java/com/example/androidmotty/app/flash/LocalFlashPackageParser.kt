package com.example.androidmotty.app.flash

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.data.api.FlashExecutionConfig
import com.example.androidmotty.data.api.FirmwareSegmentAsset
import com.example.androidmotty.data.api.inferFlashFamily
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class LocalFlashPackageParser(
    private val maxEntries: Int = 64,
    private val maxEntryBytes: Int = 32 * 1024 * 1024,
    private val maxTotalBytes: Int = 64 * 1024 * 1024
) {
    fun parse(packageName: String, bytes: ByteArray): LocalFlashPackage {
        val entries = readZipEntries(bytes)
        val firmwareJsonBytes = entries["firmware.json"] ?: throw LocalFlashPackageException("Missing firmware.json")
        val firmwareJson = runCatching {
            JSONObject(firmwareJsonBytes.decodeToString())
        }.getOrElse {
            throw LocalFlashPackageException("Invalid firmware.json")
        }

        val chip = firmwareJson.optString("chip").trim().ifBlank {
            throw LocalFlashPackageException("Missing chip in firmware.json")
        }.also { validateChip(it) }
        val family = firmwareJson.optString("family").trim().ifBlank {
            inferFlashFamily(chip)
        } ?: throw LocalFlashPackageException("Unsupported chip: $chip")
        val flashPara = if (family == "bouffalo") {
            entries["flash_para.bin"]?.takeIf { it.isNotEmpty() }
                ?: throw LocalFlashPackageException("Missing flash_para.bin")
        } else {
            null
        }
        val projectName = firmwareJson.optString("name").trim().ifBlank {
            packageName.substringBeforeLast('.')
        }
        val erase = firmwareJson.optString("erase").trim().ifBlank { "segment" }.also { validateErase(it) }
        val baudRate = if (firmwareJson.has("baud_rate")) firmwareJson.optInt("baud_rate") else 2_000_000
        if (baudRate <= 0) {
            throw LocalFlashPackageException("baud_rate must be positive")
        }

        val firmwareArray = firmwareJson.optJSONArray("firmware")
            ?: throw LocalFlashPackageException("Missing firmware array")
        if (firmwareArray.length() == 0) {
            throw LocalFlashPackageException("Firmware array is empty")
        }

        val seenFiles = linkedSetOf<String>()
        val firmware = mutableListOf<ProjectFirmwareSummary>()
        val segments = mutableListOf<FirmwareSegmentAsset>()
        for (index in 0 until firmwareArray.length()) {
            val item = firmwareArray.optJSONObject(index)
                ?: throw LocalFlashPackageException("Invalid firmware entry at index $index")
            val name = item.optString("name").trim().ifBlank {
                throw LocalFlashPackageException("Firmware name is missing at index $index")
            }
            val file = item.optString("file").trim().ifBlank {
                throw LocalFlashPackageException("Firmware file is missing at index $index")
            }
            if (file.contains('/') || file.contains('\\')) {
                throw LocalFlashPackageException("Firmware file must be in zip root: $file")
            }
            if (!seenFiles.add(file)) {
                throw LocalFlashPackageException("Duplicate firmware file: $file")
            }
            if (item.isNull("addr")) {
                throw LocalFlashPackageException("Firmware address missing for $file")
            }
            val addr = item.optString("addr").trim().ifBlank {
                throw LocalFlashPackageException("Firmware address missing for $file")
            }
            val address = parseAddress(addr, file)
            val fileBytes = entries[file]?.takeIf { it.isNotEmpty() }
                ?: throw LocalFlashPackageException("Missing firmware payload: $file")
            firmware += ProjectFirmwareSummary(
                name = name,
                file = file,
                addr = addr
            )
            segments += FirmwareSegmentAsset(
                name = name,
                addr = address,
                bytes = fileBytes
            )
        }

        val flashConfig = FlashExecutionConfig(
            flashSize = firmwareJson.optString("flash_size").trim().ifBlank { null },
            flashMode = firmwareJson.optString("flash_mode").trim().ifBlank { null },
            flashFreq = firmwareJson.optString("flash_freq").trim().ifBlank { null }
        ).takeIf {
            it.flashSize != null || it.flashMode != null || it.flashFreq != null
        }

        return LocalFlashPackage(
            packageName = packageName,
            projectName = projectName,
            chip = chip,
            family = family,
            erase = erase,
            baudRate = baudRate,
            firmware = firmware,
            assets = DownloadedFirmwareAssets(
                projectId = projectName,
                chip = chip,
                family = family,
                segments = segments,
                flashPara = flashPara,
                flashConfig = flashConfig
            )
        )
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entries.size >= maxEntries) {
                    throw LocalFlashPackageException("Package contains too many entries")
                }
                val name = entry.name ?: throw LocalFlashPackageException("Package entry name is missing")
                if (entry.isDirectory) {
                    throw LocalFlashPackageException("Directories are not allowed in package: $name")
                }
                if (name.contains('/') || name.contains('\\') || name.contains("..")) {
                    throw LocalFlashPackageException("Package entry must stay in zip root: $name")
                }
                val entryBytes = readEntryBytes(zip, name)
                totalBytes += entryBytes.size
                if (totalBytes > maxTotalBytes) {
                    throw LocalFlashPackageException("Package exceeds size limit")
                }
                entries[name] = entryBytes
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun readEntryBytes(zip: ZipInputStream, name: String): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = zip.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            if (output.size() > maxEntryBytes) {
                throw LocalFlashPackageException("Package entry exceeds size limit: $name")
            }
        }
        return output.toByteArray()
    }

    private fun validateChip(chip: String) {
        if (chip != "bl616" && chip != "bl618" && chip != "esp32" && chip != "esp8266" && chip != "esp32s3") {
            throw LocalFlashPackageException("Unsupported chip: $chip")
        }
    }

    private fun validateErase(erase: String) {
        if (erase != "segment" && erase != "full") {
            throw LocalFlashPackageException("Unsupported erase mode: $erase")
        }
    }

    private fun parseAddress(addr: String, file: String): Int {
        val normalized = addr.removePrefix("0x").removePrefix("0X")
        return normalized.toIntOrNull(16)
            ?: throw LocalFlashPackageException("Invalid firmware address for $file: $addr")
    }
}

class LocalFlashPackageException(message: String) : IllegalArgumentException(message)

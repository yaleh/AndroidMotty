package com.example.androidmotty.usb

import com.example.androidmotty.data.api.DownloadedFirmwareAssets
import com.example.androidmotty.feature.projects.ProjectSummary

data class FlashProgress(
    val phase: String,
    val percent: Int,
    val detail: String? = null
)

data class FlashResult(
    val chip: String,
    val flashId: String?,
    val sha256Match: Boolean?,
    val elapsedMs: Long
)

enum class FlashErrorCode {
    SyncFailed,
    CommandError,
    Timeout,
    PortError,
    Aborted
}

class FlashException(
    val code: FlashErrorCode,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

sealed interface FlashEvent {
    data class Log(val line: String) : FlashEvent

    data class Progress(
        val phase: String,
        val percent: Int,
        val detail: String? = null
    ) : FlashEvent
}

interface FlashProgrammer {
    suspend fun flash(
        connection: SerialConnection,
        assets: DownloadedFirmwareAssets,
        eraseMode: String,
        baudRate: Int,
        emit: (FlashEvent) -> Unit
    ): FlashResult

    fun abort()
}

interface FlashProgrammerFactory {
    fun create(family: String?, chip: String): FlashProgrammer
}

interface FirmwareArtifactSource {
    suspend fun download(baseUrl: String, project: ProjectSummary): DownloadedFirmwareAssets
}

class FixedFlashProgrammerFactory(
    private val programmer: FlashProgrammer
) : FlashProgrammerFactory {
    override fun create(family: String?, chip: String): FlashProgrammer = programmer
}

class FamilyAwareFlashProgrammerFactory(
    private val bouffaloProgrammer: FlashProgrammer,
    private val espressifProgrammer: FlashProgrammer
) : FlashProgrammerFactory {
    override fun create(family: String?, chip: String): FlashProgrammer {
        return when {
            family == "bouffalo" && (chip == "bl616" || chip == "bl618") -> bouffaloProgrammer
            family == "espressif" && (chip == "esp32" || chip == "esp8266" || chip == "esp32s3") -> espressifProgrammer
            else -> error("Unsupported flash target: family=$family chip=$chip")
        }
    }
}

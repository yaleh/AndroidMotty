package com.example.androidmotty.feature.projects

import com.example.androidmotty.data.api.isSupportedFlashTarget
import com.example.androidmotty.data.api.MottyApi

class ProjectRepository(
    private val api: MottyApi
) : ProjectDataSource {
    override suspend fun fetchProjects(baseUrl: String): List<ProjectSummary> {
        return api.getProjects(baseUrl).map { dto ->
            val normalizedFamily = dto.family ?: com.example.androidmotty.data.api.inferFlashFamily(dto.chip)
            ProjectSummary(
                id = dto.id,
                name = dto.name,
                chip = dto.chip,
                family = normalizedFamily,
                erase = dto.erase,
                baudRate = dto.baudRate,
                revision = dto.revision,
                flashConfig = dto.flashConfig?.let { config ->
                    ProjectFlashConfigSummary(
                        flashSize = config.flashSize,
                        flashMode = config.flashMode,
                        flashFreq = config.flashFreq
                    )
                },
                packageInfo = ProjectPackageSummary(
                    available = dto.packageInfo.available,
                    filename = dto.packageInfo.filename,
                    reason = dto.packageInfo.reason
                ),
                isFlashReady = isSupportedFlashTarget(normalizedFamily, dto.chip) &&
                    dto.firmware.isNotEmpty() &&
                    dto.firmware.all { it.addr != null },
                firmware = dto.firmware.map { firmware ->
                    ProjectFirmwareSummary(
                        name = firmware.name,
                        file = firmware.file,
                        downloadFile = firmware.downloadFile,
                        addr = firmware.addr,
                        sizeBytes = firmware.sizeBytes,
                        modifiedAt = firmware.modifiedAt,
                        sha256 = firmware.sha256
                    )
                },
                firmwareCount = dto.firmware.size
            )
        }
    }
}

package com.example.androidmotty.feature.projects

import com.example.androidmotty.data.api.MottyApi

class ProjectRepository(
    private val api: MottyApi
) : ProjectDataSource {
    override suspend fun fetchProjects(baseUrl: String): List<ProjectSummary> {
        return api.getProjects(baseUrl).map { dto ->
            ProjectSummary(
                id = dto.id,
                name = dto.name,
                chip = dto.chip,
                erase = dto.erase,
                baudRate = dto.baudRate,
                revision = dto.revision,
                packageInfo = ProjectPackageSummary(
                    available = dto.packageInfo.available,
                    filename = dto.packageInfo.filename,
                    reason = dto.packageInfo.reason
                ),
                isFlashReady = dto.chip != "unknown" && dto.firmware.isNotEmpty() && dto.firmware.all { it.addr != null },
                firmware = dto.firmware.map { firmware ->
                    ProjectFirmwareSummary(
                        name = firmware.name,
                        file = firmware.file,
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

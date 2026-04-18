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
                firmware = dto.firmware.map { firmware ->
                    ProjectFirmwareSummary(
                        name = firmware.name,
                        file = firmware.file,
                        addr = firmware.addr
                    )
                },
                firmwareCount = dto.firmware.size
            )
        }
    }
}

package com.example.androidmotty.feature.projects

import com.example.androidmotty.data.api.FirmwareDto
import com.example.androidmotty.data.api.MottyApi
import com.example.androidmotty.data.api.ProjectDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectRepositoryTest {
    @Test
    fun `fetchProjects maps dto into ui model`() = runTest {
        val repository = ProjectRepository(
            api = object : MottyApi {
                override suspend fun getProjects(baseUrl: String): List<ProjectDto> {
                    return listOf(
                        ProjectDto(
                            id = "webesp",
                            name = "WebESP",
                            chip = "bl616",
                            erase = "segment",
                            baudRate = 2_000_000,
                            firmware = listOf(
                                FirmwareDto(
                                    name = "Application",
                                    file = "webesp_bl616.bin",
                                    addr = "0x010000"
                                )
                            )
                        )
                    )
                }
            }
        )

        val projects = repository.fetchProjects("http://transformer.jx.lrfz.com:8765")

        assertEquals(
            ProjectSummary(
                id = "webesp",
                name = "WebESP",
                chip = "bl616",
                erase = "segment",
                baudRate = 2_000_000,
                firmware = listOf(
                    ProjectFirmwareSummary(
                        name = "Application",
                        file = "webesp_bl616.bin",
                        addr = "0x010000"
                    )
                ),
                firmwareCount = 1
            ),
            projects.single()
        )
    }
}

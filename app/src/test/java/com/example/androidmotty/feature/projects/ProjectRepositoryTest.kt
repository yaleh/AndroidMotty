package com.example.androidmotty.feature.projects

import com.example.androidmotty.data.api.FirmwareDto
import com.example.androidmotty.data.api.MottyApi
import com.example.androidmotty.data.api.ProjectDto
import com.example.androidmotty.data.api.ProjectPackageDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                            packageInfo = ProjectPackageDto(
                                available = true,
                                filename = "webesp-firmware.zip",
                                reason = ""
                            ),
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
                packageInfo = ProjectPackageSummary(
                    available = true,
                    filename = "webesp-firmware.zip",
                    reason = ""
                ),
                isFlashReady = true,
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

    @Test
    fun `fetchProjects marks fallback project as not flash ready`() = runTest {
        val repository = ProjectRepository(
            api = object : MottyApi {
                override suspend fun getProjects(baseUrl: String): List<ProjectDto> {
                    return listOf(
                        ProjectDto(
                            id = "fallback-demo",
                            name = "Fallback Demo",
                            chip = "unknown",
                            erase = "segment",
                            baudRate = 2_000_000,
                            packageInfo = ProjectPackageDto(
                                available = false,
                                filename = "fallback-demo-firmware.zip",
                                reason = "firmware.json missing"
                            ),
                            firmware = listOf(
                                FirmwareDto(
                                    name = "Application",
                                    file = "fallback.bin",
                                    addr = null
                                )
                            )
                        )
                    )
                }
            }
        )

        val project = repository.fetchProjects("http://transformer.jx.lrfz.com:8765").single()

        assertFalse(project.isFlashReady)
        assertFalse(project.packageInfo.available)
        assertEquals("firmware.json missing", project.packageInfo.reason)
        assertEquals(null, project.firmware.single().addr)
    }
}

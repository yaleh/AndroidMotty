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
                            revision = "rev-a",
                            packageInfo = ProjectPackageDto(
                                available = true,
                                filename = "webesp-firmware.zip",
                                reason = ""
                            ),
                            firmware = listOf(
                                FirmwareDto(
                                    name = "Application",
                                    file = "webesp_bl616.bin",
                                    addr = "0x010000",
                                    sizeBytes = 65_536,
                                    modifiedAt = "2026-04-24T03:04:07Z",
                                    sha256 = "abc123"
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
                revision = "rev-a",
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
                        addr = "0x010000",
                        sizeBytes = 65_536,
                        modifiedAt = "2026-04-24T03:04:07Z",
                        sha256 = "abc123"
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
                            revision = "rev-fallback",
                            packageInfo = ProjectPackageDto(
                                available = false,
                                filename = "fallback-demo-firmware.zip",
                                reason = "firmware.json missing"
                            ),
                            firmware = listOf(
                                FirmwareDto(
                                    name = "Application",
                                    file = "fallback.bin",
                                    addr = null,
                                    sizeBytes = null,
                                    modifiedAt = null,
                                    sha256 = null
                                )
                            )
                        )
                    )
                }
            }
        )

        val project = repository.fetchProjects("http://transformer.jx.lrfz.com:8765").single()

        assertFalse(project.isFlashReady)
        assertEquals("rev-fallback", project.revision)
        assertFalse(project.packageInfo.available)
        assertEquals("firmware.json missing", project.packageInfo.reason)
        assertEquals(null, project.firmware.single().addr)
        assertEquals(null, project.firmware.single().sizeBytes)
        assertEquals(null, project.firmware.single().modifiedAt)
        assertEquals(null, project.firmware.single().sha256)
    }
}

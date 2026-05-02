package com.example.androidmotty.feature.projects

import com.example.androidmotty.data.api.FlashConfigDto
import com.example.androidmotty.data.api.FirmwareDto
import com.example.androidmotty.data.api.MottyApi
import com.example.androidmotty.data.api.ProjectDto
import com.example.androidmotty.data.api.ProjectPackageDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
                                FirmwareDto(
                                    name = "Application",
                                    file = "webesp_bl616.bin",
                                    downloadFile = "profiles/webesp_bl616.bin",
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
                family = "bouffalo",
                erase = "segment",
                baudRate = 2_000_000,
                revision = "rev-a",
                flashConfig = null,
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
                        downloadFile = "profiles/webesp_bl616.bin",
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
                            family = null,
                            erase = "segment",
                            baudRate = 2_000_000,
                            revision = "rev-fallback",
                            flashConfig = null,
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

    @Test
    fun `fetchProjects marks esp project as flash ready when family and addressed firmware are supported`() = runTest {
        val repository = ProjectRepository(
            api = object : MottyApi {
                override suspend fun getProjects(baseUrl: String): List<ProjectDto> {
                    return listOf(
                        ProjectDto(
                            id = "esp-demo",
                            name = "ESP Demo",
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
                            packageInfo = ProjectPackageDto(
                                available = true,
                                filename = "esp-demo-firmware.zip",
                                reason = ""
                            ),
                            firmware = listOf(
                                FirmwareDto(name = "Bootloader", file = "bootloader.bin", addr = "0x1000"),
                                FirmwareDto(name = "Application", file = "app.bin", addr = "0x10000")
                            )
                        )
                    )
                }
            }
        )

        val project = repository.fetchProjects("http://transformer.jx.lrfz.com:8765").single()

        assertEquals("espressif", project.family)
        assertEquals("4MB", project.flashConfig?.flashSize)
        assertTrue(project.isFlashReady)
    }

    @Test
    fun `fetchProjects blocks project with unsupported family even when chip and addresses are present`() = runTest {
        val repository = ProjectRepository(
            api = object : MottyApi {
                override suspend fun getProjects(baseUrl: String): List<ProjectDto> {
                    return listOf(
                        ProjectDto(
                            id = "future-demo",
                            name = "Future Demo",
                            chip = "nrf52840",
                            family = "nordic",
                            erase = "segment",
                            baudRate = 115_200,
                            revision = "rev-future",
                            flashConfig = null,
                            packageInfo = ProjectPackageDto(
                                available = true,
                                filename = "future-demo-firmware.zip",
                                reason = ""
                            ),
                            firmware = listOf(
                                FirmwareDto(name = "Application", file = "app.bin", addr = "0x10000")
                            )
                        )
                    )
                }
            }
        )

        val project = repository.fetchProjects("http://transformer.jx.lrfz.com:8765").single()

        assertEquals("nordic", project.family)
        assertFalse(project.isFlashReady)
    }
}

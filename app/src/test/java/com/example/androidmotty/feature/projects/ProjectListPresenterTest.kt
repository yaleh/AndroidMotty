package com.example.androidmotty.feature.projects

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectListPresenterTest {
    @Test
    fun `load returns items from repository`() = runTest {
        val presenter = ProjectListPresenter(
            repository = object : ProjectDataSource {
                override suspend fun fetchProjects(baseUrl: String): List<ProjectSummary> {
                    return listOf(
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
                            firmwareCount = 3
                        )
                    )
                }
            }
        )

        val state = presenter.load("http://transformer.jx.lrfz.com:8765")

        assertEquals(
            ProjectListUiState(
                isLoading = false,
                projects = listOf(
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
                        firmwareCount = 3
                    )
                )
            ),
            state
        )
    }

    @Test
    fun `load exposes repository failure`() = runTest {
        val presenter = ProjectListPresenter(
            repository = object : ProjectDataSource {
                override suspend fun fetchProjects(baseUrl: String): List<ProjectSummary> {
                    error("boom")
                }
            }
        )

        val state = presenter.load("http://transformer.jx.lrfz.com:8765")

        assertEquals("boom", state.errorMessage)
        assertEquals(false, state.isLoading)
    }
}

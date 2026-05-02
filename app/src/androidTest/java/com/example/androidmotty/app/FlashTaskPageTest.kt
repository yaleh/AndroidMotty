package com.example.androidmotty.app

import com.example.androidmotty.app.flash.FlashProjectSelection
import com.example.androidmotty.app.flash.LocalFlashPackage
import com.example.androidmotty.app.flash.LocalFlashPackageUiState
import com.example.androidmotty.app.task.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.usb.FlashProgress
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.UsbSerialDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FlashTaskPageTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    private var destructiveColor: Color = Color.Unspecified

    @Test
    fun flashPageShowsProjectSelectionAndProgressInsideFlashContext() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                FlashTaskPage(
                    devices = listOf(
                        UsbSerialDevice(
                            deviceId = "usb0",
                            displayName = "USB Serial",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        )
                    ),
                    endpointLabel = "http://transformer.jx.lrfz.com:8765",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(
                            ProjectSummary(
                                id = "webesp",
                                name = "bl616-main_v1.2",
                                chip = "bl616",
                                erase = "chip erase",
                                baudRate = 2_000_000,
                                revision = "rev-20260424",
                                packageInfo = ProjectPackageSummary(
                                    available = true,
                                    filename = "webesp-firmware.zip",
                                    reason = ""
                                ),
                                isFlashReady = true,
                                firmware = listOf(
                                    ProjectFirmwareSummary(
                                        name = "Boot2",
                                        file = "firmware_image.bin",
                                        addr = "0x000000",
                                        sizeBytes = 4096,
                                        modifiedAt = "2026-04-24T03:04:05Z",
                                        sha256 = "boot2-sha"
                                    ),
                                    ProjectFirmwareSummary(
                                        name = "Partition",
                                        file = "partition.bin",
                                        addr = "0x00E000",
                                        sizeBytes = 8192,
                                        modifiedAt = "2026-04-24T03:04:06Z",
                                        sha256 = "partition-sha"
                                    ),
                                    ProjectFirmwareSummary(
                                        name = "Application",
                                        file = "application_config.json",
                                        addr = "0x010000",
                                        sizeBytes = 65536,
                                        modifiedAt = "2026-04-24T03:04:07Z",
                                        sha256 = "app-sha"
                                    )
                                ),
                                firmwareCount = 3
                            )
                        )
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(statusMessage = "Saved package as webesp-firmware.zip"),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.Flash,
                    connectionState = MonitorConnectionState.Flashing
                )
            }
        }

        composeRule.onNodeWithTag("flash_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_endpoint_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_project_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_progress_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_primary_action").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ready for selected device.").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PERMISSION GRANTED").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("http://transformer.jx.lrfz.com:8765").assertIsDisplayed()
        composeRule.onNodeWithText("bl616-main_v1.2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("FLASH READY").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("PACKAGE READY").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("transformer.jx.lrfz.com:8765").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithText("Package: webesp-firmware.zip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Revision: rev-20260424").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Download package").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Saved package as webesp-firmware.zip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Boot2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("firmware_image.bin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0x000000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Size 4096 B").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Updated 2026-04-24T03:04:05Z").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SHA256 boot2-sha").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Partition").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("partition.bin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0x00E000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SHA256 partition-sha").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Application").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("application_config.json").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0x010000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SHA256 app-sha").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("CANCEL FLASH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Write 62% · 0x2300").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Project readiness").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Selected for flashing").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Cancel flash").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Keep readiness, project choice, and execution status together.")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun flashPageShowsUnavailablePackageAndFlashBlockedStateForFallbackProject() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                FlashTaskPage(
                    devices = listOf(
                        UsbSerialDevice(
                            deviceId = "usb0",
                            displayName = "USB Serial",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        )
                    ),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(
                            ProjectSummary(
                                id = "fallback-demo",
                                name = "fallback-demo",
                                chip = "unknown",
                                erase = "segment",
                                baudRate = 2_000_000,
                                packageInfo = ProjectPackageSummary(
                                    available = false,
                                    filename = "fallback-demo-firmware.zip",
                                    reason = "firmware.json missing"
                                ),
                                isFlashReady = false,
                                firmware = listOf(
                                    ProjectFirmwareSummary(
                                        name = "fallback.bin",
                                        file = "fallback.bin",
                                        addr = null
                                    )
                                ),
                                firmwareCount = 1
                            )
                        )
                    ),
                    selectedProjectId = "fallback-demo",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithText("firmware.json missing").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("FLASH BLOCKED").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("PACKAGE UNAVAILABLE").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("Download package").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("flash_primary_action").assertIsNotEnabled()
    }

    @Test
    fun flashPageAllowsStartWhenSelectedDevicePermissionIsPending() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                FlashTaskPage(
                    devices = listOf(testDevice(hasPermission = false)),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0"
                )
            }
        }

        composeRule.onNodeWithText("Permission required for selected device.").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PERMISSION PENDING").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("flash_primary_action").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("START FLASH").assertIsDisplayed()
    }

    @Test
    fun flashPageInvokesPackageDownloadActionOnlyForAvailablePackage() {
        var downloads = 0

        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = { downloads += 1 },
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithTag("flash_download_package_action").assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertTrue(downloads == 1)
        }
    }

    @Test
    fun flashPageShowsPackageDownloadProgressAndFailureSeparateFromFlashProgress() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(
                        isDownloading = true,
                        errorMessage = "Project package request failed: 404"
                    ),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithText("Downloading package...").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("Project package request failed: 404").assertIsDisplayed()
        composeRule.onNodeWithText("Waiting for flash run").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun flashPagePlacesProgressAbovePackageSecondaryAction() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "http://transformer.jx.lrfz.com:8765",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        val progressTop = composeRule.onNodeWithTag("flash_progress_panel").getUnclippedBoundsInRoot().top
        val packageActionTop = composeRule.onNodeWithTag("flash_download_package_action").getUnclippedBoundsInRoot().top

        assertTrue(progressTop < packageActionTop)
    }

    @Test
    fun flashPageOpensRouteOwnedSourcePickerWhenSelectorIsTapped() {
        var openPickerCount = 0
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(
                            testProject(),
                            testProject(
                                id = "demo",
                                name = "demo-board",
                                filename = "demo-board-firmware.zip"
                            )
                        )
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    onOpenSourcePicker = { openPickerCount += 1 },
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithTag("flash_project_selector_field").performClick()
        assertTrue(openPickerCount == 1)
        assertTrue(composeRule.onAllNodesWithText("demo-board").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Local package...").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun flashPageKeepsEndpointCardButRemovesVisibleServiceEndpointTitle() {
        var edits = 0

        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "http://localhost",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onEditEndpoint = { edits += 1 },
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithTag("flash_endpoint_panel").assertIsDisplayed()
        composeRule.onNodeWithText("http://localhost").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Service endpoint").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("endpoint_edit_action").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertTrue(edits == 1)
        }
    }

    @Test
    fun flashPageShowsLocalPackageSelectionAsProjectReplacement() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(
                            testProject(),
                            testProject(id = "demo", name = "demo-board", filename = "demo-board-firmware.zip")
                        )
                    ),
                    selection = FlashProjectSelection.Local(
                        LocalFlashPackageUiState.Ready(
                            flashPackage = LocalFlashPackage(
                                packageName = "webesp-firmware.zip",
                                projectName = "webesp",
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
                                assets = com.example.androidmotty.data.api.DownloadedFirmwareAssets(
                                    projectId = "webesp",
                                    chip = "bl616",
                                    segments = emptyList(),
                                    flashPara = byteArrayOf(0x11)
                                )
                            )
                        )
                    ),
                    flashProgress = null,
                    errorMessage = null,
                    packageDownloadState = PackageDownloadUiState(),
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onDownloadPackage = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    onSelectLocalPackage = {},
                    onOpenSourcePicker = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0"
                )
            }
        }

        composeRule.onNodeWithText("Local: webesp-firmware.zip").assertIsDisplayed()
        composeRule.onNodeWithText("Local package: webesp-firmware.zip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Project: webesp").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Chip: bl616    Family: unknown    Baud: 2000000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Application").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("webesp_bl616.bin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("flash_primary_action").performScrollTo().assertIsEnabled()
        assertTrue(composeRule.onAllNodesWithText("Download package").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Revision:").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("SHA256").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun flashPageUsesCommonBaudSelectorAndProjectRefreshInMainSurface() {
        var refreshProjects = 0
        var baudDraft = "2000000"

        composeRule.setContent {
            AndroidMottyTheme {
                var localBaudDraft by remember { mutableStateOf(baudDraft) }
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onRefreshProjects = { refreshProjects += 1 },
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0",
                    baudRateDraft = localBaudDraft,
                    onBaudRateDraftChange = {
                        localBaudDraft = it
                        baudDraft = it
                    }
                )
            }
        }

        composeRule.onNodeWithTag("flash_baud_input").assertIsEnabled()
        composeRule.onNodeWithTag("flash_baud_input").performClick()
        composeRule.onNodeWithText("115200").performClick()
        composeRule.onNodeWithTag("flash_project_refresh_action").performClick()

        composeRule.runOnIdle {
            assertTrue(baudDraft == "115200")
            assertTrue(refreshProjects == 1)
        }
    }

    @Test
    fun flashPagePreservesNonPresetBaudInSelector() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onRefreshProjects = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0",
                    baudRateDraft = "1500000",
                    onBaudRateDraftChange = {}
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("flash_baud_input").performClick()
        assertTrue(composeRule.onAllNodesWithText("1500000").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun flashPageLocksBaudEditingWhileFlashOwnsSession() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                destructiveColor = androidx.compose.material3.MaterialTheme.colorScheme.error
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onRefreshProjects = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.Flash,
                    connectionState = MonitorConnectionState.Flashing,
                    selectedDeviceId = "usb0",
                    baudRateDraft = baudDraft,
                    onBaudRateDraftChange = { baudDraft = it }
                )
            }
        }

        composeRule.onNodeWithTag("flash_baud_input").assertIsNotEnabled()
    }

    @Test
    fun flashCancelActionUsesDestructiveColor() {
        composeRule.setContent {
            AndroidMottyTheme {
                Box(Modifier.navigationBarsPadding()) {
                    destructiveColor = androidx.compose.material3.MaterialTheme.colorScheme.error
                    FlashTaskPage(
                        devices = listOf(testDevice()),
                        endpointLabel = "https://api.motty.local:8443",
                        projectState = ProjectListUiState(
                            isLoading = false,
                            projects = listOf(testProject())
                        ),
                        selectedProjectId = "webesp",
                        flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                        errorMessage = null,
                        lockedMessage = null,
                        onRefresh = {},
                        onRefreshProjects = {},
                        onStartFlash = {},
                        onCancelFlash = {},
                        onSelectProject = {},
                        owner = SessionOwner.Flash,
                        connectionState = MonitorConnectionState.Flashing,
                        selectedDeviceId = "usb0"
                    )
                }
            }
        }

        composeRule.onNodeWithTag("flash_primary_action").performScrollTo().assertContainsColor(destructiveColor)
    }

    @Test
    fun flashPageRendersCompactProgressSummary() {
        composeRule.setContent {
            AndroidMottyTheme {
                var baudDraft by remember { mutableStateOf("2000000") }
                FlashTaskPage(
                    devices = listOf(testDevice()),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onRefreshProjects = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0",
                    baudRateDraft = baudDraft,
                    onBaudRateDraftChange = { baudDraft = it }
                )
            }
        }

        composeRule.onNodeWithText("Write 62% · 0x2300").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("phase: write").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("detail: 0x2300").fetchSemanticsNodes().isEmpty())
    }
    @Test
    fun flashPageDistinguishesSiblingPortsInSelectionUi() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = listOf(
                        UsbSerialDevice(
                            deviceId = "usb0:0",
                            physicalDeviceId = "usb0",
                            portIndex = 0,
                            portCount = 2,
                            displayName = "Dual CDC",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        ),
                        UsbSerialDevice(
                            deviceId = "usb0:1",
                            physicalDeviceId = "usb0",
                            portIndex = 1,
                            portCount = 2,
                            displayName = "Dual CDC",
                            vendorId = 0x1234,
                            productId = 0x5678,
                            hasPermission = true
                        )
                    ),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(testProject())
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = null,
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onRefreshProjects = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle,
                    selectedDeviceId = "usb0:1"
                )
            }
        }

        composeRule.onNodeWithText("1234:5678 Dual CDC Port 2").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Dual CDC Port 1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("flash_device_selector").performClick()
        composeRule.onNodeWithText("Dual CDC Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("Dual CDC Port 2").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 1").assertIsDisplayed()
        composeRule.onNodeWithText("VID:PID 1234:5678   Permission granted   Port 2").assertIsDisplayed()
    }
}

private fun testDevice(hasPermission: Boolean = true): UsbSerialDevice {
    return UsbSerialDevice(
        deviceId = "usb0",
        displayName = "USB Serial",
        vendorId = 0x1234,
        productId = 0x5678,
        hasPermission = hasPermission
    )
}

private fun testProject(
    id: String = "webesp",
    name: String = "webesp",
    filename: String = "webesp-firmware.zip"
): ProjectSummary {
    return ProjectSummary(
        id = id,
        name = name,
        chip = "bl616",
        erase = "segment",
        baudRate = 2_000_000,
        revision = "rev-a",
        packageInfo = ProjectPackageSummary(
            available = true,
            filename = filename,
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
                sha256 = "app-sha"
            )
        ),
        firmwareCount = 1
    )
}

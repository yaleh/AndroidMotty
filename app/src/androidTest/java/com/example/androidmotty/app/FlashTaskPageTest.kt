package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.feature.projects.ProjectFirmwareSummary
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
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun flashPageShowsProjectSelectionAndProgressInsideFlashContext() {
        composeRule.setContent {
            AndroidMottyTheme {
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
                    projectState = ProjectListUiState(
                        isLoading = false,
                        projects = listOf(
                            ProjectSummary(
                                id = "webesp",
                                name = "bl616-main_v1.2",
                                chip = "bl616",
                                erase = "chip erase",
                                baudRate = 2_000_000,
                                firmware = listOf(
                                    ProjectFirmwareSummary(
                                        name = "firmware_image.bin",
                                        file = "firmware_image.bin",
                                        addr = "0x0"
                                    ),
                                    ProjectFirmwareSummary(
                                        name = "checksum.sha256",
                                        file = "checksum.sha256",
                                        addr = "-"
                                    ),
                                    ProjectFirmwareSummary(
                                        name = "application_config.json",
                                        file = "application_config.json",
                                        addr = "-"
                                    )
                                ),
                                firmwareCount = 3
                            )
                        )
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 62, detail = "0x2300"),
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.Flash,
                    connectionState = MonitorConnectionState.Flashing
                )
            }
        }

        composeRule.onNodeWithTag("flash_device_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_project_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_progress_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("flash_primary_action").assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSION GRANTED").assertIsDisplayed()
        composeRule.onNodeWithText("bl616-main_v1.2").assertIsDisplayed()
        composeRule.onNodeWithText("READY TO FLASH").assertIsDisplayed()
        composeRule.onNodeWithText("firmware_image.bin").assertIsDisplayed()
        composeRule.onNodeWithText("checksum.sha256").assertIsDisplayed()
        composeRule.onNodeWithText("application_config.json").assertIsDisplayed()
        composeRule.onNodeWithText("phase: write").assertIsDisplayed()
        composeRule.onNodeWithText("62%").assertIsDisplayed()
        composeRule.onNodeWithText("detail: 0x2300").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Serial target").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Project readiness").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Selected for flashing").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Cancel flash").fetchSemanticsNodes().isEmpty())
        assertTrue(
            composeRule.onAllNodesWithText("Keep readiness, project choice, and execution status together.")
                .fetchSemanticsNodes().isEmpty()
        )
    }
}

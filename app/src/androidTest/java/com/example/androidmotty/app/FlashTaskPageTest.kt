package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.feature.projects.ProjectListUiState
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
                                name = "webesp",
                                chip = "bl616",
                                erase = "chip",
                                baudRate = 2_000_000,
                                firmware = emptyList(),
                                firmwareCount = 3
                            )
                        )
                    ),
                    selectedProjectId = "webesp",
                    flashProgress = FlashProgress(phase = "write", percent = 73, detail = "segment 2"),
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

        composeRule.onNodeWithText("Flash").assertIsDisplayed()
        composeRule.onNodeWithText("Serial target").assertIsDisplayed()
        composeRule.onNodeWithText("Project readiness").assertIsDisplayed()
        composeRule.onNodeWithText("Selected project: webesp").assertIsDisplayed()
        composeRule.onNodeWithText("Selected for flashing").assertIsDisplayed()
        composeRule.onNodeWithText("Flash phase: write").assertIsDisplayed()
        composeRule.onNodeWithText("Flash progress: 73%").assertIsDisplayed()
        composeRule.onNodeWithText("Detail: segment 2").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel flash").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Keep readiness, project choice, and execution status together.")
                .fetchSemanticsNodes().isEmpty()
        )
    }
}

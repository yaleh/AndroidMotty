package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import org.junit.Rule
import org.junit.Test

class FlashSourcePickerSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun sourcePickerScrollsToEspProjectsWhenRemoteListIsLong() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashSourcePickerContent(
                    projects = buildProjects(),
                    selection = FlashProjectSelection.Remote("project-0"),
                    onSelectProject = {},
                    onSelectLocalPackage = {}
                )
            }
        }

        composeRule.onNodeWithTag("flash_source_picker_project_list")
            .performScrollToNode(hasText("webesp-esp32-generic"))

        composeRule.onNodeWithText("webesp-esp32-generic").assertIsDisplayed()
        composeRule.onNodeWithText("Chip esp32  Artifacts 4").assertIsDisplayed()
    }

    private fun buildProjects(): List<ProjectSummary> {
        val leading = (0 until 8).map { index ->
            ProjectSummary(
                id = "project-$index",
                name = "bl616-project-$index",
                chip = "bl616",
                family = "bouffalo",
                erase = "segment",
                baudRate = 2_000_000,
                packageInfo = ProjectPackageSummary(
                    available = true,
                    filename = "project-$index.zip",
                    reason = ""
                ),
                isFlashReady = true,
                firmware = emptyList(),
                firmwareCount = 1
            )
        }
        return leading + listOf(
            ProjectSummary(
                id = "esp8266",
                name = "webesp-esp8266-generic",
                chip = "esp8266",
                family = "espressif",
                erase = "segment",
                baudRate = 115200,
                packageInfo = ProjectPackageSummary(
                    available = true,
                    filename = "esp8266.zip",
                    reason = ""
                ),
                isFlashReady = true,
                firmware = emptyList(),
                firmwareCount = 1
            ),
            ProjectSummary(
                id = "esp32",
                name = "webesp-esp32-generic",
                chip = "esp32",
                family = "espressif",
                erase = "segment",
                baudRate = 115200,
                packageInfo = ProjectPackageSummary(
                    available = true,
                    filename = "esp32.zip",
                    reason = ""
                ),
                isFlashReady = true,
                firmware = emptyList(),
                firmwareCount = 4
            )
        )
    }
}

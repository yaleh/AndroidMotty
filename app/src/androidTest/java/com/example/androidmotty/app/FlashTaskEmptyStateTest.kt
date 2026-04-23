package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.androidmotty.feature.projects.ProjectListUiState
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FlashTaskEmptyStateTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun flashPageShowsNoProjectAvailableStateWhenListIsEmpty() {
        composeRule.setContent {
            AndroidMottyTheme {
                FlashTaskPage(
                    devices = emptyList(),
                    endpointLabel = "https://api.motty.local:8443",
                    projectState = ProjectListUiState(isLoading = false, projects = emptyList()),
                    selectedProjectId = null,
                    flashProgress = null,
                    errorMessage = null,
                    lockedMessage = null,
                    onRefresh = {},
                    onStartFlash = {},
                    onCancelFlash = {},
                    onSelectProject = {},
                    owner = SessionOwner.None,
                    connectionState = MonitorConnectionState.Idle
                )
            }
        }

        composeRule.onNodeWithText("No project available").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("No project selected").fetchSemanticsNodes().isEmpty())
    }
}

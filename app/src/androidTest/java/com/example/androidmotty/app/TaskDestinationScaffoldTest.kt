package com.example.androidmotty.app

import com.example.androidmotty.app.navigation.AppDestination
import com.example.androidmotty.app.shell.TaskDestinationScaffold
import com.example.androidmotty.app.shell.TaskPlaceholder
import com.example.androidmotty.app.task.TaskPrimaryButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.androidmotty.usb.SessionOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TaskDestinationScaffoldTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    @Test
    fun scaffoldExposesPeerTaskNavigationAndSettingsEntry() {
        var openedSettings = false
        var navigatedRoute: String? = null

        composeRule.setContent {
            TaskDestinationScaffold(
                currentRoute = AppDestination.Tunnel.route,
                sessionOwner = SessionOwner.None,
                baseUrl = "http://192.168.3.246:8765",
                onOpenSettings = { openedSettings = true },
                onNavigate = { route -> navigatedRoute = route },
                bottomAction = {
                    TaskPrimaryButton(
                        text = "Connect",
                        enabled = true,
                        modifier = Modifier.testTag("scaffold_bottom_action")
                    ) {}
                }
            ) {
                TaskPlaceholder(
                    title = "Tunnel",
                    message = "Tunnel task page"
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("Field Console").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Configured service").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("http://192.168.3.246:8765").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("192.168.3.246:8765").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Config").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Monitor").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Flash").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithText("Tunnel task page").assertIsDisplayed()
        composeRule.onNodeWithTag("task_bottom_action_zone").assertIsDisplayed()
        composeRule.onNodeWithTag("scaffold_bottom_action").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Tunnel").fetchSemanticsNodes().isNotEmpty())

        composeRule.onAllNodesWithText("Settings")[0].performClick()
        composeRule.onAllNodesWithText("Flash")[0].performClick()

        composeRule.runOnIdle {
            assertTrue(openedSettings)
            assertEquals(AppDestination.Flash.route, navigatedRoute)
        }
    }

    @Test
    fun scaffoldCanRenderSettingsAsSelectedRoute() {
        composeRule.setContent {
            TaskDestinationScaffold(
                currentRoute = AppDestination.Config.route,
                sessionOwner = SessionOwner.None,
                baseUrl = "http://192.168.3.246:8765",
                onOpenSettings = {},
                onNavigate = {}
            ) {
                TaskPlaceholder(
                    title = "Settings",
                    message = "Settings page"
                )
            }
        }

        assertTrue(composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithText("Settings page").assertIsDisplayed()
    }

    @Test
    fun scaffoldOffsetsContentBelowStatusBar() {
        composeRule.setContent {
            TaskDestinationScaffold(
                currentRoute = AppDestination.Monitor.route,
                sessionOwner = SessionOwner.None,
                baseUrl = "http://localhost",
                onOpenSettings = {},
                onNavigate = {}
            ) {
                TaskPlaceholder(
                    title = "Monitor",
                    message = "Monitor page"
                )
            }
        }

        val contentTop = composeRule.onNodeWithTag("task_content_host").getUnclippedBoundsInRoot().top
        assertTrue(contentTop > 0.dp)
    }
}

package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.androidmotty.usb.SessionOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TaskDestinationScaffoldTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
                onNavigate = { route -> navigatedRoute = route }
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
        composeRule.onNodeWithText("192.168.3.246:8765").assertIsDisplayed()
        composeRule.onNodeWithText("Config").assertIsDisplayed()
        composeRule.onNodeWithText("Monitor").assertIsDisplayed()
        composeRule.onNodeWithText("Flash").assertIsDisplayed()
        composeRule.onNodeWithText("Tunnel task page").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Tunnel").fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithText("Config").performClick()
        composeRule.onNodeWithText("Flash").performClick()

        composeRule.runOnIdle {
            assertTrue(openedSettings)
            assertEquals(AppDestination.Flash.route, navigatedRoute)
        }
    }
}

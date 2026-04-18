package com.example.androidmotty.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
                onOpenSettings = { openedSettings = true },
                onNavigate = { route -> navigatedRoute = route }
            ) {
                TaskPlaceholder(
                    title = "Tunnel",
                    message = "Tunnel task page"
                )
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Monitor").assertIsDisplayed()
        composeRule.onNodeWithText("Tunnel").assertIsDisplayed()
        composeRule.onNodeWithText("Flash").assertIsDisplayed()
        composeRule.onNodeWithText("Tunnel task page").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Flash").performClick()

        composeRule.runOnIdle {
            assertTrue(openedSettings)
            assertEquals(AppDestination.Flash.route, navigatedRoute)
        }
    }
}

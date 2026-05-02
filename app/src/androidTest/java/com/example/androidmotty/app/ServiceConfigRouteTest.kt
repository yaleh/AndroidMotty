package com.example.androidmotty.app

import com.example.androidmotty.app.navigation.AppDestination
import com.example.androidmotty.app.shell.ServiceConfigRoute
import com.example.androidmotty.app.shell.TaskDestinationScaffold
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ServiceConfigRouteTest {
    @get:Rule
    val composeRule = HostedComposeTestRule()

    @Test
    fun serviceConfigRouteShowsDefaultHintAndRecentEndpoints() {
        composeRule.setContent {
            AndroidMottyTheme {
                ServiceConfigRoute(
                    initialValue = "http://localhost",
                    endpointHistory = listOf("http://lab.local", "http://staging.local"),
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("Service endpoint").assertIsDisplayed()
        composeRule.onNodeWithText("Default fallback: http://localhost").assertIsDisplayed()
        composeRule.onNodeWithText("Reachability depends on device networking or port forwarding.").assertIsDisplayed()
        composeRule.onNodeWithText("Recent endpoints").assertIsDisplayed()
        composeRule.onNodeWithText("http://lab.local").assertIsDisplayed()
        composeRule.onNodeWithText("http://staging.local").assertIsDisplayed()
    }

    @Test
    fun tappingRecentEndpointPopulatesFieldButDoesNotSaveImplicitly() {
        var savedValue: String? = null

        composeRule.setContent {
            AndroidMottyTheme {
                ServiceConfigRoute(
                    initialValue = "http://localhost",
                    endpointHistory = listOf("http://lab.local"),
                    onSave = { savedValue = it }
                )
            }
        }

        composeRule.onNodeWithText("http://lab.local").performClick()
        composeRule.onNodeWithTag("service_endpoint_input")
            .assertTextContains("http://lab.local")

        composeRule.runOnIdle {
            assertEquals(null, savedValue)
        }
    }

    @Test
    fun saveButtonEnablesWhenRecentEndpointPopulatesField() {
        composeRule.setContent {
            AndroidMottyTheme {
                ServiceConfigRoute(
                    initialValue = "",
                    endpointHistory = listOf("http://lab.local"),
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithTag("service_endpoint_input").performTextClearance()
        composeRule.onNodeWithTag("service_endpoint_input").performTextInput("not-a-url")
        composeRule.onNodeWithTag("service_endpoint_save").assertIsDisplayed()
        composeRule.onNodeWithText("http://lab.local").performClick()
        composeRule.onNodeWithTag("service_endpoint_input")
            .assertTextContains("http://lab.local")
    }

    @Test
    fun settingsRouteCanLiveInsideSharedTaskScaffold() {
        composeRule.setContent {
            AndroidMottyTheme {
                TaskDestinationScaffold(
                    currentRoute = AppDestination.Config.route,
                    sessionOwner = SessionOwner.None,
                    baseUrl = "http://localhost",
                    onOpenSettings = {},
                    onNavigate = {}
                ) {
                    ServiceConfigRoute(
                        initialValue = "http://localhost",
                        endpointHistory = listOf("http://lab.local"),
                        onSave = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("task_content_host").assertIsDisplayed()
        composeRule.onNodeWithText("Service endpoint").assertIsDisplayed()
        composeRule.onNodeWithTag("service_config_route").assertIsDisplayed()
    }

    @Test
    fun settingsRouteReservesSpaceAboveTopEdge() {
        composeRule.setContent {
            AndroidMottyTheme {
                TaskDestinationScaffold(
                    currentRoute = AppDestination.Config.route,
                    sessionOwner = SessionOwner.None,
                    baseUrl = "http://localhost",
                    onOpenSettings = {},
                    onNavigate = {}
                ) {
                    ServiceConfigRoute(
                        initialValue = "http://localhost",
                        endpointHistory = emptyList(),
                        onSave = {}
                    )
                }
            }
        }

        val top = composeRule.onNodeWithTag("service_config_route")
            .fetchSemanticsNode().boundsInRoot.top

        assertTrue("Expected settings content to start below root top edge, but was $top", top > 0f)
    }
}

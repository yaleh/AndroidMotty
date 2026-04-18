package com.example.androidmotty.feature.monitor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.example.androidmotty.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TunnelFlowInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun monitorScreenShowsTunnelAndFlashControls() {
        openUsbMonitorScreen()

        composeRule.onNodeWithText("Open monitor").assertIsDisplayed()
        composeRule.onNodeWithText("Open tunnel").assertIsDisplayed()
        composeRule.onNodeWithText("Flash").assertIsDisplayed()
        composeRule.onNodeWithText("Selected for flashing").assertIsDisplayed()
    }

    @Test
    fun openTunnelReachesTunneling_afterManualUsbPermissionIfNeeded() {
        openUsbMonitorScreen()
        composeRule.onNodeWithText("Open tunnel").performClick()

        val reachedTunneling = waitForText("State: Tunneling", 120_000)
        val permissionDenied = hasComposeText("USB permission denied")
        val permissionDialogVisible = device.hasObject(By.textContains("access USB device"))
            || device.hasObject(By.textContains("USB"))

        assertTrue(
            "Expected tunnel state to reach Tunneling. If a USB permission dialog appeared, approve it on-device during the test run. permissionDialogVisible=$permissionDialogVisible permissionDenied=$permissionDenied",
            reachedTunneling && !permissionDenied
        )
        composeRule.onNodeWithText("Owner: Tunnel").assertIsDisplayed()
    }

    private fun openUsbMonitorScreen() {
        if (!hasComposeText("USB Monitor")) {
            composeRule.onNodeWithText("Open USB monitor").performClick()
        }
        composeRule.onNodeWithText("USB Monitor").assertIsDisplayed()
    }

    private fun hasComposeText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun waitForText(text: String, timeoutMillis: Long): Boolean =
        try {
            composeRule.waitUntil(timeoutMillis) { hasComposeText(text) }
            true
        } catch (_: AssertionError) {
            false
        }
}

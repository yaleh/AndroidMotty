package com.example.androidmotty.app

import android.app.KeyguardManager
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import com.example.androidmotty.ui.theme.AndroidMottyTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.Test

private const val TAG = "FlashPickerTest"

class FlashSourcePickerSheetTest {

    // Use an explicit Intent to avoid ActivityScenario sending a MAIN+LAUNCHER intent.
    // MAIN+LAUNCHER intents from a background instrumentation process are blocked by MIUI
    // (and strict Android 10+ background start rules). A plain explicit Intent targeting
    // ComposeTestHostActivity (declared in debug manifest without LAUNCHER filter) bypasses
    // that restriction.
    private val activityRule: ActivityScenarioRule<ComposeTestHostActivity> =
        ActivityScenarioRule(
            Intent(
                InstrumentationRegistry.getInstrumentation().targetContext,
                ComposeTestHostActivity::class.java
            )
        )

    private val composeRule: AndroidComposeTestRule<ActivityScenarioRule<ComposeTestHostActivity>, ComposeTestHostActivity> =
        AndroidComposeTestRule(activityRule) { rule ->
            var activity: ComposeTestHostActivity? = null
            rule.scenario.onActivity { a -> activity = a }
            requireNotNull(activity) { "ComposeTestHostActivity is null" }
        }

    // WakeLockRule must run first (outer) so the screen is on before the compose rule
    // tries to launch ComposeTestHostActivity. Without this, MIUI blocks with KeyguardLocked.
    @get:Rule
    val ruleChain: RuleChain = RuleChain
        .outerRule(WakeLockRule())
        .around(composeRule)

    @Test
    fun sourcePickerScrollsToEspProjectsWhenRemoteListIsLong() {
        // With autoAdvance=false the test clock does not deliver frames automatically.
        // LazyColumn's LazyLayoutPrefetchState posts frame callbacks to the test clock
        // which are queued but never fired. The Recomposer waits for a frame tick; until
        // we explicitly call advanceTimeByFrame() there is no pending composition work,
        // so ComposeIdlingResource.isIdleNow() returns true between advances.
        Log.i(TAG, "step1: set autoAdvance=false")
        composeRule.mainClock.autoAdvance = false

        // runOnMainSync waits for setContent to return on the main thread, unlike
        // Activity.runOnUiThread which is fire-and-forget.
        Log.i(TAG, "step2: setContent via runOnMainSync")
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            composeRule.activity.setContent {
                AndroidMottyTheme {
                    FlashSourcePickerContent(
                        projects = buildProjects(),
                        selection = FlashProjectSelection.Remote("project-0"),
                        onSelectProject = {},
                        onSelectLocalPackage = {}
                    )
                }
            }
        }
        Log.i(TAG, "step3: setContent done, advancing frames")

        // Drive initial composition. Each advanceTimeByFrame() delivers one frame tick
        // to the TestMonotonicFrameClock, running the pending Recomposer pass.
        repeat(10) { i ->
            Log.i(TAG, "step3.$i: advanceTimeByFrame")
            composeRule.mainClock.advanceTimeByFrame()
        }
        Log.i(TAG, "step4: frames advanced, sleeping for draw")

        // Give the real Choreographer time to draw and update accessibility nodes.
        SystemClock.sleep(500)
        Log.i(TAG, "step5: asserting text via getRootInActiveWindow")

        // UiDevice.wait(Until.hasObject()) calls UiDevice.waitForIdle() which has a
        // 10-minute internal timeout that is continuously reset by LazyColumn's
        // accessibility events. Use getRootInActiveWindow() directly — it makes a
        // single IPC call to the accessibility service with its own Binder timeout
        // (~5s) and does not call waitForIdle().
        assertTrue("webesp-esp32-generic not found",
            waitForText("webesp-esp32-generic", 5_000))
        Log.i(TAG, "step6: first assertion passed")
        assertTrue("Chip esp32  Artifacts 4 not found",
            waitForText("Chip esp32  Artifacts 4", 5_000))
        Log.i(TAG, "step7: second assertion passed - TEST PASSED")
    }

    private fun waitForText(text: String, timeoutMs: Long): Boolean {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val root = try {
                uiAutomation.getRootInActiveWindow()
            } catch (e: Exception) {
                Log.w(TAG, "getRootInActiveWindow failed: $e")
                null
            }
            if (root != null) {
                val found = containsText(root, text)
                root.recycle()
                if (found) return true
            }
            SystemClock.sleep(100)
        }
        return false
    }

    private fun containsText(node: AccessibilityNodeInfo, text: String): Boolean {
        if (node.text?.toString() == text) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = containsText(child, text)
            child.recycle()
            if (found) return true
        }
        return false
    }

    private fun buildProjects(): List<ProjectSummary> {
        val leading = (0 until 3).map { index ->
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

private class WakeLockRule : ExternalResource() {
    override fun before() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val km = instrumentation.targetContext.getSystemService(KeyguardManager::class.java)
        val device = UiDevice.getInstance(instrumentation)

        // Step 1: Dismiss keyguard if locked.
        if (km.isKeyguardLocked) {
            try { device.wakeUp() } catch (e: Exception) { Log.w(TAG, "wakeUp: $e") }
            val h = device.displayHeight
            val w = device.displayWidth
            repeat(3) { attempt ->
                device.swipe(w / 2, h * 4 / 5, w / 2, h / 4, 20)
                val deadline = SystemClock.uptimeMillis() + 3_000
                while (SystemClock.uptimeMillis() < deadline && km.isKeyguardLocked) {
                    SystemClock.sleep(300)
                }
                if (!km.isKeyguardLocked) {
                    Log.i(TAG, "WakeLockRule: keyguard dismissed after ${attempt + 1} swipe(s)")
                    return@repeat
                }
                Log.w(TAG, "WakeLockRule: keyguard still locked after swipe ${attempt + 1}")
            }
        } else {
            Log.i(TAG, "WakeLockRule: screen already unlocked")
        }

        // Step 2: Launch MainActivity via shell to give uid 10716 a foreground window.
        // On MIUI, ActivityScenario.launch() is blocked with "Abort background activity starts"
        // when the calling UID has no visible window. Starting MainActivity first establishes
        // a window for uid 10716, after which ComposeTestHostActivity can be launched.
        instrumentation.uiAutomation.executeShellCommand(
            "am start -n com.example.androidmotty/.MainActivity"
        ).use { pfd ->
            try {
                java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
            } catch (_: Exception) {}
        }
        SystemClock.sleep(1_500)
        Log.i(TAG, "WakeLockRule: MainActivity launched, uid 10716 has foreground window")
    }
}

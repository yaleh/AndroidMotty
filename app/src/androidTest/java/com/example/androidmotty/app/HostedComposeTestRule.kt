package com.example.androidmotty.app

import com.example.androidmotty.app.debug.ComposeTestHostActivity
import android.content.Intent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.RuleChain
import org.junit.runner.Description
import org.junit.runners.model.Statement

private fun makeComposeDelegate(): AndroidComposeTestRule<ActivityScenarioRule<ComposeTestHostActivity>, ComposeTestHostActivity> {
    val activityRule = ActivityScenarioRule<ComposeTestHostActivity>(
        Intent(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ComposeTestHostActivity::class.java
        )
    )
    return AndroidComposeTestRule(activityRule) { rule ->
        var activity: ComposeTestHostActivity? = null
        rule.scenario.onActivity { a -> activity = a }
        requireNotNull(activity) { "ComposeTestHostActivity is null" }
    }
}

// Wraps the MIUI-compatible Compose test setup:
//  1. WakeLockRule unlocks screen and establishes a foreground window for the app uid.
//  2. ComposeTestHostActivity is launched via explicit Intent (no MAIN/LAUNCHER category)
//     so MIUI does not treat it as a launcher-style background start.
class HostedComposeTestRule(
    private val delegate: AndroidComposeTestRule<ActivityScenarioRule<ComposeTestHostActivity>, ComposeTestHostActivity> = makeComposeDelegate()
) : ComposeContentTestRule by delegate {

    override fun apply(base: Statement, description: Description): Statement =
        RuleChain.outerRule(WakeLockRule()).around(delegate).apply(base, description)
}

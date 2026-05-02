package com.example.androidmotty.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat

/**
 * A bare-bones Activity used as the host for Compose instrumented tests.
 * Declared in the debug manifest without MAIN/LAUNCHER intent-filter so that
 * tests can launch it via an explicit Intent, bypassing OEM background-activity-start
 * restrictions that apply to LAUNCHER-style intents (e.g. MIUI).
 *
 * setDecorFitsSystemWindows(false) makes the window edge-to-edge so that
 * WindowInsets are dispatched to Compose content (matching the behavior of a
 * normally-launched Activity), without altering system bar colors.
 */
class ComposeTestHostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }
}

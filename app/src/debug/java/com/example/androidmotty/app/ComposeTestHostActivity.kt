package com.example.androidmotty.app

import androidx.activity.ComponentActivity

/**
 * A bare-bones Activity used as the host for Compose instrumented tests.
 * Declared in the debug manifest without MAIN/LAUNCHER intent-filter so that
 * tests can launch it via an explicit Intent, bypassing OEM background-activity-start
 * restrictions that apply to LAUNCHER-style intents (e.g. MIUI).
 */
class ComposeTestHostActivity : ComponentActivity()

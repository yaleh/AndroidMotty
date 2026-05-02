package com.example.androidmotty

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.androidmotty.app.shell.AppShell
import com.example.androidmotty.app.debug.DebugLaunchRequest
import com.example.androidmotty.config.SharedPreferencesServiceConfigStore
import com.example.androidmotty.ui.theme.AndroidMottyTheme

class MainActivity : ComponentActivity() {
    private var debugLaunchRequest by mutableStateOf(DebugLaunchRequest())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val serviceConfigStore = SharedPreferencesServiceConfigStore(
            sharedPreferences = getSharedPreferences("motty_service_config", MODE_PRIVATE)
        )
        debugLaunchRequest = DebugLaunchRequest.fromIntent(intent)

        setContent {
            AndroidMottyTheme {
                AppShell(
                    serviceConfigStore = serviceConfigStore,
                    debugLaunchRequest = debugLaunchRequest
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        debugLaunchRequest = DebugLaunchRequest.fromIntent(intent)
    }
}

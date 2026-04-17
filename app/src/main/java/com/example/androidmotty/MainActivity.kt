package com.example.androidmotty

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.androidmotty.app.AppShell
import com.example.androidmotty.config.SharedPreferencesServiceConfigStore
import com.example.androidmotty.ui.theme.AndroidMottyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val serviceConfigStore = SharedPreferencesServiceConfigStore(
            sharedPreferences = getSharedPreferences("motty_service_config", MODE_PRIVATE)
        )

        setContent {
            AndroidMottyTheme {
                AppShell(serviceConfigStore = serviceConfigStore)
            }
        }
    }
}

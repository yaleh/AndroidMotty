package com.example.androidmotty.feature.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.androidmotty.config.ServiceConfig

@Composable
fun ServiceConfigScreen(
    initialValue: String,
    onSave: (String) -> Unit
) {
    var value by rememberSaveable { mutableStateOf(initialValue) }
    val normalized = ServiceConfig.normalizeBaseUrl(value)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "MOTTY Service", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Configure the base URL used for project discovery and tunnel sessions.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Base URL") },
            supportingText = {
                Text(normalized ?: "Enter a valid http(s) URL such as ${ServiceConfig.DEFAULT_BASE_URL}")
            },
            isError = normalized == null
        )
        Button(
            onClick = { normalized?.let(onSave) },
            enabled = normalized != null
        ) {
            Text("Save and continue")
        }
    }
}

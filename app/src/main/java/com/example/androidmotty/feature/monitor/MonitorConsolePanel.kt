package com.example.androidmotty.feature.monitor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.androidmotty.usb.MonitorLineEnding
import com.example.androidmotty.usb.MonitorSessionState

@Composable
internal fun MonitorConsolePanel(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onClearHistory: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit,
    modifier: Modifier = Modifier
) {
    val canClearHistory = state.logs.isNotEmpty() || !state.lastMonitorSendError.isNullOrBlank()
    val outputScrollState = rememberScrollState()
    var previousOutputSignature by remember {
        mutableStateOf(
            MonitorOutputSignature(
                logCount = state.logs.size,
                lastLogLine = state.logs.lastOrNull(),
                lastError = state.lastMonitorSendError
            )
        )
    }
    var previousScrollValue by remember { mutableStateOf(0) }
    var previousMaxScrollValue by remember { mutableStateOf(0) }

    LaunchedEffect(outputScrollState.value, outputScrollState.maxValue) {
        previousScrollValue = outputScrollState.value
        previousMaxScrollValue = outputScrollState.maxValue
    }

    LaunchedEffect(state.logs, state.lastMonitorSendError) {
        val currentOutputSignature = MonitorOutputSignature(
            logCount = state.logs.size,
            lastLogLine = state.logs.lastOrNull(),
            lastError = state.lastMonitorSendError
        )
        if (currentOutputSignature != previousOutputSignature) {
            val shouldAutoScroll = shouldAutoScrollMonitorOutput(
                previousScrollValue = previousScrollValue,
                previousMaxScrollValue = previousMaxScrollValue
            )
            previousOutputSignature = currentOutputSignature
            if (shouldAutoScroll) {
                withFrameNanos { }
                outputScrollState.scrollTo(outputScrollState.maxValue)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("monitor_console_surface"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(outputScrollState)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .testTag("monitor_console_output"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.lastMonitorSendError?.takeIf { it.isNotBlank() }?.let { error ->
                    MonitorConsoleLine(
                        text = error,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (state.logs.isEmpty()) {
                    monitorConsolePlaceholder(state).forEach { line ->
                        MonitorConsoleLine(text = line, color = MaterialTheme.colorScheme.onSurface)
                    }
                } else {
                    state.logs.forEach { line ->
                        MonitorConsoleLine(
                            text = line,
                            color = when {
                                line.startsWith("[OK]") -> MaterialTheme.colorScheme.primary
                                line.startsWith("[ERR]") -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            MonitorInputSection(
                state = state,
                draft = draft,
                onDraftChange = onDraftChange,
                onSend = onSend,
                canClearHistory = canClearHistory,
                onClearHistory = onClearHistory,
                onSetLineEnding = onSetLineEnding
            )
        }
    }
}

@Composable
private fun MonitorConsoleLine(
    text: String,
    color: androidx.compose.ui.graphics.Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun MonitorInputSection(
    state: MonitorSessionState,
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    canClearHistory: Boolean,
    onClearHistory: () -> Unit,
    onSetLineEnding: (MonitorLineEnding) -> Unit
) {
    val controlsEnabled = state.canSendMonitorInput

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("monitor_console_footer"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monitor_console_input_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = ">",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontFamily = FontFamily.Monospace
            )
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                enabled = controlsEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("monitor_console_input"),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = FontFamily.Monospace
                ),
                decorationBox = { innerTextField ->
                    Box {
                        if (draft.text.isEmpty()) {
                            Text(
                                text = if (controlsEnabled) "Type command" else "Connect to send commands",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                        innerTextField()
                    }
                }
            )
            Button(
                onClick = onSend,
                enabled = controlsEnabled && draft.text.isNotBlank(),
                modifier = Modifier
                    .width(64.dp)
                    .testTag("monitor_send_action"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send command"
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monitor_console_controls_row"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { onSetLineEnding(nextMonitorLineEnding(state.monitorLineEnding)) },
                enabled = controlsEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("monitor_line_ending_chip"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        state.monitorLineEnding.name,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            OutlinedButton(
                onClick = onClearHistory,
                enabled = canClearHistory,
                modifier = Modifier.testTag("monitor_clear_history_action"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Clear monitor history",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear")
            }
        }
    }
}

internal fun nextMonitorLineEnding(current: MonitorLineEnding): MonitorLineEnding {
    return when (current) {
        MonitorLineEnding.None -> MonitorLineEnding.LF
        MonitorLineEnding.LF -> MonitorLineEnding.CR
        MonitorLineEnding.CR -> MonitorLineEnding.CRLF
        MonitorLineEnding.CRLF -> MonitorLineEnding.None
    }
}

private data class MonitorOutputSignature(
    val logCount: Int,
    val lastLogLine: String?,
    val lastError: String?
)

private const val MonitorConsoleAutoScrollThresholdPx = 32

internal fun shouldAutoScrollMonitorOutput(
    previousScrollValue: Int,
    previousMaxScrollValue: Int,
    thresholdPx: Int = MonitorConsoleAutoScrollThresholdPx
): Boolean {
    return isMonitorOutputNearBottom(
        scrollValue = previousScrollValue,
        maxScrollValue = previousMaxScrollValue,
        thresholdPx = thresholdPx
    )
}

internal fun isMonitorOutputNearBottom(
    scrollValue: Int,
    maxScrollValue: Int,
    thresholdPx: Int = MonitorConsoleAutoScrollThresholdPx
): Boolean {
    if (maxScrollValue <= 0) return true
    return maxScrollValue - scrollValue <= thresholdPx
}

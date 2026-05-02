package com.example.androidmotty.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.androidmotty.MainActivity

class DebugCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SET_ROUTE -> {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_ROUTE)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_ROUTE, it)
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_BASE_URL)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_BASE_URL, it)
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_MONITOR_REVIEW_STATE)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_MONITOR_REVIEW_STATE, it)
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_MONITOR_ACTION)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_MONITOR_ACTION, it)
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_MONITOR_COMMAND)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_MONITOR_COMMAND, it)
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_MONITOR_LINE_ENDING)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_MONITOR_LINE_ENDING, it)
                    }
                    if (intent.hasExtra(DebugLaunchRequest.EXTRA_MONITOR_PORT_INDEX)) {
                        putExtra(
                            DebugLaunchRequest.EXTRA_MONITOR_PORT_INDEX,
                            intent.getIntExtra(DebugLaunchRequest.EXTRA_MONITOR_PORT_INDEX, 0)
                        )
                    }
                    if (intent.hasExtra(DebugLaunchRequest.EXTRA_MONITOR_BAUD_RATE)) {
                        putExtra(
                            DebugLaunchRequest.EXTRA_MONITOR_BAUD_RATE,
                            intent.getIntExtra(DebugLaunchRequest.EXTRA_MONITOR_BAUD_RATE, 0)
                        )
                    }
                    intent.getStringExtra(DebugLaunchRequest.EXTRA_DEBUG_NONCE)?.let {
                        putExtra(DebugLaunchRequest.EXTRA_DEBUG_NONCE, it)
                    }
                }
                context.startActivity(launchIntent)
            }

            ACTION_DUMP_STATE -> {
                DebugDiagnostics.dumpState(
                    reason = intent.getStringExtra(DebugLaunchRequest.EXTRA_ROUTE).orEmpty()
                )
            }
        }
    }

    companion object {
        const val ACTION_SET_ROUTE = "com.example.androidmotty.debug.SET_ROUTE"
        const val ACTION_DUMP_STATE = "com.example.androidmotty.debug.DUMP_STATE"
    }
}

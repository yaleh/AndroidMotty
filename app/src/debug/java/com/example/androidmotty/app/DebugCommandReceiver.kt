package com.example.androidmotty.app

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

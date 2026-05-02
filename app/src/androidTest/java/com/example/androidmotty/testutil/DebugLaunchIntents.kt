package com.example.androidmotty.testutil

import android.content.Intent
import com.example.androidmotty.MainActivity
import com.example.androidmotty.app.debug.DebugLaunchRequest

object DebugLaunchIntents {
    fun mainActivity(
        route: String? = null,
        baseUrl: String? = null,
        monitorReviewState: String? = null,
        tunnelReviewState: String? = null,
        flashReviewState: String? = null
    ): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            setClassName(
                "com.example.androidmotty",
                MainActivity::class.java.name
            )
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            route?.let { putExtra(DebugLaunchRequest.EXTRA_ROUTE, it) }
            baseUrl?.let { putExtra(DebugLaunchRequest.EXTRA_BASE_URL, it) }
            monitorReviewState?.let { putExtra(DebugLaunchRequest.EXTRA_MONITOR_REVIEW_STATE, it) }
            tunnelReviewState?.let { putExtra(DebugLaunchRequest.EXTRA_TUNNEL_REVIEW_STATE, it) }
            flashReviewState?.let { putExtra(DebugLaunchRequest.EXTRA_FLASH_REVIEW_STATE, it) }
        }
    }
}

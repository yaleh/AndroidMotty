package com.example.androidmotty.app

import android.content.Intent
import android.util.Log
import com.example.androidmotty.config.ServiceConfig

enum class MonitorReviewState {
    Runtime,
    Prototype
}

data class DebugLaunchRequest(
    val route: String? = null,
    val baseUrlOverride: String? = null,
    val monitorReviewState: MonitorReviewState? = null
) {
    val isReviewStateRequest: Boolean
        get() = monitorReviewState == MonitorReviewState.Prototype

    companion object {
        const val EXTRA_ROUTE = "debug_route"
        const val EXTRA_BASE_URL = "debug_base_url"
        const val EXTRA_MONITOR_REVIEW_STATE = "debug_monitor_review_state"
        private const val QUERY_ROUTE = "route"
        private const val QUERY_BASE_URL = "baseUrl"
        private const val QUERY_MONITOR_REVIEW_STATE = "monitorReviewState"

        fun fromIntent(intent: Intent?): DebugLaunchRequest {
            val rawRoute = intent?.getStringExtra(EXTRA_ROUTE)
                ?: intent?.data?.getQueryParameter(QUERY_ROUTE)
            val rawBaseUrl = intent?.getStringExtra(EXTRA_BASE_URL)
                ?: intent?.data?.getQueryParameter(QUERY_BASE_URL)
            val rawMonitorReviewState = intent?.getStringExtra(EXTRA_MONITOR_REVIEW_STATE)
                ?: intent?.data?.getQueryParameter(QUERY_MONITOR_REVIEW_STATE)
            val request = parse(
                rawRoute = rawRoute,
                rawBaseUrl = rawBaseUrl,
                rawMonitorReviewState = rawMonitorReviewState
            )
            runCatching {
                Log.i(
                    "AndroidMottyDebug",
                    "debug_launch data=${intent?.dataString.orEmpty()} rawRoute=${rawRoute.orEmpty()} rawBaseUrl=${rawBaseUrl.orEmpty()} rawMonitorReviewState=${rawMonitorReviewState.orEmpty()} route=${request.route.orEmpty()} baseUrlOverride=${request.baseUrlOverride.orEmpty()} monitorReviewState=${request.monitorReviewState?.name.orEmpty()}"
                )
            }
            return request
        }

        fun parse(
            rawRoute: String?,
            rawBaseUrl: String?,
            rawMonitorReviewState: String? = null
        ): DebugLaunchRequest {
            val route = rawRoute?.takeIf { candidate -> supportedRoutes.contains(candidate) }
            val baseUrlOverride = rawBaseUrl?.let(ServiceConfig::normalizeBaseUrl)
            val monitorReviewState = if (route == AppDestination.Monitor.route) {
                when (rawMonitorReviewState?.lowercase()) {
                    "prototype" -> MonitorReviewState.Prototype
                    "runtime", null, "" -> MonitorReviewState.Runtime
                    else -> MonitorReviewState.Runtime
                }
            } else {
                null
            }
            return DebugLaunchRequest(
                route = route,
                baseUrlOverride = baseUrlOverride,
                monitorReviewState = monitorReviewState
            )
        }

        private val supportedRoutes = setOf(
            AppDestination.Config.route,
            AppDestination.Monitor.route,
            AppDestination.Tunnel.route,
            AppDestination.Flash.route
        )
    }
}

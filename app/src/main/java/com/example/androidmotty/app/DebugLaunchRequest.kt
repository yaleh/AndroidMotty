package com.example.androidmotty.app

import android.content.Intent
import android.util.Log
import com.example.androidmotty.config.ServiceConfig

enum class MonitorReviewState {
    Runtime,
    Prototype,
    Evidence
}

enum class ScreenReviewState {
    Runtime,
    Prototype
}

data class DebugLaunchRequest(
    val route: String? = null,
    val baseUrlOverride: String? = null,
    val monitorReviewState: MonitorReviewState? = null,
    val tunnelReviewState: ScreenReviewState? = null,
    val flashReviewState: ScreenReviewState? = null
) {
    val isReviewStateRequest: Boolean
        get() = monitorReviewState == MonitorReviewState.Prototype ||
            monitorReviewState == MonitorReviewState.Evidence ||
            tunnelReviewState == ScreenReviewState.Prototype ||
            flashReviewState == ScreenReviewState.Prototype

    companion object {
        const val EXTRA_ROUTE = "debug_route"
        const val EXTRA_BASE_URL = "debug_base_url"
        const val EXTRA_MONITOR_REVIEW_STATE = "debug_monitor_review_state"
        const val EXTRA_TUNNEL_REVIEW_STATE = "debug_tunnel_review_state"
        const val EXTRA_FLASH_REVIEW_STATE = "debug_flash_review_state"
        private const val QUERY_ROUTE = "route"
        private const val QUERY_BASE_URL = "baseUrl"
        private const val QUERY_MONITOR_REVIEW_STATE = "monitorReviewState"
        private const val QUERY_TUNNEL_REVIEW_STATE = "tunnelReviewState"
        private const val QUERY_FLASH_REVIEW_STATE = "flashReviewState"

        fun fromIntent(intent: Intent?): DebugLaunchRequest {
            val rawRoute = intent?.getStringExtra(EXTRA_ROUTE)
                ?: intent?.data?.getQueryParameter(QUERY_ROUTE)
            val rawBaseUrl = intent?.getStringExtra(EXTRA_BASE_URL)
                ?: intent?.data?.getQueryParameter(QUERY_BASE_URL)
            val rawMonitorReviewState = intent?.getStringExtra(EXTRA_MONITOR_REVIEW_STATE)
                ?: intent?.data?.getQueryParameter(QUERY_MONITOR_REVIEW_STATE)
            val rawTunnelReviewState = intent?.getStringExtra(EXTRA_TUNNEL_REVIEW_STATE)
                ?: intent?.data?.getQueryParameter(QUERY_TUNNEL_REVIEW_STATE)
            val rawFlashReviewState = intent?.getStringExtra(EXTRA_FLASH_REVIEW_STATE)
                ?: intent?.data?.getQueryParameter(QUERY_FLASH_REVIEW_STATE)
            val request = parse(
                rawRoute = rawRoute,
                rawBaseUrl = rawBaseUrl,
                rawMonitorReviewState = rawMonitorReviewState,
                rawTunnelReviewState = rawTunnelReviewState,
                rawFlashReviewState = rawFlashReviewState
            )
            runCatching {
                Log.i(
                    "AndroidMottyDebug",
                    "debug_launch data=${intent?.dataString.orEmpty()} rawRoute=${rawRoute.orEmpty()} rawBaseUrl=${rawBaseUrl.orEmpty()} rawMonitorReviewState=${rawMonitorReviewState.orEmpty()} rawTunnelReviewState=${rawTunnelReviewState.orEmpty()} rawFlashReviewState=${rawFlashReviewState.orEmpty()} route=${request.route.orEmpty()} baseUrlOverride=${request.baseUrlOverride.orEmpty()} monitorReviewState=${request.monitorReviewState?.name.orEmpty()} tunnelReviewState=${request.tunnelReviewState?.name.orEmpty()} flashReviewState=${request.flashReviewState?.name.orEmpty()}"
                )
            }
            return request
        }

        fun parse(
            rawRoute: String?,
            rawBaseUrl: String?,
            rawMonitorReviewState: String? = null,
            rawTunnelReviewState: String? = null,
            rawFlashReviewState: String? = null
        ): DebugLaunchRequest {
            val route = rawRoute?.takeIf { candidate -> supportedRoutes.contains(candidate) }
            val baseUrlOverride = rawBaseUrl?.let(ServiceConfig::normalizeBaseUrl)
            val monitorReviewState = if (route == AppDestination.Monitor.route) {
                when (rawMonitorReviewState?.lowercase()) {
                    "prototype" -> MonitorReviewState.Prototype
                    "evidence" -> MonitorReviewState.Evidence
                    "runtime", null, "" -> MonitorReviewState.Runtime
                    else -> MonitorReviewState.Runtime
                }
            } else {
                null
            }
            val tunnelReviewState = if (route == AppDestination.Tunnel.route) {
                parseScreenReviewState(rawTunnelReviewState)
            } else {
                null
            }
            val flashReviewState = if (route == AppDestination.Flash.route) {
                parseScreenReviewState(rawFlashReviewState)
            } else {
                null
            }
            return DebugLaunchRequest(
                route = route,
                baseUrlOverride = baseUrlOverride,
                monitorReviewState = monitorReviewState,
                tunnelReviewState = tunnelReviewState,
                flashReviewState = flashReviewState
            )
        }

        private fun parseScreenReviewState(rawValue: String?): ScreenReviewState {
            return when (rawValue?.lowercase()) {
                "prototype" -> ScreenReviewState.Prototype
                "runtime", null, "" -> ScreenReviewState.Runtime
                else -> ScreenReviewState.Runtime
            }
        }

        private val supportedRoutes = setOf(
            AppDestination.Config.route,
            AppDestination.Monitor.route,
            AppDestination.Tunnel.route,
            AppDestination.Flash.route
        )
    }
}

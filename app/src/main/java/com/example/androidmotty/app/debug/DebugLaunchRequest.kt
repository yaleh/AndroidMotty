package com.example.androidmotty.app.debug

import com.example.androidmotty.app.navigation.AppDestination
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
    val flashReviewState: ScreenReviewState? = null,
    val flashProjectId: String? = null,
    val flashAutostart: Boolean = false,
    val monitorAction: String? = null,
    val monitorCommand: String? = null,
    val monitorLineEnding: String? = null,
    val monitorPortIndex: Int? = null,
    val monitorBaudRate: Int? = null,
    val debugNonce: String? = null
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
        const val EXTRA_FLASH_PROJECT_ID = "debug_flash_project_id"
        const val EXTRA_FLASH_AUTOSTART = "debug_flash_autostart"
        const val EXTRA_MONITOR_ACTION = "debug_monitor_action"
        const val EXTRA_MONITOR_COMMAND = "debug_monitor_command"
        const val EXTRA_MONITOR_LINE_ENDING = "debug_monitor_line_ending"
        const val EXTRA_MONITOR_PORT_INDEX = "debug_monitor_port_index"
        const val EXTRA_MONITOR_BAUD_RATE = "debug_monitor_baud_rate"
        const val EXTRA_DEBUG_NONCE = "debug_nonce"
        private const val QUERY_ROUTE = "route"
        private const val QUERY_BASE_URL = "baseUrl"
        private const val QUERY_MONITOR_REVIEW_STATE = "monitorReviewState"
        private const val QUERY_TUNNEL_REVIEW_STATE = "tunnelReviewState"
        private const val QUERY_FLASH_REVIEW_STATE = "flashReviewState"
        private const val QUERY_FLASH_PROJECT_ID = "flashProjectId"
        private const val QUERY_FLASH_AUTOSTART = "flashAutostart"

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
            val rawFlashProjectId = intent?.getStringExtra(EXTRA_FLASH_PROJECT_ID)
                ?: intent?.data?.getQueryParameter(QUERY_FLASH_PROJECT_ID)
            val rawFlashAutostart = intent?.readOptionalBooleanExtra(EXTRA_FLASH_AUTOSTART)
                ?: intent?.data?.getQueryParameter(QUERY_FLASH_AUTOSTART)?.toBooleanStrictOrNull()
            val request = parse(
                rawRoute = rawRoute,
                rawBaseUrl = rawBaseUrl,
                rawMonitorReviewState = rawMonitorReviewState,
                rawTunnelReviewState = rawTunnelReviewState,
                rawFlashReviewState = rawFlashReviewState,
                rawFlashProjectId = rawFlashProjectId,
                rawFlashAutostart = rawFlashAutostart,
                rawMonitorAction = intent?.getStringExtra(EXTRA_MONITOR_ACTION),
                rawMonitorCommand = intent?.getStringExtra(EXTRA_MONITOR_COMMAND),
                rawMonitorLineEnding = intent?.getStringExtra(EXTRA_MONITOR_LINE_ENDING),
                rawMonitorPortIndex = intent?.readOptionalIntExtra(EXTRA_MONITOR_PORT_INDEX),
                rawMonitorBaudRate = intent?.readOptionalIntExtra(EXTRA_MONITOR_BAUD_RATE),
                rawDebugNonce = intent?.getStringExtra(EXTRA_DEBUG_NONCE)
            )
            runCatching {
                Log.i(
                    "AndroidMottyDebug",
                    "debug_launch data=${intent?.dataString.orEmpty()} rawRoute=${rawRoute.orEmpty()} rawBaseUrl=${rawBaseUrl.orEmpty()} rawMonitorReviewState=${rawMonitorReviewState.orEmpty()} rawTunnelReviewState=${rawTunnelReviewState.orEmpty()} rawFlashReviewState=${rawFlashReviewState.orEmpty()} rawFlashProjectId=${rawFlashProjectId.orEmpty()} rawFlashAutostart=${rawFlashAutostart ?: false} route=${request.route.orEmpty()} baseUrlOverride=${request.baseUrlOverride.orEmpty()} monitorReviewState=${request.monitorReviewState?.name.orEmpty()} tunnelReviewState=${request.tunnelReviewState?.name.orEmpty()} flashReviewState=${request.flashReviewState?.name.orEmpty()} flashProjectId=${request.flashProjectId.orEmpty()} flashAutostart=${request.flashAutostart} monitorAction=${request.monitorAction.orEmpty()} monitorCommandBytes=${request.monitorCommand?.encodeToByteArray()?.size ?: 0} monitorLineEnding=${request.monitorLineEnding.orEmpty()} monitorPortIndex=${request.monitorPortIndex ?: -1} monitorBaudRate=${request.monitorBaudRate ?: -1} debugNonce=${request.debugNonce.orEmpty()}"
                )
            }
            return request
        }

        fun parse(
            rawRoute: String?,
            rawBaseUrl: String?,
            rawMonitorReviewState: String? = null,
            rawTunnelReviewState: String? = null,
            rawFlashReviewState: String? = null,
            rawFlashProjectId: String? = null,
            rawFlashAutostart: Boolean? = null,
            rawMonitorAction: String? = null,
            rawMonitorCommand: String? = null,
            rawMonitorLineEnding: String? = null,
            rawMonitorPortIndex: Int? = null,
            rawMonitorBaudRate: Int? = null,
            rawDebugNonce: String? = null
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
                flashReviewState = flashReviewState,
                flashProjectId = rawFlashProjectId?.takeIf { route == AppDestination.Flash.route },
                flashAutostart = rawFlashAutostart == true && route == AppDestination.Flash.route,
                monitorAction = rawMonitorAction?.lowercase()?.takeIf { it == "connect" || it == "send" },
                monitorCommand = rawMonitorCommand,
                monitorLineEnding = rawMonitorLineEnding,
                monitorPortIndex = rawMonitorPortIndex,
                monitorBaudRate = rawMonitorBaudRate,
                debugNonce = rawDebugNonce
            )
        }

        private fun Intent.readOptionalIntExtra(name: String): Int? {
            return if (hasExtra(name)) getIntExtra(name, 0) else null
        }

        private fun Intent.readOptionalBooleanExtra(name: String): Boolean? {
            return if (hasExtra(name)) getBooleanExtra(name, false) else null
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

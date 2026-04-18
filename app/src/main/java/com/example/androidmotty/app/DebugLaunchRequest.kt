package com.example.androidmotty.app

import android.content.Intent
import android.util.Log
import com.example.androidmotty.config.ServiceConfig

data class DebugLaunchRequest(
    val route: String? = null,
    val baseUrlOverride: String? = null
) {
    companion object {
        const val EXTRA_ROUTE = "debug_route"
        const val EXTRA_BASE_URL = "debug_base_url"
        private const val QUERY_ROUTE = "route"
        private const val QUERY_BASE_URL = "baseUrl"

        fun fromIntent(intent: Intent?): DebugLaunchRequest {
            val rawRoute = intent?.getStringExtra(EXTRA_ROUTE)
                ?: intent?.data?.getQueryParameter(QUERY_ROUTE)
            val rawBaseUrl = intent?.getStringExtra(EXTRA_BASE_URL)
                ?: intent?.data?.getQueryParameter(QUERY_BASE_URL)
            val request = parse(
                rawRoute = rawRoute,
                rawBaseUrl = rawBaseUrl
            )
            runCatching {
                Log.i(
                    "AndroidMottyDebug",
                    "debug_launch data=${intent?.dataString.orEmpty()} rawRoute=${rawRoute.orEmpty()} rawBaseUrl=${rawBaseUrl.orEmpty()} route=${request.route.orEmpty()} baseUrlOverride=${request.baseUrlOverride.orEmpty()}"
                )
            }
            return request
        }

        fun parse(rawRoute: String?, rawBaseUrl: String?): DebugLaunchRequest {
            val route = rawRoute?.takeIf { candidate -> supportedRoutes.contains(candidate) }
            val baseUrlOverride = rawBaseUrl?.let(ServiceConfig::normalizeBaseUrl)
            return DebugLaunchRequest(
                route = route,
                baseUrlOverride = baseUrlOverride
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

package com.example.androidmotty.app

import android.util.Log

object DebugDiagnostics {
    private const val TAG = "AndroidMottyDebug"

    @Volatile
    private var currentSnapshot = DebugDiagnosticsSnapshot()

    fun reset() {
        currentSnapshot = DebugDiagnosticsSnapshot()
    }

    fun snapshot(): DebugDiagnosticsSnapshot = currentSnapshot

    fun updateRoute(
        currentRoute: String?,
        effectiveBaseUrl: String?,
        effectiveBaseUrlSource: String
    ) {
        currentSnapshot = currentSnapshot.copy(
            currentRoute = currentRoute,
            effectiveBaseUrl = effectiveBaseUrl,
            effectiveBaseUrlSource = effectiveBaseUrlSource
        )
        debugLog(
            "route_state currentRoute=${currentRoute.orEmpty()} effectiveBaseUrl=${effectiveBaseUrl.orEmpty()} effectiveBaseUrlSource=$effectiveBaseUrlSource"
        )
    }

    fun updateMonitorState(owner: String, connectionState: String) {
        currentSnapshot = currentSnapshot.copy(
            monitorOwner = owner,
            monitorConnectionState = connectionState
        )
        debugLog("monitor_state monitorOwner=$owner monitorConnectionState=$connectionState")
    }

    fun dumpState(reason: String): String {
        val snapshot = currentSnapshot
        val dump = buildString {
            append("debug_state")
            append(" reason=").append(reason)
            append(" currentRoute=").append(snapshot.currentRoute.orEmpty())
            append(" effectiveBaseUrl=").append(snapshot.effectiveBaseUrl.orEmpty())
            append(" effectiveBaseUrlSource=").append(snapshot.effectiveBaseUrlSource.orEmpty())
            append(" monitorOwner=").append(snapshot.monitorOwner.orEmpty())
            append(" monitorConnectionState=").append(snapshot.monitorConnectionState.orEmpty())
        }
        debugLog(dump)
        return dump
    }

    private fun debugLog(message: String) {
        runCatching { Log.i(TAG, message) }
    }
}

data class DebugDiagnosticsSnapshot(
    val currentRoute: String? = null,
    val effectiveBaseUrl: String? = null,
    val effectiveBaseUrlSource: String? = null,
    val monitorOwner: String? = null,
    val monitorConnectionState: String? = null
)

package com.example.androidmotty.app.debug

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

    fun updateTunnelState(
        inboundFrames: Int,
        inboundBytes: Long,
        outboundFrames: Int,
        outboundBytes: Long,
        lastEvent: String?,
        lastError: String?
    ) {
        currentSnapshot = currentSnapshot.copy(
            tunnelInboundFrames = inboundFrames,
            tunnelInboundBytes = inboundBytes,
            tunnelOutboundFrames = outboundFrames,
            tunnelOutboundBytes = outboundBytes,
            tunnelLastEvent = lastEvent,
            tunnelLastError = lastError
        )
        debugLog(
            "tunnel_state inboundFrames=$inboundFrames inboundBytes=$inboundBytes outboundFrames=$outboundFrames outboundBytes=$outboundBytes lastEvent=${lastEvent.orEmpty()} lastError=${lastError.orEmpty()}"
        )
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
            append(" tunnelInboundFrames=").append(snapshot.tunnelInboundFrames)
            append(" tunnelInboundBytes=").append(snapshot.tunnelInboundBytes)
            append(" tunnelOutboundFrames=").append(snapshot.tunnelOutboundFrames)
            append(" tunnelOutboundBytes=").append(snapshot.tunnelOutboundBytes)
            append(" tunnelLastEvent=").append(snapshot.tunnelLastEvent.orEmpty())
            append(" tunnelLastError=").append(snapshot.tunnelLastError.orEmpty())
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
    val monitorConnectionState: String? = null,
    val tunnelInboundFrames: Int = 0,
    val tunnelInboundBytes: Long = 0,
    val tunnelOutboundFrames: Int = 0,
    val tunnelOutboundBytes: Long = 0,
    val tunnelLastEvent: String? = null,
    val tunnelLastError: String? = null
)

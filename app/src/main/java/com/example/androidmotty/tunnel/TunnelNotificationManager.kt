package com.example.androidmotty.tunnel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.example.androidmotty.usb.MonitorConnectionState

object TunnelNotificationManager {
    const val CHANNEL_ID = "tunnel_session"

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "Tunnel Session", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Active tunnel session status" }
        nm.createNotificationChannel(channel)
    }

    fun buildNotification(
        context: Context,
        connectionState: MonitorConnectionState,
        baseUrl: String?,
        errorMessage: String? = null
    ): Notification {
        val text = when {
            connectionState == MonitorConnectionState.Tunneling ->
                "Tunnel active" + if (!baseUrl.isNullOrBlank()) " — $baseUrl" else ""
            connectionState == MonitorConnectionState.ReconnectingTunnel ->
                "Reconnecting..."
            connectionState == MonitorConnectionState.Connecting ->
                "Connecting..."
            connectionState == MonitorConnectionState.Error && errorMessage == "USB permission denied" ->
                "USB permission lost — return to app to reconnect"
            else ->
                "Tunnel session"
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("AndroidMotty")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }
}

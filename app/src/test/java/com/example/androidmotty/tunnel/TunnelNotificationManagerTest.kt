package com.example.androidmotty.tunnel

import android.app.NotificationManager
import com.example.androidmotty.usb.MonitorConnectionState
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TunnelNotificationManagerTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `createChannel is idempotent`() {
        TunnelNotificationManager.createChannel(context)
        TunnelNotificationManager.createChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        assertNotNull(nm.getNotificationChannel(TunnelNotificationManager.CHANNEL_ID))
    }

    @Test
    fun `Tunneling notification contains base url`() {
        val notification = TunnelNotificationManager.buildNotification(
            context, MonitorConnectionState.Tunneling, "http://192.168.1.1"
        )
        val extras = notification.extras
        val text = extras.getString(android.app.Notification.EXTRA_TEXT) ?: ""
        assertTrue("Notification text should mention url", text.contains("192.168.1.1"))
    }

    @Test
    fun `ReconnectingTunnel notification says reconnecting`() {
        val notification = TunnelNotificationManager.buildNotification(
            context, MonitorConnectionState.ReconnectingTunnel, null
        )
        val extras = notification.extras
        val text = extras.getString(android.app.Notification.EXTRA_TEXT) ?: ""
        assertTrue(text.contains("Reconnecting"))
    }

    @Test
    fun `USB permission denied error notification has correct message`() {
        val notification = TunnelNotificationManager.buildNotification(
            context, MonitorConnectionState.Error, null, errorMessage = "USB permission denied"
        )
        val extras = notification.extras
        val text = extras.getString(android.app.Notification.EXTRA_TEXT) ?: ""
        assertTrue("Should show USB permission message", text.contains("USB permission"))
    }
}

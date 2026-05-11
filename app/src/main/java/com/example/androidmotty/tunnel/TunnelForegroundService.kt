package com.example.androidmotty.tunnel

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.androidmotty.data.api.HttpMottyApi
import com.example.androidmotty.data.api.OkHttpTunnelClient
import com.example.androidmotty.data.api.TunnelHttpClientFactory
import com.example.androidmotty.usb.AndroidUsbSerialManager
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.MonitorSessionRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class TunnelForegroundService : Service() {

    companion object {
        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_BASE_URL = "base_url"
        const val EXTRA_BAUD_RATE = "baud_rate"
        const val NOTIFICATION_ID = 1001
        private const val TAG = "TunnelService"
    }

    private val supervisorJob = SupervisorJob()
    private val serviceScope = CoroutineScope(supervisorJob + Dispatchers.IO)

    private lateinit var runtime: MonitorSessionRuntime
    private lateinit var tunnelHttpClient: okhttp3.OkHttpClient
    private var currentBaseUrl: String? = null

    private val usbDetachReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                serviceScope.launch { runtime.disconnectAndAwait() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        tunnelHttpClient = TunnelHttpClientFactory.create()
        val androidUsbManager = AndroidUsbSerialManager(applicationContext)
        val usbManager = NoPermissionRequestUsbSerialManager(androidUsbManager)
        val tunnelClient = OkHttpTunnelClient(tunnelHttpClient)
        val mottyApi = HttpMottyApi(tunnelHttpClient)
        runtime = MonitorSessionRuntime(
            manager = usbManager,
            tunnelClient = tunnelClient,
            mottyApi = mottyApi,
            runtimeScope = serviceScope
        )

        ContextCompat.registerReceiver(
            applicationContext,
            usbDetachReceiver,
            IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        runtime.stateFlow.onEach { state ->
            val nm = getSystemService(NotificationManager::class.java)
            when (state.connectionState) {
                MonitorConnectionState.Tunneling,
                MonitorConnectionState.Connecting,
                MonitorConnectionState.ReconnectingTunnel -> {
                    nm.notify(
                        NOTIFICATION_ID,
                        TunnelNotificationManager.buildNotification(
                            this, state.connectionState, currentBaseUrl
                        )
                    )
                }
                MonitorConnectionState.Error -> {
                    if (state.errorMessage == "USB permission denied") {
                        nm.notify(
                            NOTIFICATION_ID,
                            TunnelNotificationManager.buildNotification(
                                this, state.connectionState, currentBaseUrl, state.errorMessage
                            )
                        )
                    } else {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                MonitorConnectionState.Disconnected -> {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                else -> {}
            }
        }.launchIn(serviceScope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val deviceId = intent?.getStringExtra(EXTRA_DEVICE_ID)
        val baseUrl = intent?.getStringExtra(EXTRA_BASE_URL) ?: ""
        val baudRate = intent?.getIntExtra(EXTRA_BAUD_RATE, 0) ?: 0
        currentBaseUrl = baseUrl

        TunnelNotificationManager.createChannel(this)
        startForeground(
            NOTIFICATION_ID,
            TunnelNotificationManager.buildNotification(this, MonitorConnectionState.Connecting, baseUrl)
        )

        if (deviceId == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            runtime.refreshDevices()
            val device = runtime.stateFlow.value.availableDevices.firstOrNull { it.deviceId == deviceId }
            if (device == null) {
                Log.w(TAG, "Device $deviceId not found, stopping service")
                stopSelf()
                return@launch
            }
            runtime.connectTunnel(device, baseUrl, baudRate)
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?) = TunnelServiceBinder(
        stateFlow = runtime.stateFlow,
        disconnectFn = { runtime.disconnect() }
    )

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        runCatching { applicationContext.unregisterReceiver(usbDetachReceiver) }
        tunnelHttpClient.dispatcher.executorService.shutdown()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "onTimeout startId=$startId fgsType=$fgsType, stopping service")
        stopSelf()
    }
}

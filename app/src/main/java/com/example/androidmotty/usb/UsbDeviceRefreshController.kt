package com.example.androidmotty.usb

import android.content.IntentFilter
import android.hardware.usb.UsbManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class UsbDeviceRefreshController(
    private val coroutineScope: CoroutineScope,
    private val onRefresh: suspend () -> Unit
) : DefaultLifecycleObserver {
    fun handleUsbAction(action: String?) {
        if (action == UsbManager.ACTION_USB_DEVICE_ATTACHED || action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
            requestRefresh()
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        requestRefresh()
    }

    private fun requestRefresh() {
        coroutineScope.launch {
            onRefresh()
        }
    }

    companion object {
        fun intentFilter(): IntentFilter {
            return IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
        }
    }
}

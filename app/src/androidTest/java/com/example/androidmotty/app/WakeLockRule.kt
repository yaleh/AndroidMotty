package com.example.androidmotty.app

import android.app.KeyguardManager
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.rules.ExternalResource

private const val TAG = "WakeLockRule"

internal class WakeLockRule : ExternalResource() {
    override fun before() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val km = instrumentation.targetContext.getSystemService(KeyguardManager::class.java)
        val device = UiDevice.getInstance(instrumentation)

        if (km.isKeyguardLocked) {
            try { device.wakeUp() } catch (e: Exception) { Log.w(TAG, "wakeUp: $e") }
            val h = device.displayHeight
            val w = device.displayWidth
            repeat(3) { attempt ->
                device.swipe(w / 2, h * 4 / 5, w / 2, h / 4, 20)
                val deadline = SystemClock.uptimeMillis() + 3_000
                while (SystemClock.uptimeMillis() < deadline && km.isKeyguardLocked) {
                    SystemClock.sleep(300)
                }
                if (!km.isKeyguardLocked) {
                    Log.i(TAG, "keyguard dismissed after ${attempt + 1} swipe(s)")
                    return@repeat
                }
                Log.w(TAG, "keyguard still locked after swipe ${attempt + 1}")
            }
        } else {
            Log.i(TAG, "screen already unlocked")
        }

        // Launch MainActivity to give the app uid a foreground window.
        // On MIUI, ActivityScenario.launch() is blocked with "Abort background activity starts"
        // when the calling UID has no visible window. Starting MainActivity first establishes
        // a window, after which ComposeTestHostActivity can be launched.
        instrumentation.uiAutomation.executeShellCommand(
            "am start -n com.example.androidmotty/.MainActivity"
        ).use { pfd ->
            try {
                java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
            } catch (_: Exception) {}
        }
        SystemClock.sleep(1_500)
        Log.i(TAG, "MainActivity launched, uid has foreground window")
    }
}

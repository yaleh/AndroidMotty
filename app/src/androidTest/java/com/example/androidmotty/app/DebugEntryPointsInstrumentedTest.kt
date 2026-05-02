package com.example.androidmotty.app

import com.example.androidmotty.app.debug.DebugLaunchRequest
import com.example.androidmotty.app.navigation.AppDestination
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.InputStreamReader

@RunWith(AndroidJUnit4::class)
class DebugEntryPointsInstrumentedTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private companion object {
        const val ACTION_SET_DEBUG_ROUTE = "com.example.androidmotty.debug.SET_ROUTE"
    }

    @Test
    fun debugDeepLinkResolvesToMainActivity() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("androidmotty://debug/launch?route=monitor&baseUrl=http://192.168.3.246:8765")
        ).apply {
            `package` = context.packageName
        }

        val matches = context.packageManager.queryIntentActivities(intent, 0)

        assertTrue(matches.isNotEmpty())
        assertTrue(matches.any { it.activityInfo.name == "com.example.androidmotty.MainActivity" })
    }

    @Test
    fun debugBroadcastResolvesToRegisteredReceiver() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(ACTION_SET_DEBUG_ROUTE).apply {
            `package` = context.packageName
        }

        val matches = context.packageManager.queryBroadcastReceivers(intent, 0)

        assertTrue(matches.isNotEmpty())
        assertTrue(matches.any { it.activityInfo.name.endsWith("DebugCommandReceiver") })
    }

    @Test
    fun debugLaunchRequestParsesEncodedBaseUrlFromDeepLinkIntent() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                "androidmotty://debug/launch?route=tunnel&baseUrl=http%3A%2F%2F192.168.3.246%3A8765"
            )
        )

        val request = DebugLaunchRequest.fromIntent(intent)

        assertEquals(AppDestination.Tunnel.route, request.route)
        assertEquals("http://192.168.3.246:8765", request.baseUrlOverride)
    }

    @Test
    fun explicitDebugLaunchCanRetargetRunningAppToMonitor() {
        executeShellCommand(
            "am start -W -n com.example.androidmotty/.MainActivity --es debug_route tunnel"
        )
        assertTrue(device.wait(Until.hasObject(By.text("No tunnel activity yet")), 10_000))

        executeShellCommand(
            "am start -W -n com.example.androidmotty/.MainActivity --es debug_route monitor"
        )

        assertTrue(device.wait(Until.hasObject(By.text("No serial target detected.")), 10_000))
        assertTrue(device.wait(Until.gone(By.text("No tunnel activity yet")), 10_000))
    }

    @Test
    fun explicitDebugLaunchCanOpenPrototypeMonitorReviewState() {
        executeShellCommand(
            "am start -W -n com.example.androidmotty/.MainActivity --es debug_route monitor --es debug_monitor_review_state prototype"
        )

        assertTrue(device.wait(Until.hasObject(By.text("MOTTY v1.0.0 initializing...")), 10_000))
    }

    private fun executeShellCommand(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            BufferedReader(InputStreamReader(input)).use { reader ->
                reader.readText()
            }
        }
    }
}

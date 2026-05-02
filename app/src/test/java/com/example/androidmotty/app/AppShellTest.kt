package com.example.androidmotty.app

import com.example.androidmotty.app.debug.DebugLaunchRequest
import com.example.androidmotty.app.navigation.*
import com.example.androidmotty.app.shell.AppShell
import com.example.androidmotty.app.task.*
import com.example.androidmotty.usb.MonitorConnectionState
import com.example.androidmotty.usb.SessionOwner
import com.example.androidmotty.usb.Bl61xFlashProgrammer
import com.example.androidmotty.usb.EspFlashProgrammer
import com.example.androidmotty.feature.projects.ProjectPackageSummary
import com.example.androidmotty.feature.projects.ProjectSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppShellTest {
    @Test
    fun `user facing app name is Motty`() {
        val repoRoot = locateRepoRoot()
        val stringsSource = repoRoot.resolve("app/src/main/res/values/strings.xml").readText()

        assertTrue(stringsSource.contains("""<string name="app_name">Motty</string>"""))
        assertTrue(!stringsSource.contains("Android Motty"))
    }

    @Test
    fun `start destination is monitor when base url missing because default endpoint applies`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(baseUrl = null, debugLaunchRequest = DebugLaunchRequest())
        )
    }

    @Test
    fun `start destination is monitor when base url exists`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(
                baseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `start destination honors valid debug route override`() {
        assertEquals(
            AppDestination.Monitor.route,
            AppShell.startDestination(
                baseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest(route = AppDestination.Monitor.route)
            )
        )
    }

    @Test
    fun `effective base url prefers temporary debug override`() {
        assertEquals(
            "http://192.168.3.246:8765",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = "http://transformer.jx.lrfz.com:8765",
                debugLaunchRequest = DebugLaunchRequest(baseUrlOverride = "http://192.168.3.246:8765")
            )
        )
    }

    @Test
    fun `effective base url falls back to default when persisted value is missing`() {
        assertEquals(
            "http://localhost",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = null,
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `effective base url treats invalid persisted value as absent`() {
        assertEquals(
            "http://localhost",
            AppShell.effectiveBaseUrl(
                persistedBaseUrl = "motty.local",
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `effective base url source reports default fallback`() {
        assertEquals(
            "default",
            AppShell.effectiveBaseUrlSource(
                persistedBaseUrl = null,
                debugLaunchRequest = DebugLaunchRequest()
            )
        )
    }

    @Test
    fun `prototype review endpoints stay pinned to preview contract`() {
        assertEquals(
            "https://api.motty.local:8443/tunnel/webesp-alpha",
            prototypeTunnelEndpointLabel()
        )
        assertEquals(
            "https://api.motty.local:8443/project/release/rev-20260424",
            prototypeFlashEndpointLabel()
        )
    }

    @Test
    fun `shell layout uses bounded window contract without top safe drawing inset`() {
        val repoRoot = locateRepoRoot()
        val mainActivitySource = repoRoot.resolve("app/src/main/java/com/example/androidmotty/MainActivity.kt").readText()
        val appShellSource = repoRoot.resolve("app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt").readText()

        assertTrue(!mainActivitySource.contains("enableEdgeToEdge()"))
        assertTrue(!appShellSource.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Top)"))
    }

    @Test
    fun `task page top rhythm is tighter than legacy post plan ten spacing`() {
        assertEquals(
            true,
            ShellLayoutSpec.taskPageVerticalPaddingDp < 18
        )
    }

    @Test
    fun `endpoint contract prefers compact host first label`() {
        assertEquals(
            "api.motty.local:8443",
            EndpointPresentation.compactLabel("https://api.motty.local:8443")
        )
    }

    @Test
    fun `endpoint contract falls back to no endpoint copy`() {
        assertEquals(
            "No endpoint configured",
            EndpointPresentation.compactLabel("")
        )
    }

    @Test
    fun `tunnel action model shows disconnect when tunnel owns active session`() {
        assertEquals(
            AppShell.TaskActionModel(
                text = "Disconnect",
                enabled = true
            ),
            AppShell.tunnelPrimaryActionModel(
                selectedDevice = null,
                selectedBaudRate = null,
                owner = SessionOwner.Tunnel,
                connectionState = MonitorConnectionState.Tunneling
            )
        )
    }

    @Test
    fun `flash action model allows start while selected device permission will be requested on demand`() {
        assertEquals(
            AppShell.TaskActionModel(
                text = "Start flash",
                enabled = true
            ),
            AppShell.flashPrimaryActionModel(
                selectedDevice = testDevice(hasPermission = false),
                selectedBaudRate = 2_000_000,
                isFlashReady = true,
                owner = SessionOwner.None,
                connectionState = MonitorConnectionState.Idle
            )
        )
    }

    @Test
    fun `flash action model shows cancel while flash owns session`() {
        assertEquals(
            AppShell.TaskActionModel(
                text = "Cancel flash",
                enabled = true
            ),
            AppShell.flashPrimaryActionModel(
                selectedDevice = testDevice(hasPermission = true),
                selectedBaudRate = 2_000_000,
                isFlashReady = true,
                owner = SessionOwner.Flash,
                connectionState = MonitorConnectionState.Flashing
            )
        )
    }

    @Test
    fun `app shell flash factory exposes native bouffalo and espressif programmers`() {
        val factory = AppShell.createFlashProgrammerFactory()

        assertTrue(factory.create("bouffalo", "bl616") is Bl61xFlashProgrammer)
        assertTrue(factory.create("espressif", "esp32") is EspFlashProgrammer)
    }

    @Test
    fun `flash target summary includes family and baud for truthful UI copy`() {
        assertEquals(
            "Chip: esp32    Family: espressif    Baud: 921600",
            AppShell.flashTargetSummary(chip = "esp32", family = "espressif", baudRate = 921600)
        )
    }

    @Test
    fun `flash blocked message is explicit for unsupported targets`() {
        assertEquals(
            "Unsupported flash target on this Android build: family=nordic chip=nrf52840",
            AppShell.flashBlockedMessage(
                testProject(
                    chip = "nrf52840",
                    family = "nordic",
                    isFlashReady = false
                )
            )
        )
    }

    @Test
    fun `flash blocked message reports incomplete metadata separately from unsupported target`() {
        assertEquals(
            "Flash blocked: firmware metadata is incomplete for native Android flashing",
            AppShell.flashBlockedMessage(
                testProject(
                    chip = "esp32",
                    family = "espressif",
                    isFlashReady = false
                )
            )
        )
    }

    @Test
    fun `format device identity appends stable port suffix for sibling ports`() {
        assertEquals(
            "1234:5678 USB Serial Port 2",
            formatDeviceIdentity(
                com.example.androidmotty.usb.UsbSerialDevice(
                    deviceId = "usb0:1",
                    physicalDeviceId = "usb0",
                    portIndex = 1,
                    portCount = 2,
                    displayName = "USB Serial",
                    vendorId = 0x1234,
                    productId = 0x5678,
                    hasPermission = true
                )
            )
        )
    }

    @Test
    fun `resolve selected device id keeps the selected sibling when it is still present`() {
        val devices = listOf(
            testDevice(deviceId = "usb0:0", physicalDeviceId = "usb0", portIndex = 0, portCount = 2),
            testDevice(deviceId = "usb0:1", physicalDeviceId = "usb0", portIndex = 1, portCount = 2)
        )

        assertEquals("usb0:1", resolveSelectedDeviceId(devices, currentSelectedDeviceId = "usb0:1"))
    }

    @Test
    fun `resolve selected device id falls back to first target when the selected sibling disappears`() {
        val devices = listOf(
            testDevice(deviceId = "usb0:0", physicalDeviceId = "usb0", portIndex = 0, portCount = 2),
            testDevice(deviceId = "usb0:1", physicalDeviceId = "usb0", portIndex = 1, portCount = 2)
        )

        assertEquals("usb0:0", resolveSelectedDeviceId(devices, currentSelectedDeviceId = "missing"))
    }

    private fun locateRepoRoot(): File {
        val startDir = System.getProperty("user.dir") ?: error("user.dir is not available")
        var current: File? = File(startDir)
        repeat(5) {
            if (current?.resolve("settings.gradle.kts")?.exists() == true) {
                return current!!
            }
            current = current?.parentFile
        }
        error("Unable to locate repository root from ${System.getProperty("user.dir")}")
    }

    private fun testDevice(
        hasPermission: Boolean = true,
        deviceId: String = "usb0",
        physicalDeviceId: String = deviceId,
        portIndex: Int = 0,
        portCount: Int = 1
    ) = com.example.androidmotty.usb.UsbSerialDevice(
        deviceId = deviceId,
        physicalDeviceId = physicalDeviceId,
        portIndex = portIndex,
        portCount = portCount,
        displayName = "USB Serial",
        vendorId = 0x1234,
        productId = 0x5678,
        hasPermission = hasPermission
    )

    private fun testProject(
        chip: String = "bl616",
        family: String? = "bouffalo",
        isFlashReady: Boolean = true
    ) = ProjectSummary(
        id = "project",
        name = "project",
        chip = chip,
        family = family,
        erase = "segment",
        baudRate = 115200,
        packageInfo = ProjectPackageSummary(
            available = true,
            filename = "project.zip",
            reason = ""
        ),
        isFlashReady = isFlashReady,
        firmware = emptyList(),
        firmwareCount = 0
    )
}

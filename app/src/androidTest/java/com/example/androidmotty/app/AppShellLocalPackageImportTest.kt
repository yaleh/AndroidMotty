package com.example.androidmotty.app

import com.example.androidmotty.app.flash.FlashProjectSelection
import com.example.androidmotty.app.flash.LocalFlashPackage
import com.example.androidmotty.app.flash.LocalFlashPackageException
import com.example.androidmotty.app.flash.LocalFlashPackageImporter
import com.example.androidmotty.app.flash.LocalFlashPackageUiState
import com.example.androidmotty.app.shell.AppShell
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppShellLocalPackageImportTest {
    @Test
    fun resolveLocalPackageImportResultPreservesCurrentSelectionWhenPickerIsCancelled() = runTest {
        val current = FlashProjectSelection.Remote("webesp")

        val resolved = AppShell.resolveLocalPackageImportResult(
            currentSelection = current,
            pickedUri = null,
            importer = FakeLocalFlashPackageImporter { error("importer should not run") }
        )

        assertEquals(current, resolved)
    }

    @Test
    fun resolveLocalPackageImportResultReturnsReadyLocalSelectionWhenImportSucceeds() = runTest {
        val imported = testLocalFlashPackage()

        val resolved = AppShell.resolveLocalPackageImportResult(
            currentSelection = FlashProjectSelection.Remote("webesp"),
            pickedUri = Uri.parse("content://motty/webesp-firmware.zip"),
            importer = FakeLocalFlashPackageImporter { imported }
        )

        assertEquals(
            FlashProjectSelection.Local(LocalFlashPackageUiState.Ready(imported)),
            resolved
        )
    }

    @Test
    fun resolveLocalPackageImportResultReturnsInvalidLocalSelectionWhenImportFails() = runTest {
        val resolved = AppShell.resolveLocalPackageImportResult(
            currentSelection = FlashProjectSelection.Remote("webesp"),
            pickedUri = Uri.parse("content://motty/broken.zip"),
            importer = FakeLocalFlashPackageImporter {
                throw LocalFlashPackageException("Missing firmware.json")
            }
        )

        assertTrue(resolved is FlashProjectSelection.Local)
        val state = (resolved as FlashProjectSelection.Local).packageState
        assertEquals(
            LocalFlashPackageUiState.Invalid(
                packageName = "broken.zip",
                message = "Missing firmware.json"
            ),
            state
        )
    }
}

private class FakeLocalFlashPackageImporter(
    private val importBlock: suspend (Uri) -> LocalFlashPackage
) : LocalFlashPackageImporter {
    override suspend fun import(uri: Uri): LocalFlashPackage = importBlock(uri)
}

private fun testLocalFlashPackage(): LocalFlashPackage {
    return LocalFlashPackage(
        packageName = "webesp-firmware.zip",
        projectName = "webesp",
        chip = "bl616",
        erase = "segment",
        baudRate = 2_000_000,
        firmware = emptyList(),
        assets = com.example.androidmotty.data.api.DownloadedFirmwareAssets(
            projectId = "webesp",
            chip = "bl616",
            segments = emptyList(),
            flashPara = byteArrayOf(0x11)
        )
    )
}

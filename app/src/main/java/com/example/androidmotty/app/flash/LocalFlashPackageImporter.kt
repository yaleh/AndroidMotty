package com.example.androidmotty.app.flash

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface LocalFlashPackageImporter {
    suspend fun import(uri: Uri): LocalFlashPackage
}

class AndroidLocalFlashPackageImporter(
    private val contentResolver: ContentResolver,
    private val importRootDir: File,
    private val parser: LocalFlashPackageParser
) : LocalFlashPackageImporter {
    override suspend fun import(uri: Uri): LocalFlashPackage = withContext(Dispatchers.IO) {
        importRootDir.mkdirs()
        val displayName = resolveDisplayName(uri)
        val importedFile = importRootDir.resolve(displayName)
        val bytes = contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: throw LocalFlashPackageException("Unable to read selected package")
        importedFile.writeBytes(bytes)
        parser.parse(displayName, bytes)
    }

    private fun resolveDisplayName(uri: Uri): String {
        val fromCursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                } else {
                    null
                }
            }
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        val rawName = fromCursor ?: fallback ?: "local-package.zip"
        return sanitizeFilename(rawName)
    }

    private fun sanitizeFilename(rawName: String): String {
        val cleaned = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.isBlank()) "local-package.zip" else cleaned
    }
}

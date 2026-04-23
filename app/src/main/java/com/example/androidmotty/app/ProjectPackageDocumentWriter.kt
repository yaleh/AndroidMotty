package com.example.androidmotty.app

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SavedProjectPackageDocument(
    val destinationUri: Uri,
    val displayName: String
)

interface ProjectPackageDocumentWriter {
    suspend fun write(destinationUri: Uri, filename: String, bytes: ByteArray): SavedProjectPackageDocument
}

class AndroidProjectPackageDocumentWriter(
    private val contentResolver: ContentResolver
) : ProjectPackageDocumentWriter {
    override suspend fun write(
        destinationUri: Uri,
        filename: String,
        bytes: ByteArray
    ): SavedProjectPackageDocument = withContext(Dispatchers.IO) {
        val output = contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Unable to open destination document")
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
        SavedProjectPackageDocument(
            destinationUri = destinationUri,
            displayName = resolveDisplayName(destinationUri, filename)
        )
    }

    private fun resolveDisplayName(destinationUri: Uri, fallback: String): String {
        return contentResolver.query(destinationUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                } else {
                    null
                }
            }
            ?: fallback
    }
}

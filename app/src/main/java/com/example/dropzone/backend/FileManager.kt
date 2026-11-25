package com.example.dropzone.backend

import android.content.Context
import android.webkit.MimeTypeMap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class FileManager(context: Context) {

    companion object {
        const val MAX_FILE_SIZE = 25L * 1024 * 1024
    }

    private val storageDirectory = File(
        context.filesDir,
        "dropzone_files"
    ).apply {
        mkdirs()
    }

    private val sharedFiles = mutableListOf<SharedFile>()

    @Synchronized
    fun saveFile(
        temporaryFile: File,
        originalName: String,
        sessionId: String
    ): SharedFile {

        require(temporaryFile.isFile) {
            "Uploaded file is missing."
        }

        require(temporaryFile.length() <= MAX_FILE_SIZE) {
            "File exceeds the 25 MiB size limit."
        }

        val safeName = originalName
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()

        require(safeName.isNotBlank() &&
                safeName != "." &&
                safeName != ".." &&
                safeName.none { it.isISOControl() }) {
            "Invalid filename."
        }

        val fileId = UUID.randomUUID().toString()
        val destination = File(storageDirectory, fileId)

        try {
            temporaryFile.copyTo(destination, overwrite = false)

            val sharedFile = SharedFile(
                id = fileId,
                name = safeName,
                size = destination.length(),
                mimeType = getMimeType(safeName),
                uploadedAt = getCurrentTimestamp(),
                sessionId = sessionId,
                storagePath = destination.absolutePath
            )

            sharedFiles.add(sharedFile)

            return sharedFile

        } catch (e: Exception) {
            destination.delete()
            throw e
        }
    }

    @Synchronized
    fun getFiles(sessionId: String): List<SharedFile> {
        return sharedFiles
            .filter { it.sessionId == sessionId }
            .sortedByDescending { it.uploadedAt }
    }

    @Synchronized
    fun getFile(
        fileId: String,
        sessionId: String
    ): SharedFile? {
        return sharedFiles.find {
            it.id == fileId && it.sessionId == sessionId
        }
    }

    private fun getMimeType(fileName: String): String {
        val extension = fileName
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)

        return MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
    }

    private fun getCurrentTimestamp(): String {
        val formatter = SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            Locale.US
        )

        formatter.timeZone = TimeZone.getTimeZone("UTC")

        return formatter.format(Date())
    }
}
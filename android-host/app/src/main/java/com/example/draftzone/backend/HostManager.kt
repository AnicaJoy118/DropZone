
package com.example.draftzone.backend

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

class HostManager(
    private val sessionManager: SessionManager,
    private val fileManager: FileManager,
    private val linkManager: LinkManager
) {

    // =========================
    // SESSION MANAGEMENT
    // =========================

    fun startSession(
        name: String,
        password: String
    ): Boolean {
        return sessionManager.startSession(name, password)
    }

    fun stopSession() {
        synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()

            sessionManager.stopSession()

            if (sessionId != null) {
                fileManager.clearSession(sessionId)
                linkManager.clearSession(sessionId)
            }
        }
    }

    fun isSessionActive(): Boolean {
        return sessionManager.isSessionActive()
    }

    fun getSessionName(): String? {
        return sessionManager.getSessionName()
    }

    // =========================
    // CURRENT SESSION
    // =========================

    fun getCurrentFiles(): List<SharedFile> {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized emptyList()

            fileManager.getFiles(sessionId)
        }
    }

    fun getCurrentLinks(): List<SharedLink> {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized emptyList()

            linkManager.getLinks(sessionId)
        }
    }

    fun removeFileFromSession(fileId: String): Boolean {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized false

            fileManager.removeFromSession(fileId, sessionId)
        }
    }

    fun removeLinkFromSession(linkId: String): Boolean {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized false

            linkManager.removeFromSession(linkId, sessionId)
        }
    }

    // Share a file selected from the Host's device
    fun shareLocalFile(
        context: Context,
        uri: Uri
    ): SharedFile? {

        val sessionId = sessionManager.getSessionId()
            ?: return null

        val resolver = context.contentResolver

        var fileName = "shared-file"
        var fileSize: Long? = null

        resolver.query(
            uri,
            arrayOf(
                OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE
            ),
            null,
            null,
            null
        )?.use { cursor ->

            if (cursor.moveToFirst()) {

                val nameIndex = cursor.getColumnIndex(
                    OpenableColumns.DISPLAY_NAME
                )

                val sizeIndex = cursor.getColumnIndex(
                    OpenableColumns.SIZE
                )

                if (nameIndex >= 0) {
                    fileName = cursor.getString(nameIndex)
                        ?: "shared-file"
                }

                if (sizeIndex >= 0 &&
                    !cursor.isNull(sizeIndex)
                ) {
                    fileSize = cursor.getLong(sizeIndex)
                }
            }
        }

        require(
            fileSize == null ||
                    fileSize!! <= FileManager.MAX_FILE_SIZE
        ) {
            "File exceeds the 25 MiB size limit."
        }

        val temporaryFile = File.createTempFile(
            "host_upload_",
            ".tmp",
            context.cacheDir
        )

        try {
            val inputStream = resolver.openInputStream(uri)
                ?: throw IllegalArgumentException(
                    "Unable to open selected file."
                )

            inputStream.use { input ->

                temporaryFile.outputStream().use { output ->

                    val buffer = ByteArray(8192)
                    var totalBytes = 0L

                    while (true) {
                        val bytesRead = input.read(buffer)

                        if (bytesRead == -1) break

                        totalBytes += bytesRead

                        require(
                            totalBytes <= FileManager.MAX_FILE_SIZE
                        ) {
                            "File exceeds the 25 MiB size limit."
                        }

                        output.write(buffer, 0, bytesRead)
                    }
                }
            }

            return synchronized(sessionManager) {

                if (sessionManager.getSessionId() != sessionId) {
                    return@synchronized null
                }

                fileManager.saveFile(
                    temporaryFile,
                    fileName,
                    sessionId
                )
            }

        } finally {
            temporaryFile.delete()
        }
    }

    // Share a link directly from the Host app
    fun shareLocalLink(
        title: String,
        url: String
    ): SharedLink? {

        return synchronized(sessionManager) {

            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized null

            linkManager.saveLink(
                title,
                url,
                sessionId
            )
        }
    }

    // =========================
    // SAVED ITEMS
    // =========================

    fun getSavedFiles(): List<SavedFile> {
        return fileManager.getSavedFiles()
    }

    // Export a saved file to a user-selected destination
    fun exportSavedFile(
        context: Context,
        savedId: String,
        destinationUri: Uri
    ): Boolean {

        val savedFile = fileManager.getSavedFile(savedId)
            ?: return false

        val sourceFile = File(savedFile.storagePath)

        if (!sourceFile.isFile) {
            return false
        }

        sourceFile.inputStream().use { input ->

            val outputStream = context.contentResolver
                .openOutputStream(destinationUri, "wt")
                ?: return false

            outputStream.use { output ->
                input.copyTo(output)
            }
        }

        return true
    }

    fun getSavedLinks(): List<SavedLink> {
        return linkManager.getSavedLinks()
    }

    fun shareSavedFile(savedId: String): SharedFile? {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized null

            fileManager.shareToSession(savedId, sessionId)
        }
    }

    fun shareSavedLink(savedId: String): SharedLink? {
        return synchronized(sessionManager) {
            val sessionId = sessionManager.getSessionId()
                ?: return@synchronized null

            linkManager.shareToSession(savedId, sessionId)
        }
    }

    fun deleteSavedFile(savedId: String): Boolean {
        return synchronized(sessionManager) {
            fileManager.deleteSavedFile(savedId)
        }
    }

    fun deleteSavedLink(savedId: String): Boolean {
        return synchronized(sessionManager) {
            linkManager.deleteSavedLink(savedId)
        }
    }
}

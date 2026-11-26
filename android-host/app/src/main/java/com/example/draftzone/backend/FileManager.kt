
package com.example.draftzone.backend

import android.content.Context
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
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

    private val metadataStorage = MetadataStorage(context)

    private val savedFiles = mutableListOf<SavedFile>()
    private val sharedFiles = mutableListOf<SharedFile>()

    init {
        loadSavedFiles()

        if (metadataStorage.hasFilesMetadata()) {
            cleanupOrphanFiles()
        }
    }

    // Load previously saved file metadata
    private fun loadSavedFiles() {
        val data = metadataStorage.loadFiles()

        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val id = item.getString("id")

            require(UUID.fromString(id).toString() == id) {
                "Invalid saved file ID."
            }

            val storedFile = File(storageDirectory, id)

            if (storedFile.isFile) {
                savedFiles.add(
                    SavedFile(
                        id = id,
                        name = item.getString("name"),
                        size = storedFile.length(),
                        mimeType = item.getString("mimeType"),
                        savedAt = item.getString("savedAt"),
                        storagePath = storedFile.absolutePath
                    )
                )
            }
        }
    }

    // Persist saved file metadata
    private fun persistSavedFiles(files: List<SavedFile>) {
        val data = JSONArray()

        files.forEach { file ->
            data.put(
                JSONObject().apply {
                    put("id", file.id)
                    put("name", file.name)
                    put("size", file.size)
                    put("mimeType", file.mimeType)
                    put("savedAt", file.savedAt)
                }
            )
        }

        metadataStorage.saveFiles(data)
    }

    // Save an uploaded file and share it in the active session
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

        require(
            safeName.isNotBlank() &&
                    safeName != "." &&
                    safeName != ".." &&
                    safeName.none { it.isISOControl() }
        ) {
            "Invalid filename."
        }

        val savedId = UUID.randomUUID().toString()
        val destination = File(storageDirectory, savedId)

        val savedFile: SavedFile

        try {
            temporaryFile.copyTo(
                destination,
                overwrite = false
            )

            savedFile = SavedFile(
                id = savedId,
                name = safeName,
                size = destination.length(),
                mimeType = getMimeType(safeName),
                savedAt = getCurrentTimestamp(),
                storagePath = destination.absolutePath
            )

            persistSavedFiles(savedFiles + savedFile)

        } catch (e: Exception) {
            destination.delete()
            throw e
        }

        savedFiles.add(savedFile)

        val sharedFile = createSharedFile(
            savedFile,
            sessionId
        )

        sharedFiles.add(sharedFile)

        return sharedFile
    }

    // Retrieve files shared in a specific session
    @Synchronized
    fun getFiles(sessionId: String): List<SharedFile> {
        return sharedFiles
            .filter { it.sessionId == sessionId }
            .sortedByDescending { it.uploadedAt }
    }

    // Retrieve a specific file from a session
    @Synchronized
    fun getFile(
        fileId: String,
        sessionId: String
    ): SharedFile? {
        return sharedFiles.find {
            it.id == fileId &&
                    it.sessionId == sessionId
        }
    }

    // Retrieve all permanently saved files
    @Synchronized
    fun getSavedFiles(): List<SavedFile> {
        return savedFiles.sortedByDescending {
            it.savedAt
        }
    }

    // Retrieve a specific saved file
    @Synchronized
    fun getSavedFile(savedId: String): SavedFile? {
        return savedFiles.find {
            it.id == savedId
        }
    }

    // Remove a file from a session without deleting it
    @Synchronized
    fun removeFromSession(
        fileId: String,
        sessionId: String
    ): Boolean {
        return sharedFiles.removeAll {
            it.id == fileId &&
                    it.sessionId == sessionId
        }
    }

    // Share a previously saved file in a session
    @Synchronized
    fun shareToSession(
        savedId: String,
        sessionId: String
    ): SharedFile? {

        val savedFile = getSavedFile(savedId)
            ?: return null

        if (!File(savedFile.storagePath).isFile) {
            return null
        }

        // Avoid sharing the same saved file twice
        // in the same session
        val existingFile = sharedFiles.find {
            it.savedId == savedId &&
                    it.sessionId == sessionId
        }

        if (existingFile != null) {
            return existingFile
        }

        val sharedFile = createSharedFile(
            savedFile,
            sessionId
        )

        sharedFiles.add(sharedFile)

        return sharedFile
    }

    // Permanently delete a saved file
    @Synchronized
    fun deleteSavedFile(savedId: String): Boolean {

        val savedFile = getSavedFile(savedId)
            ?: return false

        val updatedFiles = savedFiles.filter {
            it.id != savedId
        }

        // Remove persistent metadata first
        persistSavedFiles(updatedFiles)

        savedFiles.removeAll {
            it.id == savedId
        }

        // Remove all session references
        sharedFiles.removeAll {
            it.savedId == savedId
        }

        val storedFile = File(savedFile.storagePath)

        return !storedFile.exists() || storedFile.delete()
    }

    // Clear temporary sharing records when a session ends
    @Synchronized
    fun clearSession(sessionId: String) {
        sharedFiles.removeAll {
            it.sessionId == sessionId
        }
    }

    // Remove stored files that have no saved metadata
    @Synchronized
    fun cleanupOrphanFiles(): Int {

        val validIds = savedFiles.map {
            it.id
        }.toSet()

        val storedFiles = storageDirectory.listFiles()
            ?: return 0

        var deletedCount = 0

        storedFiles.forEach { file ->

            val isValidUuid = try {
                UUID.fromString(file.name).toString() == file.name
            } catch (e: IllegalArgumentException) {
                false
            }

            if (
                file.isFile &&
                isValidUuid &&
                file.name !in validIds
            ) {
                if (file.delete()) {
                    deletedCount++
                }
            }
        }

        return deletedCount
    }

    // Create a new session-specific sharing record
    private fun createSharedFile(
        savedFile: SavedFile,
        sessionId: String
    ): SharedFile {

        return SharedFile(
            id = UUID.randomUUID().toString(),
            name = savedFile.name,
            size = savedFile.size,
            mimeType = savedFile.mimeType,
            uploadedAt = getCurrentTimestamp(),
            sessionId = sessionId,
            storagePath = savedFile.storagePath,
            savedId = savedFile.id
        )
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

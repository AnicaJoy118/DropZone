package com.example.draftzone.backend

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import java.io.File

class MetadataStorage(context: Context) {

    private val metadataDirectory = File(
        context.filesDir,
        "dropzone_metadata"
    ).apply {
        mkdirs()
    }

    private val filesMetadata = AtomicFile(
        File(metadataDirectory, "files.json")
    )

    private val linksMetadata = AtomicFile(
        File(metadataDirectory, "links.json")
    )

    @Synchronized
    fun hasFilesMetadata(): Boolean {
        return filesMetadata.baseFile.isFile
    }

    @Synchronized
    fun loadFiles(): JSONArray {
        return readMetadata(filesMetadata)
    }

    @Synchronized
    fun saveFiles(data: JSONArray) {
        writeMetadata(filesMetadata, data)
    }

    @Synchronized
    fun loadLinks(): JSONArray {
        return readMetadata(linksMetadata)
    }

    @Synchronized
    fun saveLinks(data: JSONArray) {
        writeMetadata(linksMetadata, data)
    }

    private fun readMetadata(
        metadataFile: AtomicFile
    ): JSONArray {

        if (!metadataFile.baseFile.exists() &&
            !File(metadataFile.baseFile.path + ".bak").exists()
        ) {
            return JSONArray()
        }

        val content = metadataFile.openRead()
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        return JSONArray(content)
    }

    private fun writeMetadata(
        metadataFile: AtomicFile,
        data: JSONArray
    ) {
        val outputStream = metadataFile.startWrite()

        try {
            outputStream.write(
                data.toString().toByteArray(Charsets.UTF_8)
            )

            metadataFile.finishWrite(outputStream)

        } catch (e: Exception) {
            metadataFile.failWrite(outputStream)
            throw e
        }
    }
}
package com.example.draftzone.backend

import android.content.Context
import android.net.Uri
import java.net.Inet4Address
import java.net.NetworkInterface

class DropZoneBackend(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        const val SERVER_PORT = 8080
    }

    // Initialize backend components
    private val sessionManager = SessionManager()
    private val fileManager = FileManager(appContext)
    private val linkManager = LinkManager(appContext)
    private val websiteManager = WebsiteManager(appContext)

    private val hostManager = HostManager(
        sessionManager,
        fileManager,
        linkManager
    )

    private var server: DropZoneServer? = null

    // =========================
    // SERVER AND SESSION
    // =========================

    @Synchronized
    fun startSession(name: String, password: String): Boolean {

        if (server != null || hostManager.isSessionActive()) {
            return false
        }

        if (!hostManager.startSession(name, password)) {
            return false
        }

        var newServer: DropZoneServer? = null

        try {
            newServer = DropZoneServer(
                SERVER_PORT,
                sessionManager,
                fileManager,
                linkManager,
                websiteManager
            )

            newServer.start()
            server = newServer

            return true

        } catch (e: Exception) {
            hostManager.stopSession()
            newServer?.stop()
            server = null

            throw e
        }
    }

    @Synchronized
    fun stopSession() {
        hostManager.stopSession()

        try {
            server?.stop()
        } finally {
            server = null
        }
    }

    @Synchronized
    fun isSessionActive(): Boolean {
        return server != null && hostManager.isSessionActive()
    }

    fun getSessionName(): String? {
        return hostManager.getSessionName()
    }

    @Synchronized
    fun getServerUrl(): String? {

        if (!isSessionActive()) {
            return null
        }

        val ipAddress = getLocalIpAddress() ?: return null

        return "http://$ipAddress:$SERVER_PORT"
    }

    private fun getLocalIpAddress(): String? {

        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()

            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()

                if (!networkInterface.isUp ||
                    networkInterface.isLoopback
                ) {
                    continue
                }

                val addresses = networkInterface.inetAddresses

                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()

                    if (address is Inet4Address &&
                        !address.isLoopbackAddress &&
                        address.isSiteLocalAddress
                    ) {
                        return address.hostAddress
                    }
                }
            }

            null

        } catch (e: Exception) {
            null
        }
    }

    // =========================
    // CURRENT SESSION ITEMS
    // =========================

    fun getCurrentFiles(): List<SharedFile> {
        return hostManager.getCurrentFiles()
    }

    fun getCurrentLinks(): List<SharedLink> {
        return hostManager.getCurrentLinks()
    }

    fun removeFileFromSession(fileId: String): Boolean {
        return hostManager.removeFileFromSession(fileId)
    }

    fun removeLinkFromSession(linkId: String): Boolean {
        return hostManager.removeLinkFromSession(linkId)
    }

    // =========================
    // SAVED ITEMS
    // =========================

    fun getSavedFiles(): List<SavedFile> {
        return hostManager.getSavedFiles()
    }

    fun exportSavedFile(
        savedId: String,
        destinationUri: Uri
    ): Boolean {
        return hostManager.exportSavedFile(
            appContext,
            savedId,
            destinationUri
        )
    }

    fun getSavedLinks(): List<SavedLink> {
        return hostManager.getSavedLinks()
    }

    fun shareSavedFile(savedId: String): SharedFile? {
        return hostManager.shareSavedFile(savedId)
    }

    fun shareSavedLink(savedId: String): SharedLink? {
        return hostManager.shareSavedLink(savedId)
    }

    fun deleteSavedFile(savedId: String): Boolean {
        return hostManager.deleteSavedFile(savedId)
    }

    fun deleteSavedLink(savedId: String): Boolean {
        return hostManager.deleteSavedLink(savedId)
    }

    // =========================
    // HOST FILE AND LINK SHARING
    // =========================

    fun shareLocalFile(uri: Uri): SharedFile? {
        return hostManager.shareLocalFile(appContext, uri)
    }

    fun shareLocalLink(title: String, url: String): SharedLink? {
        return hostManager.shareLocalLink(title, url)
    }
}

package com.example.draftzone.backend

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class LinkManager(context: Context) {

    private val metadataStorage = MetadataStorage(context)

    private val savedLinks = mutableListOf<SavedLink>()
    private val sharedLinks = mutableListOf<SharedLink>()

    init {
        loadSavedLinks()
    }

    // Load previously saved link metadata
    private fun loadSavedLinks() {
        val data = metadataStorage.loadLinks()

        for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val id = item.getString("id")
            val url = item.getString("url")

            require(UUID.fromString(id).toString() == id) {
                "Invalid saved link ID."
            }

            require(isValidUrl(url)) {
                "Invalid saved link URL."
            }

            savedLinks.add(
                SavedLink(
                    id = id,
                    title = item.getString("title"),
                    url = url,
                    savedAt = item.getString("savedAt")
                )
            )
        }
    }

    // Persist saved link metadata
    private fun persistSavedLinks(links: List<SavedLink>) {
        val data = JSONArray()

        links.forEach { link ->
            data.put(
                JSONObject().apply {
                    put("id", link.id)
                    put("title", link.title)
                    put("url", link.url)
                    put("savedAt", link.savedAt)
                }
            )
        }

        metadataStorage.saveLinks(data)
    }

    // Save a link and share it in the active session
    @Synchronized
    fun saveLink(
        title: String,
        url: String,
        sessionId: String
    ): SharedLink {

        val cleanUrl = url.trim()

        require(cleanUrl.isNotBlank()) {
            "URL is required."
        }

        require(isValidUrl(cleanUrl)) {
            "A valid HTTP or HTTPS URL is required."
        }

        val cleanTitle = title.trim().ifBlank {
            cleanUrl
        }

        val savedLink = SavedLink(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            url = cleanUrl,
            savedAt = getCurrentTimestamp()
        )

        persistSavedLinks(savedLinks + savedLink)

        savedLinks.add(savedLink)

        val sharedLink = createSharedLink(
            savedLink,
            sessionId
        )

        sharedLinks.add(sharedLink)

        return sharedLink
    }

    // Retrieve links shared in a specific session
    @Synchronized
    fun getLinks(sessionId: String): List<SharedLink> {
        return sharedLinks
            .filter { it.sessionId == sessionId }
            .sortedByDescending { it.sharedAt }
    }

    // Retrieve a specific link from a session
    @Synchronized
    fun getLink(
        linkId: String,
        sessionId: String
    ): SharedLink? {
        return sharedLinks.find {
            it.id == linkId &&
                    it.sessionId == sessionId
        }
    }

    // Retrieve all permanently saved links
    @Synchronized
    fun getSavedLinks(): List<SavedLink> {
        return savedLinks.sortedByDescending {
            it.savedAt
        }
    }

    // Retrieve a specific saved link
    @Synchronized
    fun getSavedLink(savedId: String): SavedLink? {
        return savedLinks.find {
            it.id == savedId
        }
    }

    // Remove a link from a session without deleting it
    @Synchronized
    fun removeFromSession(
        linkId: String,
        sessionId: String
    ): Boolean {
        return sharedLinks.removeAll {
            it.id == linkId &&
                    it.sessionId == sessionId
        }
    }

    // Share a previously saved link in a session
    @Synchronized
    fun shareToSession(
        savedId: String,
        sessionId: String
    ): SharedLink? {

        val savedLink = getSavedLink(savedId)
            ?: return null

        // Avoid sharing the same saved link twice
        // in the same session
        val existingLink = sharedLinks.find {
            it.savedId == savedId &&
                    it.sessionId == sessionId
        }

        if (existingLink != null) {
            return existingLink
        }

        val sharedLink = createSharedLink(
            savedLink,
            sessionId
        )

        sharedLinks.add(sharedLink)

        return sharedLink
    }

    // Permanently delete a saved link
    @Synchronized
    fun deleteSavedLink(savedId: String): Boolean {

        if (getSavedLink(savedId) == null) {
            return false
        }

        val updatedLinks = savedLinks.filter {
            it.id != savedId
        }

        // Remove persistent metadata
        persistSavedLinks(updatedLinks)

        savedLinks.removeAll {
            it.id == savedId
        }

        // Remove all session references
        sharedLinks.removeAll {
            it.savedId == savedId
        }

        return true
    }

    // Clear temporary sharing records when a session ends
    @Synchronized
    fun clearSession(sessionId: String) {
        sharedLinks.removeAll {
            it.sessionId == sessionId
        }
    }

    // Create a new session-specific sharing record
    private fun createSharedLink(
        savedLink: SavedLink,
        sessionId: String
    ): SharedLink {

        return SharedLink(
            id = UUID.randomUUID().toString(),
            title = savedLink.title,
            url = savedLink.url,
            sharedAt = getCurrentTimestamp(),
            sessionId = sessionId,
            savedId = savedLink.id
        )
    }

    private fun isValidUrl(url: String): Boolean {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)

            (scheme == "http" || scheme == "https") &&
                    !uri.host.isNullOrBlank() &&
                    uri.userInfo == null &&
                    (uri.port == -1 || uri.port in 1..65535)

        } catch (e: Exception) {
            false
        }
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

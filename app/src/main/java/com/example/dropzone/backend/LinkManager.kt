package com.example.dropzone.backend

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class LinkManager {

    private val sharedLinks = mutableListOf<SharedLink>()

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

        val sharedLink = SharedLink(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            url = cleanUrl,
            sharedAt = getCurrentTimestamp(),
            sessionId = sessionId
        )

        sharedLinks.add(sharedLink)

        return sharedLink
    }

    @Synchronized
    fun getLinks(sessionId: String): List<SharedLink> {
        return sharedLinks
            .filter { it.sessionId == sessionId }
            .sortedByDescending { it.sharedAt }
    }

    @Synchronized
    fun getLink(
        linkId: String,
        sessionId: String
    ): SharedLink? {
        return sharedLinks.find {
            it.id == linkId && it.sessionId == sessionId
        }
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
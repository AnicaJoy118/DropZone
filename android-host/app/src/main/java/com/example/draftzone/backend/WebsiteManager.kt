
package com.example.draftzone.backend

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale

class WebsiteManager(context: Context) {
    private val assets = context.applicationContext.assets

    // Serve website files from Android assets
    fun serveWebsite(uri: String): NanoHTTPD.Response {

        val path = if (uri == "/") {
            "index.html"
        } else {
            uri.removePrefix("/")
        }

        // Prevent unsafe file paths
        if (!isSafePath(path)) {
            return NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.FORBIDDEN,
                NanoHTTPD.MIME_PLAINTEXT,
                "Access denied."
            )
        }

        return try {

            val inputStream = assets.open("website/$path")

            NanoHTTPD.newChunkedResponse(
                NanoHTTPD.Response.Status.OK,
                getMimeType(path),
                inputStream
            ).apply {
                addHeader("X-Content-Type-Options", "nosniff")
                addHeader("Cache-Control", "no-cache")
            }

        } catch (e: FileNotFoundException) {

            NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.NOT_FOUND,
                NanoHTTPD.MIME_PLAINTEXT,
                "Website file not found."
            )

        } catch (e: IOException) {

            NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.INTERNAL_ERROR,
                NanoHTTPD.MIME_PLAINTEXT,
                "Unable to load website file."
            )
        }
    }

    // Validate requested website paths
    private fun isSafePath(path: String): Boolean {

        if (
            path.isBlank() ||
            path.contains('\\') ||
            path.contains('%') ||
            path.any { it.isISOControl() }
        ) {
            return false
        }

        return path.split('/').none {
            it.isEmpty() || it == "." || it == ".."
        }
    }

    // Determine the correct content type
    private fun getMimeType(path: String): String {

        val extension = path
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)

        return when (extension) {

            "html", "htm" -> "text/html; charset=UTF-8"
            "css" -> "text/css; charset=UTF-8"
            "js", "mjs" -> "application/javascript; charset=UTF-8"
            "json" -> "application/json; charset=UTF-8"
            "txt" -> "text/plain; charset=UTF-8"

            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "webp" -> "image/webp"
            "ico" -> "image/x-icon"

            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"

            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"

            "pdf" -> "application/pdf"

            else -> "application/octet-stream"
        }
    }
}

package com.example.dropzone.backend

import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import org.json.JSONException
import org.json.JSONArray
import java.io.File
import java.net.URLEncoder

class DropZoneServer(
    port: Int = 8080,
    private val sessionManager: SessionManager,
    private val fileManager: FileManager,
    private val linkManager: LinkManager,
    private val websiteManager: WebsiteManager
) : NanoHTTPD(port) {

    private val payloadTooLargeStatus =
        object : Response.IStatus {

            override fun getRequestStatus(): Int {
                return 413
            }

            override fun getDescription(): String {
                return "413 Payload Too Large"
            }
        }

    override fun serve(session: IHTTPSession): Response {
        return when {
            session.uri == "/api/session/join" &&
                    session.method == Method.POST -> {
                handleJoinSession(session)
            }

            // Temporary protected endpoint for testing
            session.uri == "/api/test/auth" &&
                    session.method == Method.GET -> {

                val authError = authenticate(session)

                if (authError != null) {
                    authError
                } else {
                    val response = JSONObject().apply {
                        put("success", true)
                        put("message", "Access granted.")
                    }

                    jsonResponse(Response.Status.OK, response)
                }
            }

            session.uri == "/api/files" &&
                    session.method == Method.GET -> {
                handleGetFiles(session)
            }

            // File upload endpoint
            session.uri == "/api/upload" &&
                    session.method == Method.POST -> {
                handleUpload(session)
            }

            // File download endpoint
            session.uri.matches(
                Regex("^/api/files/[^/]+/download$")
            ) && session.method == Method.GET -> {
                handleDownload(session)
            }

            // Link listing endpoint
            session.uri == "/api/links" &&
                    session.method == Method.GET -> {
                handleGetLinks(session)
            }

            // Link sharing endpoint
            session.uri == "/api/links" &&
                    session.method == Method.POST -> {
                handleShareLink(session)
            }

            // Serve static website files
            session.method == Method.GET &&
                    session.uri != "/api" &&
                    !session.uri.startsWith("/api/") -> {

                websiteManager.serveWebsite(session.uri)
            }

            else -> {
                errorResponse(
                    Response.Status.NOT_FOUND,
                    "Endpoint not found."
                )
            }
        }
    }

    private fun handleJoinSession(session: IHTTPSession): Response {
        return try {
            val body = HashMap<String, String>()
            session.parseBody(body)

            val request = JSONObject(body["postData"] ?: "{}")
            val password = request.optString("password", "")

            if (password.isBlank()) {
                return errorResponse(
                    Response.Status.BAD_REQUEST,
                    "Password is required."
                )
            }

            synchronized(sessionManager) {
                if (!sessionManager.isSessionActive()) {
                    return errorResponse(
                        Response.Status.CONFLICT,
                        "No active session."
                    )
                }

                val token = sessionManager.joinSession(password)
                    ?: return errorResponse(
                        Response.Status.UNAUTHORIZED,
                        "Incorrect password."
                    )

                val response = JSONObject().apply {
                    put("success", true)
                    put("message", "Successfully joined the session.")
                    put("sessionName", sessionManager.getSessionName())
                    put("token", token)
                }

                jsonResponse(Response.Status.OK, response)
            }

        } catch (e: JSONException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                "Invalid JSON request."
            )
        } catch (e: Exception) {
            errorResponse(
                Response.Status.INTERNAL_ERROR,
                "Unable to process request."
            )
        }
    }

    private fun handleGetFiles(session: IHTTPSession): Response {
        synchronized(sessionManager) {
            val authError = authenticate(session)

            if (authError != null) {
                return authError
            }

            val sessionId = sessionManager.getSessionId()
                ?: return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )

            val files = fileManager.getFiles(sessionId)
            val filesArray = JSONArray()

            files.forEach { file ->
                filesArray.put(fileToJson(file))
            }

            val response = JSONObject().apply {
                put("success", true)
                put("files", filesArray)
            }

            return jsonResponse(Response.Status.OK, response)
        }
    }

    private fun fileToJson(file: SharedFile): JSONObject {
        return JSONObject().apply {
            put("id", file.id)
            put("name", file.name)
            put("size", file.size)
            put("mimeType", file.mimeType)
            put("uploadedAt", file.uploadedAt)
            put("downloadUrl", file.downloadUrl)
        }
    }

    private fun handleUpload(session: IHTTPSession): Response {

        // Authenticate and identify the current session
        val sessionId = synchronized(sessionManager) {
            val authError = authenticate(session)

            if (authError != null) {
                return authError
            }

            sessionManager.getSessionId()
                ?: return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )
        }

        // Validate request content type
        val contentType = session.headers["content-type"] ?: ""

        if (!contentType.startsWith(
                "multipart/form-data",
                ignoreCase = true
            )) {
            return errorResponse(
                Response.Status.BAD_REQUEST,
                "Multipart form data is required."
            )
        }

        // Allow additional space for multipart headers
        val maxRequestSize =
            FileManager.MAX_FILE_SIZE + (1024L * 1024)

        val contentLength =
            session.headers["content-length"]?.toLongOrNull()

        if (contentLength == null || contentLength <= 0) {
            return errorResponse(
                Response.Status.BAD_REQUEST,
                "Valid content length is required."
            )
        }

        if (contentLength > maxRequestSize) {
            return errorResponse(
                payloadTooLargeStatus,
                "File exceeds the 25 MiB size limit."
            )
        }

        return try {
            val uploadedFiles = HashMap<String, String>()

            session.parseBody(uploadedFiles)

            val temporaryPath = uploadedFiles["file"]

            val originalName =
                session.parameters["file"]?.firstOrNull()

            if (temporaryPath.isNullOrBlank() ||
                originalName.isNullOrBlank()
            ) {
                return errorResponse(
                    Response.Status.BAD_REQUEST,
                    "No file was provided."
                )
            }

            val temporaryFile = File(temporaryPath)

            if (!temporaryFile.isFile) {
                return errorResponse(
                    Response.Status.BAD_REQUEST,
                    "Uploaded file is missing."
                )
            }

            if (temporaryFile.length() >
                FileManager.MAX_FILE_SIZE
            ) {
                return errorResponse(
                    payloadTooLargeStatus,
                    "File exceeds the 25 MiB size limit."
                )
            }

            synchronized(sessionManager) {

                // Revalidate after receiving the file
                val authError = authenticate(session)

                if (authError != null) {
                    return authError
                }

                if (sessionManager.getSessionId() != sessionId) {
                    return errorResponse(
                        Response.Status.CONFLICT,
                        "The session has changed."
                    )
                }

                val sharedFile = fileManager.saveFile(
                    temporaryFile,
                    originalName,
                    sessionId
                )

                val response = JSONObject().apply {
                    put("success", true)
                    put("message", "File uploaded successfully.")
                    put("file", fileToJson(sharedFile))
                }

                jsonResponse(
                    Response.Status.CREATED,
                    response
                )
            }

        } catch (e: IllegalArgumentException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                e.message ?: "Invalid file."
            )

        } catch (e: NanoHTTPD.ResponseException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                "Invalid upload request."
            )

        } catch (e: Exception) {
            errorResponse(
                Response.Status.INTERNAL_ERROR,
                "Unable to upload file."
            )
        }
    }

    private fun handleDownload(session: IHTTPSession): Response {
        return synchronized(sessionManager) {

            val authError = authenticate(session)

            if (authError != null) {
                return authError
            }

            val sessionId = sessionManager.getSessionId()
                ?: return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )

            // Extract the file ID from the request URL
            val fileId = session.uri
                .removePrefix("/api/files/")
                .removeSuffix("/download")

            // Find the file in the current session
            val sharedFile = fileManager.getFile(
                fileId,
                sessionId
            ) ?: return errorResponse(
                Response.Status.NOT_FOUND,
                "File not found."
            )

            val storedFile = File(sharedFile.storagePath)

            if (!storedFile.isFile) {
                return errorResponse(
                    Response.Status.NOT_FOUND,
                    "Stored file is missing."
                )
            }

            try {
                val safeName = sharedFile.name.replace(
                    Regex("[^a-zA-Z0-9._ -]"),
                    "_"
                )

                val encodedName = URLEncoder.encode(
                    sharedFile.name,
                    "UTF-8"
                ).replace("+", "%20")
                    .replace("*", "%2A")

                val response = newFixedLengthResponse(
                    Response.Status.OK,
                    sharedFile.mimeType,
                    storedFile.inputStream(),
                    storedFile.length()
                )

                response.addHeader(
                    "Content-Disposition",
                    "attachment; filename=\"$safeName\"; " +
                            "filename*=UTF-8''$encodedName"
                )

                response.addHeader(
                    "Cache-Control",
                    "no-store"
                )

                response.addHeader(
                    "X-Content-Type-Options",
                    "nosniff"
                )

                response

            } catch (e: Exception) {
                errorResponse(
                    Response.Status.INTERNAL_ERROR,
                    "Unable to download file."
                )
            }
        }
    }

    private fun handleGetLinks(session: IHTTPSession): Response {
        synchronized(sessionManager) {
            val authError = authenticate(session)

            if (authError != null) {
                return authError
            }

            val sessionId = sessionManager.getSessionId()
                ?: return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )

            val links = linkManager.getLinks(sessionId)
            val linksArray = JSONArray()

            links.forEach { link ->
                linksArray.put(linkToJson(link))
            }

            val response = JSONObject().apply {
                put("success", true)
                put("links", linksArray)
            }

            return jsonResponse(Response.Status.OK, response)
        }
    }

    private fun handleShareLink(session: IHTTPSession): Response {

        val sessionId = synchronized(sessionManager) {
            val authError = authenticate(session)

            if (authError != null) {
                return authError
            }

            sessionManager.getSessionId()
                ?: return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )
        }

        val contentType = session.headers["content-type"]
            ?.substringBefore(';')
            ?.trim()

        if (!"application/json".equals(
                contentType,
                ignoreCase = true
            )) {
            return errorResponse(
                Response.Status.BAD_REQUEST,
                "JSON request body is required."
            )
        }

        val contentLength =
            session.headers["content-length"]?.toLongOrNull()

        if (contentLength == null || contentLength <= 0) {
            return errorResponse(
                Response.Status.BAD_REQUEST,
                "Valid content length is required."
            )
        }

        if (contentLength > 64L * 1024) {
            return errorResponse(
                payloadTooLargeStatus,
                "Link request is too large."
            )
        }

        return try {
            val body = HashMap<String, String>()
            session.parseBody(body)

            val request = JSONObject(body["postData"] ?: "{}")

            val title = if (request.isNull("title")) {
                ""
            } else {
                request.opt("title") as? String
                    ?: return errorResponse(
                        Response.Status.BAD_REQUEST,
                        "Title must be a string."
                    )
            }

            val url = request.opt("url") as? String
                ?: return errorResponse(
                    Response.Status.BAD_REQUEST,
                    "URL is required and must be a string."
                )

            synchronized(sessionManager) {
                val authError = authenticate(session)

                if (authError != null) {
                    return authError
                }

                if (sessionManager.getSessionId() != sessionId) {
                    return errorResponse(
                        Response.Status.CONFLICT,
                        "The session has changed."
                    )
                }

                val sharedLink = linkManager.saveLink(
                    title,
                    url,
                    sessionId
                )

                val response = JSONObject().apply {
                    put("success", true)
                    put("message", "Link shared successfully.")
                    put("link", linkToJson(sharedLink))
                }

                jsonResponse(
                    Response.Status.CREATED,
                    response
                )
            }

        } catch (e: JSONException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                "Invalid JSON request."
            )

        } catch (e: IllegalArgumentException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                e.message ?: "Invalid link."
            )

        } catch (e: NanoHTTPD.ResponseException) {
            errorResponse(
                Response.Status.BAD_REQUEST,
                "Invalid link request."
            )

        } catch (e: Exception) {
            errorResponse(
                Response.Status.INTERNAL_ERROR,
                "Unable to share link."
            )
        }
    }

    private fun linkToJson(link: SharedLink): JSONObject {
        return JSONObject().apply {
            put("id", link.id)
            put("title", link.title)
            put("url", link.url)
            put("sharedAt", link.sharedAt)
        }
    }

    // Validates access tokens for protected endpoints
    private fun authenticate(session: IHTTPSession): Response? {
        synchronized(sessionManager) {
            if (!sessionManager.isSessionActive()) {
                return errorResponse(
                    Response.Status.CONFLICT,
                    "No active session."
                )
            }

            val authorization = session.headers["authorization"]

            if (authorization == null ||
                !authorization.startsWith("Bearer ")) {
                return errorResponse(
                    Response.Status.UNAUTHORIZED,
                    "Access token is required."
                )
            }

            val token = authorization.removePrefix("Bearer ").trim()

            if (!sessionManager.isTokenValid(token)) {
                return errorResponse(
                    Response.Status.UNAUTHORIZED,
                    "Invalid or expired access token."
                )
            }

            return null
        }
    }

    private fun jsonResponse(
        status: Response.IStatus,
        data: JSONObject
    ): Response {
        return newFixedLengthResponse(
            status,
            "application/json; charset=utf-8",
            data.toString()
        )
    }

    private fun errorResponse(
        status: Response.IStatus,
        message: String
    ): Response {
        val response = JSONObject().apply {
            put("success", false)
            put("message", message)
        }

        return jsonResponse(status, response)
    }
}
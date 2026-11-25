package com.example.dropzone.backend

import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import org.json.JSONException

class DropZoneServer(
    port: Int = 8080,
    private val sessionManager: SessionManager
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        return when {
            session.uri == "/" && session.method == Method.GET -> {
                newFixedLengthResponse(
                    Response.Status.OK,
                    MIME_PLAINTEXT,
                    "DropZone server is running!"
                )
            }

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
        status: Response.Status,
        data: JSONObject
    ): Response {
        return newFixedLengthResponse(
            status,
            "application/json; charset=utf-8",
            data.toString()
        )
    }

    private fun errorResponse(
        status: Response.Status,
        message: String
    ): Response {
        val response = JSONObject().apply {
            put("success", false)
            put("message", message)
        }

        return jsonResponse(status, response)
    }
}
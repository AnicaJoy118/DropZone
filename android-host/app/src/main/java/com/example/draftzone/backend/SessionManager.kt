package com.example.draftzone.backend

import java.util.UUID

class SessionManager {

    private var sessionName: String? = null
    private var sessionPassword: String? = null
    private var sessionId: String? = null

    private val accessTokens = mutableSetOf<String>()

    @Synchronized
    fun startSession(name: String, password: String): Boolean {
        if (sessionId != null) return false
        if (name.isBlank() || password.isBlank()) return false

        sessionName = name.trim()
        sessionPassword = password
        sessionId = UUID.randomUUID().toString()

        accessTokens.clear()

        return true
    }

    @Synchronized
    fun stopSession() {
        sessionName = null
        sessionPassword = null
        sessionId = null

        accessTokens.clear()
    }

    @Synchronized
    fun isSessionActive(): Boolean {
        return sessionId != null
    }

    @Synchronized
    fun getSessionName(): String? {
        return sessionName
    }

    @Synchronized
    fun getSessionId(): String? {
        return sessionId
    }

    @Synchronized
    fun joinSession(password: String): String? {
        if (!isSessionActive()) return null
        if (password != sessionPassword) return null

        val token = UUID.randomUUID().toString()

        accessTokens.add(token)

        return token
    }

    @Synchronized
    fun isTokenValid(token: String): Boolean {
        return isSessionActive() && accessTokens.contains(token)
    }
}
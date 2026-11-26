package com.example.draftzone.backend

data class SharedLink(
    val id: String,
    val title: String,
    val url: String,
    val sharedAt: String,
    val sessionId: String,
    val savedId: String = id
)
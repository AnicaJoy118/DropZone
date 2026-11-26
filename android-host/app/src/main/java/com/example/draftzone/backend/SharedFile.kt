package com.example.draftzone.backend

data class SharedFile(
    val id: String,
    val name: String,
    val size: Long,
    val mimeType: String,
    val uploadedAt: String,
    val sessionId: String,
    val storagePath: String,
    val savedId: String = id
) {
    val downloadUrl: String
        get() = "/api/files/$id/download"
}
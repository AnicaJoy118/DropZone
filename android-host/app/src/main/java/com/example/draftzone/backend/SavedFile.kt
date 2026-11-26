package com.example.draftzone.backend

data class SavedFile(
    val id: String,
    val name: String,
    val size: Long,
    val mimeType: String,
    val savedAt: String,
    val storagePath: String
)
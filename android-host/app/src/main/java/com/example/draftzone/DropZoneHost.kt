package com.example.draftzone

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.draftzone.backend.DropZoneBackend
import com.example.draftzone.backend.SavedFile as BackendSavedFile
import com.example.draftzone.backend.SavedLink as BackendSavedLink
import com.example.draftzone.backend.SharedFile as BackendSharedFile
import com.example.draftzone.backend.SharedLink as BackendSharedLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =====================================================================
// The only file that talks to DropZoneBackend.
// UI.kt just shows DropZoneUiState and calls DropZoneActions.
// =====================================================================

private const val REFRESH_MS = 1500L   // how often the lists and the server address are re-read

/**
 * One backend for the whole app process. It survives screen rotation, so the running
 * server is never lost or started twice when the Activity is recreated.
 */
object BackendHolder {
    @Volatile
    private var instance: DropZoneBackend? = null

    fun get(context: Context): DropZoneBackend =
        instance ?: synchronized(this) {
            instance ?: DropZoneBackend(context.applicationContext).also { instance = it }
        }
}

// ---------- backend models -> UI models ----------
private fun BackendSharedFile.toUi(serverUrl: String?) = UiFile(
    id = id,
    name = name,
    sizeBytes = size,
    link = if (serverUrl != null) serverUrl + downloadUrl else "",
    savedId = savedId,
    mimeType = mimeType,
    timestamp = uploadedAt,
    storagePath = storagePath
)

private fun BackendSharedLink.toUi() =
    UiLink(id = id, title = title, url = url, savedId = savedId)

private fun BackendSavedFile.toUi() = UiFile(
    id = id,
    name = name,
    sizeBytes = size,
    link = "",
    savedId = id,
    mimeType = mimeType,
    timestamp = savedAt,
    storagePath = storagePath
)

private fun BackendSavedLink.toUi() =
    UiLink(id = id, title = title, url = url, savedId = id)

// ---------- one read of everything the screens need ----------
private data class Snapshot(
    val on: Boolean = false,
    val url: String? = null,
    val name: String? = null,
    val files: List<UiFile> = emptyList(),
    val links: List<UiLink> = emptyList(),
    val savedFiles: List<UiFile> = emptyList(),
    val savedLinks: List<UiLink> = emptyList()
)

private inline fun <T> safe(default: T, block: () -> T): T =
    try {
        block()
    } catch (e: Exception) {
        default
    }

private fun readSnapshot(backend: DropZoneBackend): Snapshot {
    val on = safe(false) { backend.isSessionActive() }
    val url = safe<String?>(null) { backend.getServerUrl() }
    return Snapshot(
        on = on,
        url = url,
        name = safe<String?>(null) { backend.getSessionName() },
        files = safe(emptyList<BackendSharedFile>()) { backend.getCurrentFiles() }.map { it.toUi(url) },
        links = safe(emptyList<BackendSharedLink>()) { backend.getCurrentLinks() }.map { it.toUi() },
        savedFiles = safe(emptyList<BackendSavedFile>()) { backend.getSavedFiles() }.map { it.toUi() },
        savedLinks = safe(emptyList<BackendSavedLink>()) { backend.getSavedLinks() }.map { it.toUi() }
    )
}

// =====================================================================
// Use this in MainActivity:  setContent { DraftzoneTheme { DropZoneHost() } }
// =====================================================================
@Composable
fun DropZoneHost() {
    val context = LocalContext.current
    val backend = remember { BackendHolder.get(context) }
    val scope = rememberCoroutineScope()

    var sessionName by rememberSaveable { mutableStateOf(DEFAULT_SESSION_NAME) }
    var sessionPassword by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(Snapshot()) }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    // Re-read the backend (off the main thread) and update the screens only if something changed.
    val refresh: suspend () -> Unit = {
        val fresh = withContext(Dispatchers.IO) { readSnapshot(backend) }
        if (fresh != snapshot) snapshot = fresh
    }

    // Keeps Current Session, Saved and the server address up to date,
    // including changes made by joiners from the website.
    LaunchedEffect(Unit) {
        while (true) {
            refresh()
            delay(REFRESH_MS)
        }
    }

    var hostUploadedFileIds by rememberSaveable {
        mutableStateOf(arrayListOf<String>())
    }

    var hostUploadedLinkIds by rememberSaveable {
        mutableStateOf(arrayListOf<String>())
    }

    val actions = DropZoneActions(
        // ---------- server and session ----------
        onStart = { name, password ->
            val finalName = name.ifBlank { DEFAULT_SESSION_NAME }
            sessionName = finalName
            sessionPassword = password
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    runCatching { backend.startSession(finalName, password) }
                }
                busy = false
                result
                    .onSuccess { started ->
                        if (!started) {
                            toast("Couldn't start sharing. Check the session name and password, or turn off the current session first.")
                        } else {
                            hostUploadedFileIds = arrayListOf()
                            hostUploadedLinkIds = arrayListOf()
                        }
                    }
                    .onFailure { toast("Couldn't start the server: ${it.message ?: "unknown error"}") }
                refresh()
            }
        },
        onStop = {
            scope.launch {
                busy = true
                withContext(Dispatchers.IO) { runCatching { backend.stopSession() } }
                    .onFailure { toast("Couldn't stop the server cleanly: ${it.message ?: "unknown error"}") }
                busy = false
                refresh()
            }
        },
        onSessionNameChange = { sessionName = it },
        onPasswordChange = { sessionPassword = it },

        // ---------- sharing files and links from the host ----------
        onFilesPicked = { uris ->
            scope.launch {
                var oversized = 0
                var inactive = 0
                var failed = 0

                for (uri in uris) {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.shareLocalFile(uri)
                        }
                    }

                    result.onSuccess { shared ->
                        if (shared == null) {
                            inactive++
                        } else {
                            hostUploadedFileIds = ArrayList(
                                hostUploadedFileIds + shared.id
                            )
                        }
                    }.onFailure { exception ->
                        if (
                            exception is IllegalArgumentException &&
                            exception.message == "File exceeds the 25 MiB size limit."
                        ) {
                            oversized++
                        } else {
                            failed++
                        }
                    }
                }

                val errors = mutableListOf<String>()

                if (oversized > 0) {
                    errors.add(
                        if (oversized == 1)
                            "File too large. Maximum: 25 MiB."
                        else
                            "$oversized files exceed the 25 MiB limit."
                    )
                }

                if (inactive > 0) {
                    errors.add("Sharing is no longer active.")
                }

                if (failed > 0) {
                    errors.add(
                        if (failed == 1)
                            "Couldn't share 1 file."
                        else
                            "Couldn't share $failed files."
                    )
                }

                if (errors.isNotEmpty()) {
                    toast(errors.joinToString(" "))
                }

                refresh()
            }
        },
        onAddLink = { title, url, onResult ->
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        backend.shareLocalLink(title, url)
                    }
                }

                val error = result.fold(
                    onSuccess = { shared ->
                        if (shared != null) {
                            hostUploadedLinkIds = ArrayList(
                                hostUploadedLinkIds + shared.id
                            )
                            null
                        } else {
                            "Make sure sharing is turned on, then try again."
                        }
                    },
                    onFailure = { exception ->
                        if (exception is IllegalArgumentException) {
                            "Please enter a valid HTTP or HTTPS URL."
                        } else {
                            "Couldn't add the link. Please try again."
                        }
                    }
                )

                onResult(error)
                refresh()
            }
        },

        // ---------- download files to the Host device ----------
        onDownloadFile = { savedId, destinationUri ->
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        backend.exportSavedFile(
                            savedId,
                            destinationUri
                        )
                    }
                }

                result.onSuccess { exported ->
                    if (exported) {
                        toast("File saved successfully.")
                    } else {
                        toast("Couldn't save the file. The original may no longer exist.")
                    }
                }.onFailure {
                    toast("Couldn't save the file. Check your destination for an incomplete copy.")
                }
            }
        },

        // ---------- remove from the current session ----------
        onRemoveFile = { file ->
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { backend.removeFileFromSession(file.id) }.getOrDefault(false)
                }
                if (!ok) toast("Couldn't remove ${file.name}.")
                refresh()
            }
        },
        onRemoveLink = { link ->
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { backend.removeLinkFromSession(link.id) }.getOrDefault(false)
                }
                if (!ok) toast("Couldn't remove ${link.title}.")
                refresh()
            }
        },
        onClearFiles = {
            val ids = snapshot.files.map { it.id }
            scope.launch {
                var failed = 0
                for (id in ids) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { backend.removeFileFromSession(id) }.getOrDefault(false)
                    }
                    if (!ok) failed++
                }
                if (failed > 0) toast("Couldn't remove $failed of ${ids.size} files.")
                refresh()
            }
        },
        onClearLinks = {
            val ids = snapshot.links.map { it.id }
            scope.launch {
                var failed = 0
                for (id in ids) {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.removeLinkFromSession(id)
                        }.getOrDefault(false)
                    }
                    if (!ok) failed++
                }
                if (failed > 0) {
                    toast("Couldn't remove $failed of ${ids.size} links.")
                }
                refresh()
            }
        },

        // ---------- saved items ----------
        onReshareFile = { file ->
            scope.launch {
                val shared = withContext(Dispatchers.IO) {
                    runCatching { backend.shareSavedFile(file.savedId) }.getOrNull()
                }
                if (shared == null) toast("Couldn't share ${file.name} again.")
                else toast("Shared again: ${file.name}")
                refresh()
            }
        },
        onReshareLink = { link ->
            scope.launch {
                val shared = withContext(Dispatchers.IO) {
                    runCatching { backend.shareSavedLink(link.savedId) }.getOrNull()
                }
                if (shared == null) toast("Couldn't share ${link.title} again.")
                else toast("Shared again: ${link.title}")
                refresh()
            }
        },
        onDeleteSavedFile = { file ->
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { backend.deleteSavedFile(file.savedId) }.getOrDefault(false)
                }
                if (!ok) toast("Couldn't delete ${file.name}.")
                refresh()
            }
        },
        onDeleteSavedLink = { link ->
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { backend.deleteSavedLink(link.savedId) }.getOrDefault(false)
                }
                if (!ok) toast("Couldn't delete ${link.title}.")
                refresh()
            }
        },

        onDeleteAllSavedFiles = {
            val ids = snapshot.savedFiles.map { it.savedId }.distinct()

            if (!busy && ids.isNotEmpty()) {
                busy = true

                scope.launch {
                    try {
                        var failed = 0

                        for (id in ids) {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    backend.deleteSavedFile(id)
                                }.getOrDefault(false)
                            }

                            if (!ok) failed++
                        }

                        if (failed > 0) {
                            toast("Couldn't delete $failed of ${ids.size} files.")
                        } else {
                            toast("All selected saved files deleted.")
                        }

                        refresh()
                    } finally {
                        busy = false
                    }
                }
            }
        },

        onDeleteAllSavedLinks = {
            val ids = snapshot.savedLinks.map { it.savedId }.distinct()

            if (!busy && ids.isNotEmpty()) {
                busy = true

                scope.launch {
                    try {
                        var failed = 0

                        for (id in ids) {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    backend.deleteSavedLink(id)
                                }.getOrDefault(false)
                            }

                            if (!ok) failed++
                        }

                        if (failed > 0) {
                            toast("Couldn't delete $failed of ${ids.size} links.")
                        } else {
                            toast("All selected saved links deleted.")
                        }

                        refresh()
                    } finally {
                        busy = false
                    }
                }
            }
        }
    )

    DropZoneApp(
        state = DropZoneUiState(
            serverOn = snapshot.on,
            busy = busy,
            serverLink = snapshot.url,
            port = DropZoneBackend.SERVER_PORT,
            sessionName = if (snapshot.on) snapshot.name ?: sessionName else sessionName,
            sessionPassword = sessionPassword,
            connectedDevices = null,   // the backend has no device count, so the UI hides it
            files = snapshot.files,
            links = snapshot.links,
            savedFiles = snapshot.savedFiles,
            savedLinks = snapshot.savedLinks,
            hostUploadedFiles = snapshot.files.filter {
                it.id in hostUploadedFileIds
            },
            hostUploadedLinks = snapshot.links.filter {
                it.id in hostUploadedLinkIds
            }
        ),
        actions = actions
    )
}

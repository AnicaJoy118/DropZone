package com.example.dropzone

import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts

import com.example.dropzone.backend.DropZoneBackend

class MainActivity : AppCompatActivity() {

    private lateinit var backend: DropZoneBackend
    private lateinit var etSessionName: EditText
    private lateinit var etSessionPassword: EditText
    private lateinit var tvServerStatus: TextView
    private lateinit var tvServerUrl: TextView
    private lateinit var btnStartServer: Button
    private lateinit var btnStopServer: Button
    private lateinit var btnCurrentItems: Button
    private lateinit var btnSavedItems: Button
    private lateinit var btnShareLocalFile: Button
    private lateinit var btnShareLocalLink: Button

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->

        if (uri != null) {

            Thread {
                try {
                    val sharedFile = backend.shareLocalFile(uri)

                    runOnUiThread {
                        if (!isDestroyed && !isFinishing) {
                            Toast.makeText(
                                this,
                                if (sharedFile != null)
                                    "File shared successfully."
                                else
                                    "No active session.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                } catch (e: Exception) {

                    runOnUiThread {
                        if (!isDestroyed && !isFinishing) {
                            Toast.makeText(
                                this,
                                "File sharing failed: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        try {
            backend = DropZoneBackend(applicationContext)
        } catch (e: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Backend initialization failed")
                .setMessage(e.message ?: "Unable to load saved items.")
                .setCancelable(false)
                .setPositiveButton("Close") { _, _ -> finish() }
                .show()
            return
        }

        etSessionName = findViewById(R.id.etSessionName)
        etSessionPassword = findViewById(R.id.etSessionPassword)
        tvServerStatus = findViewById(R.id.tvServerStatus)
        tvServerUrl = findViewById(R.id.tvServerUrl)
        btnStartServer = findViewById(R.id.btnStartServer)
        btnStopServer = findViewById(R.id.btnStopServer)
        btnCurrentItems = findViewById(R.id.btnCurrentItems)
        btnSavedItems = findViewById(R.id.btnSavedItems)
        btnShareLocalFile = findViewById(R.id.btnShareLocalFile)
        btnShareLocalLink = findViewById(R.id.btnShareLocalLink)

        btnStartServer.setOnClickListener {
            startServer()
        }

        btnStopServer.setOnClickListener {
            stopServer()
        }

        btnCurrentItems.setOnClickListener {
            showCurrentItems()
        }

        btnSavedItems.setOnClickListener {
            showSavedItems()
        }

        btnShareLocalFile.setOnClickListener {
            selectLocalFile()
        }

        btnShareLocalLink.setOnClickListener {
            showShareLinkDialog()
        }
    }

    private fun startServer() {
        if (backend.isSessionActive()) return

        val name = etSessionName.text.toString().trim()
        val password = etSessionPassword.text.toString()

        if (name.isBlank()) {
            etSessionName.error = "Session name is required"
            return
        }

        if (password.isBlank()) {
            etSessionPassword.error = "Password is required"
            return
        }

        try {
            if (!backend.startSession(name, password)) {
                Toast.makeText(this, "Unable to create session.", Toast.LENGTH_SHORT).show()
                return
            }

            tvServerStatus.text = "Server Status: Running"
            tvServerStatus.setTextColor(Color.parseColor("#16A34A"))

            tvServerUrl.text = backend.getServerUrl()
                ?: "Local IP address unavailable"

            etSessionName.isEnabled = false
            etSessionPassword.isEnabled = false
            btnStartServer.isEnabled = false
            btnStopServer.isEnabled = true

            Toast.makeText(
                this,
                "Session started successfully!",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Failed to start server: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun stopServer() {
        try {
            backend.stopSession()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to stop server: ${e.message}", Toast.LENGTH_LONG).show()
            if (backend.isSessionActive()) return
        }

        tvServerStatus.text = "Server Status: Stopped"
        tvServerStatus.setTextColor(Color.parseColor("#DC2626"))
        tvServerUrl.text = "Server URL: Not available"

        etSessionName.isEnabled = true
        etSessionPassword.isEnabled = true
        btnStartServer.isEnabled = true
        btnStopServer.isEnabled = false

        Toast.makeText(
            this,
            "Session ended.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun showCurrentItems() {

        val files = backend.getCurrentFiles()
        val links = backend.getCurrentLinks()

        val items = files.map {
            "[FILE] ${it.name}"
        } + links.map {
            "[LINK] ${it.title}"
        }

        if (items.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Current Session")
                .setMessage("No items in the current session.")
                .setPositiveButton("OK", null)
                .show()

            return
        }

        AlertDialog.Builder(this)
            .setTitle("Current Session (${items.size})")
            .setItems(items.toTypedArray()) { _, position ->

                if (position < files.size) {
                    val file = files[position]

                    showRemoveDialog(file.name) {
                        backend.removeFileFromSession(file.id)
                    }

                } else {
                    val link = links[position - files.size]

                    showRemoveDialog(link.title) {
                        backend.removeLinkFromSession(link.id)
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showRemoveDialog(
        itemName: String,
        removeAction: () -> Boolean
    ) {
        AlertDialog.Builder(this)
            .setTitle(itemName)
            .setMessage(
                "Remove this item from the current session? " +
                        "It will remain in Saved items."
            )
            .setPositiveButton("Remove") { _, _ ->

                performHostAction("Item removed from session.") {
                    removeAction()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    private fun showSavedItems() {

        val files = backend.getSavedFiles()
        val links = backend.getSavedLinks()

        val items = files.map {
            "[FILE] ${it.name}"
        } + links.map {
            "[LINK] ${it.title}"
        }

        if (items.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Saved Items")
                .setMessage("No saved files or links.")
                .setPositiveButton("OK", null)
                .show()

            return
        }

        AlertDialog.Builder(this)
            .setTitle("Saved Items (${items.size})")
            .setItems(items.toTypedArray()) { _, position ->

                if (position < files.size) {
                    val file = files[position]

                    showSavedItemActions(
                        itemName = file.name,
                        shareAction = {
                            backend.shareSavedFile(file.id) != null
                        },
                        deleteAction = {
                            backend.deleteSavedFile(file.id)
                        }
                    )

                } else {
                    val link = links[position - files.size]

                    showSavedItemActions(
                        itemName = link.title,
                        shareAction = {
                            backend.shareSavedLink(link.id) != null
                        },
                        deleteAction = {
                            backend.deleteSavedLink(link.id)
                        }
                    )
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSavedItemActions(
        itemName: String,
        shareAction: () -> Boolean,
        deleteAction: () -> Boolean
    ) {
        val actions = arrayOf(
            "Share to Current Session",
            "Delete Permanently"
        )

        AlertDialog.Builder(this)
            .setTitle(itemName)
            .setItems(actions) { _, position ->

                when (position) {
                    0 -> {
                        if (!backend.isSessionActive()) {
                            Toast.makeText(
                                this,
                                "Start a session first.",
                                Toast.LENGTH_SHORT
                            ).show()

                        } else {
                            performHostAction(
                                "Item available in current session.",
                                shareAction
                            )
                        }
                    }

                    1 -> {
                        AlertDialog.Builder(this)
                            .setTitle("Delete Permanently")
                            .setMessage(
                                "Permanently delete $itemName? " +
                                        "This action cannot be undone."
                            )
                            .setPositiveButton("Delete") { _, _ ->

                                performHostAction(
                                    "Item deleted permanently.",
                                    deleteAction
                                )
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performHostAction(
        successMessage: String,
        action: () -> Boolean
    ) {
        try {
            val success = action()

            Toast.makeText(
                this,
                if (success) {
                    successMessage
                } else {
                    "Operation could not be completed."
                },
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Operation failed: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun selectLocalFile() {
        if (!backend.isSessionActive()) {
            Toast.makeText(
                this,
                "Start a session first.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        filePicker.launch("*/*")
    }

    private fun showShareLinkDialog() {
        if (!backend.isSessionActive()) {
            Toast.makeText(
                this,
                "Start a session first.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
        }

        val titleInput = EditText(this).apply {
            hint = "Link title (optional)"
            setSingleLine(true)
        }

        val urlInput = EditText(this).apply {
            hint = "https://example.com"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }

        layout.addView(titleInput)
        layout.addView(urlInput)

        AlertDialog.Builder(this)
            .setTitle("Share Local Link")
            .setView(layout)
            .setPositiveButton("Share") { _, _ ->

                val title = titleInput.text.toString()
                val url = urlInput.text.toString()

                performHostAction("Link shared successfully.") {
                    backend.shareLocalLink(title, url) != null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        try {
            if (::backend.isInitialized) {
                backend.stopSession()
            }
        } catch (e: Exception) {
            android.util.Log.e("DropZone", "Backend shutdown failed", e)
        } finally {
            super.onDestroy()
        }
    }
}

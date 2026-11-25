package com.example.dropzone

import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.dropzone.backend.DropZoneServer
import com.example.dropzone.backend.SessionManager
import com.example.dropzone.backend.FileManager
import com.example.dropzone.backend.LinkManager
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : AppCompatActivity() {

    private var server: DropZoneServer? = null
    private val sessionManager = SessionManager()
    private lateinit var fileManager: FileManager
    private val linkManager = LinkManager()
    private lateinit var etSessionName: EditText
    private lateinit var etSessionPassword: EditText
    private lateinit var tvServerStatus: TextView
    private lateinit var tvServerUrl: TextView
    private lateinit var btnStartServer: Button
    private lateinit var btnStopServer: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        fileManager = FileManager(applicationContext)
        etSessionName = findViewById(R.id.etSessionName)
        etSessionPassword = findViewById(R.id.etSessionPassword)
        tvServerStatus = findViewById(R.id.tvServerStatus)
        tvServerUrl = findViewById(R.id.tvServerUrl)
        btnStartServer = findViewById(R.id.btnStartServer)
        btnStopServer = findViewById(R.id.btnStopServer)

        btnStartServer.setOnClickListener {
            startServer()
        }

        btnStopServer.setOnClickListener {
            stopServer()
        }
    }

    private fun startServer() {
        if (server != null) return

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

        if (!sessionManager.startSession(name, password)) {
            Toast.makeText(
                this,
                "Unable to create session.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val newServer = DropZoneServer(
            8080,
            sessionManager,
            fileManager,
            linkManager
        )

        try {
            newServer.start()
            server = newServer

            val ipAddress = getLocalIpAddress()

            tvServerStatus.text = "Server Status: Running"
            tvServerStatus.setTextColor(Color.parseColor("#16A34A"))

            tvServerUrl.text = if (ipAddress != null) {
                "http://$ipAddress:8080"
            } else {
                "Local IP address unavailable"
            }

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
            sessionManager.stopSession()
            newServer.stop()
            server = null

            Toast.makeText(
                this,
                "Failed to start server: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun stopServer() {
        sessionManager.stopSession()
        server?.stop()
        server = null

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

    private fun getLocalIpAddress(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()

            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()

                if (!networkInterface.isUp ||
                    networkInterface.isLoopback) continue

                val addresses = networkInterface.inetAddresses

                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()

                    if (address is Inet4Address &&
                        !address.isLoopbackAddress &&
                        address.isSiteLocalAddress) {
                        return address.hostAddress
                    }
                }
            }

            null
        } catch (e: Exception) {
            null
        }
    }

    override fun onDestroy() {
        sessionManager.stopSession()
        server?.stop()
        server = null
        super.onDestroy()
    }
}
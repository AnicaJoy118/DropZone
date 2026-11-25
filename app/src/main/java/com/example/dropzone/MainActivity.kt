package com.example.dropzone

import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.dropzone.backend.DropZoneServer
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : AppCompatActivity() {

    private var server: DropZoneServer? = null

    private lateinit var tvServerStatus: TextView
    private lateinit var tvServerUrl: TextView
    private lateinit var btnStartServer: Button
    private lateinit var btnStopServer: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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

        val newServer = DropZoneServer(8080)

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

            btnStartServer.isEnabled = false
            btnStopServer.isEnabled = true

            Toast.makeText(
                this,
                "Server started successfully!",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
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
        server?.stop()
        server = null

        tvServerStatus.text = "Server Status: Stopped"
        tvServerStatus.setTextColor(Color.parseColor("#DC2626"))
        tvServerUrl.text = "Server URL: Not available"

        btnStartServer.isEnabled = true
        btnStopServer.isEnabled = false

        Toast.makeText(
            this,
            "Server stopped.",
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
        server?.stop()
        server = null
        super.onDestroy()
    }
}